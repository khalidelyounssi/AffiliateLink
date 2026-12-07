package com.affiliateLink.profile.security;

import com.affiliateLink.support.PostgresTestConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.security.SecureRandom;
import java.time.LocalDate;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(PostgresTestConfig.class)
class SecurityFlowIT {
    private static final String PASSWORD = "demo-password-123";
    private static final String OWNER_EMAIL = "brand@example.test";
    private static final String OTHER_EMAIL = "other@example.test";
    private static final String ADMIN_EMAIL = "admin@example.test";
    private static final String PUBLISHER_EMAIL = "publisher@example.test";
    private static final String OFFER = """
            {"advertiserId":%d,"title":"Clavier","description":"Description",
             "landingUrl":"https://example.test","niche":"TECH","tags":["java"]}
            """;
    private static final String OFFER_UPDATE = """
            {"title":"Clavier modifié","description":"Description",
             "landingUrl":"https://example.test","niche":"TECH","tags":["java"]}
            """;

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired PasswordEncoder passwords;
    @Autowired ObjectMapper json;

    @DynamicPropertySource
    static void jwtKey(DynamicPropertyRegistry properties) {
        byte[] secret = new byte[32];
        new SecureRandom().nextBytes(secret);
        String key = Base64.getEncoder().encodeToString(secret);
        properties.add("app.security.jwt-key", () -> key);
    }

    @Test
    void registrationLoginRoleOwnershipAndRefreshWorkThroughTheRealFilters() throws Exception {
        long adminId = jdbc.queryForObject("""
                insert into profile_profiles(email, status, created_at, password_hash)
                values (?, 'ACTIVE', now(), ?) returning id
                """, Long.class, ADMIN_EMAIL, passwords.encode(PASSWORD));
        jdbc.update("insert into profile_administrators(id) values (?)", adminId);
        JsonNode admin = login(ADMIN_EMAIL);
        long owner = registerAdvertiser(OWNER_EMAIL);
        long other = registerAdvertiser(OTHER_EMAIL);
        long publisher = body(mvc.perform(json(post("/api/publishers"), """
                {"email":"%s","password":"%s","firstName":"Demo","lastName":"Publisher",
                 "niche":"TECH","country":"MA"}
                """.formatted(PUBLISHER_EMAIL, PASSWORD))).andExpect(status().isCreated())).get("id").asLong();

        problem(mvc.perform(get("/api/offres")), 401);
        mvc.perform(get("/api/offres").header("Authorization", "Bearer invalid"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate", "Bearer"))
                .andExpect(jsonPath("$.errors").isArray());
        problem(mvc.perform(json(post("/api/auth/login"), credentials(OWNER_EMAIL))), 401);

        activate(admin, owner);
        activate(admin, other);
        activate(admin, publisher);
        JsonNode ownerSession = login(OWNER_EMAIL);
        JsonNode otherSession = login(OTHER_EMAIL);
        JsonNode publisherSession = login(PUBLISHER_EMAIL);

        mvc.perform(bearer(get("/api/advertisers/" + owner), ownerSession)).andExpect(status().isOk());
        mvc.perform(bearer(get("/api/publishers/" + publisher), publisherSession)).andExpect(status().isOk());
        mvc.perform(bearer(get("/api/advertisers"), admin)).andExpect(status().isOk());
        problem(mvc.perform(bearer(get("/api/advertisers"), ownerSession)), 403);
        problem(mvc.perform(bearer(get("/api/advertisers/" + other), ownerSession)), 403);
        problem(mvc.perform(bearer(json(patch("/api/admin/profiles/" + owner + "/status"),
                "{\"status\":\"SUSPENDED\"}"), otherSession)), 403);

        problem(mvc.perform(bearer(json(post("/api/offres"), OFFER.formatted(owner)), publisherSession)), 403);
        problem(mvc.perform(bearer(json(post("/api/offres"), OFFER.formatted(owner)), admin)), 403);
        ResultActions created = mvc.perform(bearer(json(post("/api/offres"), OFFER.formatted(other)), ownerSession))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.advertiserId").value(owner));
        long offer = body(created).get("id").asLong();
        mvc.perform(bearer(get("/api/offres/" + offer), publisherSession)).andExpect(status().isOk());
        problem(mvc.perform(bearer(json(put("/api/offres/" + offer), OFFER_UPDATE), otherSession)), 403);
        mvc.perform(bearer(json(put("/api/offres/" + offer), OFFER_UPDATE), ownerSession))
                .andExpect(status().isOk());

        String campaign = """
                {"name":"Campagne","startDate":"%s","endDate":"%s","budget":100,
                 "payoutModel":"CPC","payoutValue":2}
                """.formatted(LocalDate.now(), LocalDate.now().plusDays(3));
        String campaigns = "/api/offres/" + offer + "/campaigns";
        problem(mvc.perform(bearer(json(post(campaigns), campaign), otherSession)), 403);
        long campaignId = body(mvc.perform(bearer(json(post(campaigns), campaign), ownerSession))
                .andExpect(status().isCreated())).get("id").asLong();
        String statusPath = "/api/campaigns/" + campaignId + "/status";
        problem(mvc.perform(bearer(json(patch(statusPath), "{\"status\":\"ACTIVE\"}"), otherSession)), 403);
        mvc.perform(bearer(json(patch(statusPath), "{\"status\":\"ACTIVE\"}"), ownerSession))
                .andExpect(status().isNoContent());
        mvc.perform(bearer(get("/api/campaigns"), publisherSession)).andExpect(status().isOk());

        String previous = refreshBody(ownerSession);
        JsonNode rotated = body(mvc.perform(json(post("/api/auth/refresh"), previous)).andExpect(status().isOk()));
        assertThat(rotated.get("accessToken").asText()).isNotEqualTo(ownerSession.get("accessToken").asText());
        assertThat(rotated.get("refreshToken").asText()).isNotEqualTo(ownerSession.get("refreshToken").asText());
        problem(mvc.perform(json(post("/api/auth/refresh"), previous)), 401);
        problem(mvc.perform(get("/api/offres").header("Authorization", "Bearer " + rotated.get("refreshToken").asText())), 401);
        mvc.perform(json(post("/api/auth/logout"), refreshBody(rotated))).andExpect(status().isNoContent());
        problem(mvc.perform(json(post("/api/auth/refresh"), refreshBody(rotated))), 401);
        mvc.perform(bearer(get("/api/offres"), rotated)).andExpect(status().isOk());

        jdbc.update("update profile_refresh_tokens set expires_at = now() - interval '1 minute' where profile_id = ?", other);
        problem(mvc.perform(json(post("/api/auth/refresh"), refreshBody(otherSession))), 401);
        mvc.perform(bearer(json(patch("/api/admin/profiles/" + other + "/status"),
                "{\"status\":\"SUSPENDED\"}"), admin)).andExpect(status().isNoContent());
        problem(mvc.perform(bearer(get("/api/offres"), otherSession)), 401);
        problem(mvc.perform(json(post("/api/auth/login"), credentials(OTHER_EMAIL))), 401);
    }

    private long registerAdvertiser(String email) throws Exception {
        String request = """
                {"email":"%s","password":"%s","companyName":"Demo",
                 "sector":"Tech","website":"https://example.test"}
                """.formatted(email, PASSWORD);
        var registration = mvc.perform(json(post("/api/advertisers"), request))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.password").doesNotExist())
                .andExpect(jsonPath("$.passwordHash").doesNotExist());
        mvc.perform(json(post("/api/advertisers"), request)).andExpect(status().isConflict());
        return body(registration).get("id").asLong();
    }

    private void activate(JsonNode admin, long id) throws Exception {
        mvc.perform(bearer(json(patch("/api/admin/profiles/" + id + "/status"),
                "{\"status\":\"ACTIVE\"}"), admin)).andExpect(status().isNoContent());
    }

    private JsonNode login(String email) throws Exception {
        return body(mvc.perform(json(post("/api/auth/login"), credentials(email)))
                .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store")));
    }

    private static String credentials(String email) {
        return """
                {"email":"%s","password":"%s"}
                """.formatted(email, PASSWORD);
    }

    private static String refreshBody(JsonNode pair) {
        return """
                {"refreshToken":"%s"}
                """.formatted(pair.get("refreshToken").asText());
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String body) {
        return request.contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private static MockHttpServletRequestBuilder bearer(MockHttpServletRequestBuilder request, JsonNode pair) {
        return request.header("Authorization", "Bearer " + pair.get("accessToken").asText());
    }

    private JsonNode body(ResultActions result) throws Exception {
        return json.readTree(result.andReturn().getResponse().getContentAsString());
    }

    private static void problem(ResultActions result, int code) throws Exception {
        result.andExpect(status().is(code))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(code))
                .andExpect(jsonPath("$.detail").isString())
                .andExpect(jsonPath("$.errors").isArray());
    }
}
