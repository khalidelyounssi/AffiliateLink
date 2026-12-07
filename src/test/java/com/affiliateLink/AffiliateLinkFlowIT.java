package com.affiliateLink;

import com.affiliateLink.support.PostgresTestConfig;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Duration;
import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresTestConfig.class)
@ActiveProfiles("test")
class AffiliateLinkFlowIT {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    private long advertiserId;

    @Test
    void registersAndReadsPendingAdvertiser() throws Exception {
        String email = email();
        long id = createAdvertiser(email);

        mvc.perform(get("/api/advertisers/{id}", id).with(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(email))
                .andExpect(jsonPath("$.status").value("PENDING"));
    }

    @Test
    void duplicateRegistrationKeepsOneProfile() throws Exception {
        String email = email();
        createAdvertiser(email);

        mvc.perform(post("/api/advertisers").contentType(MediaType.APPLICATION_JSON)
                        .content(advertiserJson(email)))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.detail").value("Cet email est déjà utilisé"));

        Long count = jdbc.queryForObject(
                "select count(*) from profile_profiles where email = ?", Long.class, email);
        assertThat(count).isEqualTo(1L);
    }

    @Test
    void activatingSecondCampaignPausesFirst() throws Exception {
        long owner = activeAdvertiser();
        long offre = createOffer(owner, "Clavier");
        long first = createCampaign(offre, "Première");
        long second = createCampaign(offre, "Deuxième");

        changeCampaignStatus(first, "ACTIVE");
        changeCampaignStatus(second, "ACTIVE");

        assertThat(campaignStatus(first)).isEqualTo("PAUSED");
        assertThat(campaignStatus(second)).isEqualTo("ACTIVE");
    }

    @Test
    void paginatesOffersInRequestedOrder() throws Exception {
        long owner = activeAdvertiser();
        createOffer(owner, "Souris");
        createOffer(owner, "Clavier");

        mvc.perform(get("/api/offres").with(advertiser())
                        .param("advertiserId", Long.toString(owner))
                        .param("page", "1").param("size", "1").param("sort", "title,asc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.number").value(1))
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].title").value("Souris"));
    }

    @Test
    void suspendingAdvertiserPausesItsCampaignAfterCommit() throws Exception {
        long owner = activeAdvertiser();
        long offre = createOffer(owner, "Clavier");
        long campaign = createCampaign(offre, "Promo");
        changeCampaignStatus(campaign, "ACTIVE");

        changeProfileStatus(owner, "SUSPENDED");

        await().atMost(Duration.ofSeconds(10))
                .untilAsserted(() -> assertThat(campaignStatus(campaign)).isEqualTo("PAUSED"));
        mvc.perform(get("/api/advertisers/{id}", owner).with(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUSPENDED"));
    }

    private long createAdvertiser(String email) throws Exception {
        return idOf(mvc.perform(post("/api/advertisers").contentType(MediaType.APPLICATION_JSON)
                        .content(advertiserJson(email)))
                .andExpect(status().isCreated()).andReturn());
    }

    private String advertiserJson(String email) {
        return """
                {"email":"%s","password":"demo-password-123","companyName":"Brand","sector":"Tech","website":"https://example.test"}
                """.formatted(email);
    }

    private String email() {
        return "brand-" + UUID.randomUUID() + "@example.test";
    }

    private long activeAdvertiser() throws Exception {
        long id = createAdvertiser(email());
        changeProfileStatus(id, "ACTIVE");
        advertiserId = id;
        return id;
    }

    private void changeProfileStatus(long id, String status) throws Exception {
        mvc.perform(patch("/api/admin/profiles/{id}/status", id).with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status":"%s"}
                                """.formatted(status)))
                .andExpect(status().isNoContent());
    }

    private long createOffer(long owner, String title) throws Exception {
        return idOf(mvc.perform(post("/api/offres").with(advertiser()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"advertiserId":%d,"title":"%s","description":"Description",
                                 "landingUrl":"https://example.test","niche":"TECH","tags":["Java"]}
                                """.formatted(owner, title)))
                .andExpect(status().isCreated()).andReturn());
    }

    private long createCampaign(long offre, String name) throws Exception {
        LocalDate today = LocalDate.now();
        return idOf(mvc.perform(post("/api/offres/{id}/campaigns", offre).with(advertiser())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"%s","startDate":"%s","endDate":"%s",
                                 "budget":100,"payoutModel":"CPC","payoutValue":1}
                                """.formatted(name, today.minusDays(1), today.plusDays(10))))
                .andExpect(status().isCreated()).andReturn());
    }

    private void changeCampaignStatus(long id, String status) throws Exception {
        mvc.perform(patch("/api/campaigns/{id}/status", id).with(advertiser())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status":"%s"}
                                """.formatted(status)))
                .andExpect(status().isNoContent());
    }

    private RequestPostProcessor admin() {
        return jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"));
    }

    private RequestPostProcessor advertiser() {
        return jwt().jwt(token -> token.subject(Long.toString(advertiserId)))
                .authorities(new SimpleGrantedAuthority("ROLE_ADVERTISER"));
    }

    private long idOf(MvcResult result) throws Exception {
        Number id = JsonPath.read(result.getResponse().getContentAsString(), "$.id");
        return id.longValue();
    }

    private String campaignStatus(long id) {
        return jdbc.queryForObject(
                "select status from offer_campaigns where id = ?", String.class, id);
    }
}
