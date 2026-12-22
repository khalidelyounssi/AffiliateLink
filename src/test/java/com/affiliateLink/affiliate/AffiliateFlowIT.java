package com.affiliateLink.affiliate;

import com.affiliateLink.support.PostgresTestConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.web.util.UriComponentsBuilder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "affiliate.postback.rate-limit=5")
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(PostgresTestConfig.class)
class AffiliateFlowIT {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired ObjectMapper json;
    @Autowired PasswordEncoder passwords;

    private record Account(long id, String email) {}

    @Test
    void saleFromParticipationToDashboardAndRateLimit() throws Exception {
        Account publisher = account("PUBLISHER", "ACTIVE");
        Account owner = account("ADVERTISER", "ACTIVE");
        Account other = account("ADVERTISER", "ACTIVE");
        Account pending = account("PUBLISHER", "PENDING");
        long campaign = campaign(owner.id(), "CPA_FIXED", 1000, 50);
        long emptyCampaign = campaign(owner.id(), "CPA_FIXED", 500, 25);

        String join = "/api/v1/campaigns/" + campaign + "/participations";
        mvc.perform(post(join)).andExpect(status().isUnauthorized());
        mvc.perform(auth(post(join), owner.id(), "ADVERTISER")).andExpect(status().isForbidden());
        mvc.perform(auth(post(join), pending.id(), "PUBLISHER")).andExpect(status().isConflict());
        String publisherToken = login(publisher);
        JsonNode participation = json.readTree(mvc.perform(post(join)
                        .header("Authorization", "Bearer " + publisherToken))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
        String path = java.net.URI.create(participation.get("affiliateLink").asText()).getPath();
        mvc.perform(auth(post(join), publisher.id(), "PUBLISHER")).andExpect(status().isConflict());
        mvc.perform(get("/r/unknown")).andExpect(status().isNotFound());

        UUID click = click(path, "192.0.2.1");
        UUID repeated = click(path, "192.0.2.1");
        assertThat(repeated).isNotEqualTo(click);
        assertThat(jdbc.queryForObject("select billable from affiliate_clicks where id = ?", Boolean.class, repeated)).isFalse();
        assertThat(jdbc.queryForObject("select ip_hash from affiliate_clicks where id = ?", String.class, click))
                .hasSize(64).doesNotContain("192.0.2.1");
        jdbc.update("update affiliate_clicks set clicked_at = now() - interval '15 minutes' where id = ?", click);
        UUID next = click(path, "192.0.2.1");
        assertThat(jdbc.queryForObject("select billable from affiliate_clicks where id = ?", Boolean.class, next)).isTrue();

        mvc.perform(auth(postback(click, "OTHER"), other.id(), "ADVERTISER")).andExpect(status().isForbidden());
        mvc.perform(auth(postback(click, "OTHER"), publisher.id(), "PUBLISHER")).andExpect(status().isForbidden());
        String ownerToken = login(owner);
        JsonNode conversion = json.readTree(mvc.perform(postback(click, "CMD-1001")
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
        mvc.perform(auth(postback(click, "CMD-1001"), owner.id(), "ADVERTISER")).andExpect(status().isOk());
        String commissionsPath = "/api/v1/campaigns/" + campaign + "/commissions";
        mvc.perform(auth(get(commissionsPath), other.id(), "ADVERTISER")).andExpect(status().isForbidden());
        JsonNode commissions = json.readTree(mvc.perform(auth(get(commissionsPath), owner.id(), "ADVERTISER"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].conversionId").value(conversion.get("id").asLong()))
                .andReturn().getResponse().getContentAsString());
        long commission = commissions.get("content").get(0).get("id").asLong();
        mvc.perform(auth(decision(commission, "{\"decision\":\"VALIDER\"}"), other.id(), "ADVERTISER"))
                .andExpect(status().isForbidden());
        mvc.perform(auth(decision(commission, "{\"decision\":\"VALIDER\"}"), publisher.id(), "PUBLISHER"))
                .andExpect(status().isForbidden());
        mvc.perform(auth(decision(commission, "{\"decision\":\"VALIDER\"}"), owner.id(), "ADVERTISER"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("VALIDEE"));

        JsonNode second = json.readTree(mvc.perform(auth(postback(next, "CMD-1002"), owner.id(), "ADVERTISER"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
        long rejected = commission(second.get("id").asLong());
        mvc.perform(auth(decision(rejected, "{\"decision\":\"REFUSER\",\"motif\":\"Commande annulée\"}"), owner.id(), "ADVERTISER"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("REFUSEE"));
        mvc.perform(auth(decision(rejected, "{\"decision\":\"VALIDER\"}"), owner.id(), "ADVERTISER"))
                .andExpect(status().isConflict());

        mvc.perform(auth(get("/api/v1/publishers/me/dashboard"), publisher.id(), "PUBLISHER"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].performance.clicks").value(3))
                .andExpect(jsonPath("$.content[0].performance.nonBillableClicks").value(1))
                .andExpect(jsonPath("$.content[0].performance.conversions").value(2))
                .andExpect(jsonPath("$.content[0].performance.validated").value(50))
                .andExpect(jsonPath("$.content[0].performance.refusals[0].reason").value("Commande annulée"));
        mvc.perform(auth(get("/api/v1/advertisers/me/dashboard").param("size", "1"), owner.id(), "ADVERTISER"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[0].engaged").value(50))
                .andExpect(jsonPath("$.content[0].remaining").value(950));
        mvc.perform(auth(get("/api/v1/advertisers/me/dashboard").param("page", "1").param("size", "1"), owner.id(), "ADVERTISER"))
                .andExpect(jsonPath("$.content[0].campaignId").value(emptyCampaign))
                .andExpect(jsonPath("$.content[0].performance.clicks").value(0));
        mvc.perform(auth(get("/api/v1/advertisers/me/dashboard"), publisher.id(), "PUBLISHER"))
                .andExpect(status().isForbidden());

        mvc.perform(auth(postback(click, "CMD-1001"), owner.id(), "ADVERTISER")).andExpect(status().isOk());
        mvc.perform(auth(postback(click, "CMD-1001"), owner.id(), "ADVERTISER")).andExpect(status().isOk());
        mvc.perform(auth(postback(click, "CMD-1001"), owner.id(), "ADVERTISER"))
                .andExpect(status().isTooManyRequests()).andExpect(header().exists("Retry-After"))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(429));
        mvc.perform(auth(postback(UUID.randomUUID(), "UNKNOWN"), other.id(), "ADVERTISER"))
                .andExpect(status().isNotFound());

        mvc.perform(auth(body(patch("/api/campaigns/" + campaign + "/status"), "{\"status\":\"PAUSED\"}"), owner.id(), "ADVERTISER"))
                .andExpect(status().isNoContent());
        awaitInactive(campaign);
        mvc.perform(get(path)).andExpect(status().isNotFound());
        mvc.perform(auth(get("/api/v1/publishers/me/dashboard"), publisher.id(), "PUBLISHER"))
                .andExpect(jsonPath("$.content[0].performance.validated").value(50));
    }

    @Test
    void cpcBudgetPausesCampaignAndDisablesLink() throws Exception {
        long publisher = account("PUBLISHER", "ACTIVE").id();
        long owner = account("ADVERTISER", "ACTIVE").id();
        long campaign = campaign(owner, "CPC", 1000, 400);
        String path = join(campaign, publisher);
        click(path, "192.0.2.2");
        click(path, "192.0.2.2");
        click(path, "192.0.2.3");
        awaitInactive(campaign);
        assertThat(jdbc.queryForObject("select status from offer_campaigns where id = ?", String.class, campaign)).isEqualTo("PAUSED");
        assertThat(jdbc.queryForObject("select sum(amount) from affiliate_commissions where campaign_id = ?", BigDecimal.class, campaign))
                .isEqualByComparingTo("800");
        mvc.perform(get(path)).andExpect(status().isNotFound());
    }

    @Test
    void simultaneousSalesNeverExceedBudget() throws Exception {
        long owner = account("ADVERTISER", "ACTIVE").id();
        long publisher = account("PUBLISHER", "ACTIVE").id();
        long campaign = campaign(owner, "CPA_FIXED", 50, 50);
        UUID click = click(join(campaign, publisher), "192.0.2.4");
        var pool = Executors.newFixedThreadPool(2);
        var start = new CountDownLatch(1);
        try {
            var first = pool.submit(() -> { start.await(); return mvc.perform(auth(postback(click, "A"), owner, "ADVERTISER")).andReturn().getResponse().getStatus(); });
            var second = pool.submit(() -> { start.await(); return mvc.perform(auth(postback(click, "B"), owner, "ADVERTISER")).andReturn().getResponse().getStatus(); });
            start.countDown();
            assertThat(List.of(first.get(15, TimeUnit.SECONDS), second.get(15, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(201, 409);
        } finally {
            pool.shutdownNow();
        }
        assertThat(jdbc.queryForObject("select sum(amount) from affiliate_commissions where campaign_id = ?", BigDecimal.class, campaign))
                .isEqualByComparingTo("50");
        awaitInactive(campaign);
    }

    @Test
    void insufficientInitialBudgetRejectsSaleAndPausesCampaign() throws Exception {
        long owner = account("ADVERTISER", "ACTIVE").id();
        long publisher = account("PUBLISHER", "ACTIVE").id();
        long campaign = campaign(owner, "CPA_FIXED", 20, 50);
        UUID click = click(join(campaign, publisher), "192.0.2.5");
        mvc.perform(auth(postback(click, "TOO-EXPENSIVE"), owner, "ADVERTISER"))
                .andExpect(status().isConflict());
        awaitInactive(campaign);
        assertThat(jdbc.queryForObject("select count(*) from affiliate_conversions where click_id = ?", Long.class, click))
                .isZero();
    }

    @Test
    void advertiserSuspensionStopsParticipations() throws Exception {
        long owner = account("ADVERTISER", "ACTIVE").id();
        long publisher = account("PUBLISHER", "ACTIVE").id();
        long admin = account("ADMIN", "ACTIVE").id();
        long campaign = campaign(owner, "CPA_FIXED", 100, 10);
        String path = join(campaign, publisher);
        mvc.perform(auth(body(patch("/api/admin/profiles/" + owner + "/status"), "{\"status\":\"SUSPENDED\"}"), admin, "ADMIN"))
                .andExpect(status().isNoContent());
        awaitInactive(campaign);
        mvc.perform(get(path)).andExpect(status().isNotFound());
    }

    private void awaitInactive(long campaign) {
        await().atMost(Duration.ofSeconds(10)).until(() ->
                Boolean.FALSE.equals(jdbc.queryForObject("select active from affiliate_participations where campaign_id = ?", Boolean.class, campaign)));
    }

    private Account account(String role, String status) {
        String email = UUID.randomUUID() + "@example.test";
        long id = jdbc.queryForObject("insert into profile_profiles(email,status,created_at,password_hash) values (?,?,now(),?) returning id",
                Long.class, email, status, passwords.encode("test-password-123"));
        switch (role) {
            case "ADVERTISER" -> jdbc.update("insert into profile_advertisers(id,company_name,sector,website) values (?,'Demo','Tech','https://example.test')", id);
            case "PUBLISHER" -> jdbc.update("insert into profile_publishers(id,first_name,last_name,niche,country) values (?,'Demo','Publisher','TECH','MA')", id);
            case "ADMIN" -> jdbc.update("insert into profile_administrators(id) values (?)", id);
            default -> throw new IllegalArgumentException(role);
        }
        return new Account(id, email);
    }

    private String login(Account account) throws Exception {
        String credentials = "{\"email\":\"" + account.email() + "\",\"password\":\"test-password-123\"}";
        return json.readTree(mvc.perform(body(post("/api/auth/login"), credentials)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString()).get("accessToken").asText();
    }

    private long campaign(long owner, String model, int budget, int payout) {
        long offer = jdbc.queryForObject("""
                insert into offer_offres(advertiser_id,title,description,landing_url,niche,created_at)
                values (?,'Demo','Description','https://example.test/product?source=demo','TECH',now()) returning id
                """, Long.class, owner);
        return jdbc.queryForObject("""
                insert into offer_campaigns(offre_id,name,start_date,end_date,budget,payout_model,payout_value,status)
                values (?, 'Demo', current_date - 1, current_date + 5, ?, ?, ?, 'ACTIVE') returning id
                """, Long.class, offer, budget, model, payout);
    }

    private String join(long campaign, long publisher) throws Exception {
        var created = mvc.perform(auth(post("/api/v1/campaigns/" + campaign + "/participations"), publisher, "PUBLISHER"))
                .andExpect(status().isCreated()).andReturn();
        return java.net.URI.create(json.readTree(created.getResponse().getContentAsString()).get("affiliateLink").asText()).getPath();
    }

    private UUID click(String path, String ip) throws Exception {
        String location = mvc.perform(get(path).with(request -> {request.setRemoteAddr(ip); return request;}))
                .andExpect(status().isFound()).andReturn().getResponse().getHeader("Location");
        var query = UriComponentsBuilder.fromUriString(location).build().getQueryParams();
        assertThat(query.getFirst("source")).isEqualTo("demo");
        return UUID.fromString(query.getFirst("aff_click_id"));
    }

    private long commission(long conversion) {
        return jdbc.queryForObject("select id from affiliate_commissions where conversion_id = ?", Long.class, conversion);
    }

    private static MockHttpServletRequestBuilder postback(UUID click, String order) {
        return body(post("/api/v1/postbacks"), "{\"clickId\":\"" + click + "\",\"orderId\":\"" + order + "\",\"type\":\"SALE\"}");
    }

    private static MockHttpServletRequestBuilder decision(long id, String payload) {
        return body(patch("/api/v1/commissions/" + id), payload);
    }

    private static MockHttpServletRequestBuilder auth(MockHttpServletRequestBuilder request, long id, String role) {
        return request.with(jwt().jwt(token -> token.subject(Long.toString(id)))
                .authorities(new SimpleGrantedAuthority("ROLE_" + role)));
    }

    private static MockHttpServletRequestBuilder body(MockHttpServletRequestBuilder request, String payload) {
        return request.contentType(MediaType.APPLICATION_JSON).content(payload);
    }
}
