package com.affiliateLink.affiliate.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.beans.factory.annotation.Value;
import tools.jackson.databind.ObjectMapper;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class AffiliateWebConfiguration implements WebMvcConfigurer {
    private final PostbackRateLimitInterceptor postbackRateLimit;

    public AffiliateWebConfiguration(@Value("${affiliate.postback.rate-limit:60}") int limit, ObjectMapper mapper) {
        this.postbackRateLimit = new PostbackRateLimitInterceptor(new PostbackRateLimiter(limit), mapper);
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(postbackRateLimit).addPathPatterns("/api/v1/postbacks");
    }
}
