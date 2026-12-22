package com.affiliateLink.affiliate.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.ObjectMapper;

class PostbackRateLimiterTest {
    @Test
    void limitIsIndependentForEachAdvertiserAndResetsAfterOneMinute() {
        Clock clock = mock(Clock.class);
        Instant start = Instant.parse("2026-12-22T10:00:00Z");
        when(clock.instant()).thenReturn(start);
        var limiter = new PostbackRateLimiter(5, clock);

        for (int request = 0; request < 5; request++) {
            assertThat(limiter.acquire(1L)).isZero();
        }
        assertThat(limiter.acquire(1L)).isEqualTo(60);
        assertThat(limiter.acquire(2L)).isZero();

        when(clock.instant()).thenReturn(start.plusSeconds(59));
        assertThat(limiter.acquire(1L)).isEqualTo(1);
        when(clock.instant()).thenReturn(start.plusSeconds(60));
        assertThat(limiter.acquire(1L)).isZero();
    }

    @Test
    void excessPostbackReturnsProblemDetailAndStopsController() throws Exception {
        Clock clock = Clock.fixed(Instant.parse("2026-12-22T10:00:00Z"), java.time.ZoneOffset.UTC);
        var interceptor = new PostbackRateLimitInterceptor(
                new PostbackRateLimiter(1, clock), new ObjectMapper());
        var request = new MockHttpServletRequest("POST", "/api/v1/postbacks");
        request.setUserPrincipal(() -> "7");

        assertThat(interceptor.preHandle(request, new MockHttpServletResponse(), new Object())).isTrue();
        var response = new MockHttpServletResponse();
        assertThat(interceptor.preHandle(request, response, new Object())).isFalse();
        assertThat(response.getStatus()).isEqualTo(429);
        assertThat(response.getHeader("Retry-After")).isEqualTo("60");
        assertThat(response.getContentType()).contains("application/problem+json");
        assertThat(new ObjectMapper().readTree(response.getContentAsString()).get("status").asInt())
                .isEqualTo(429);
    }
}
