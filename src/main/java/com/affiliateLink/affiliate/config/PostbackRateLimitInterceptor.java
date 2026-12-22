package com.affiliateLink.affiliate.config;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.List;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.web.servlet.HandlerInterceptor;
import tools.jackson.databind.ObjectMapper;

public class PostbackRateLimitInterceptor implements HandlerInterceptor {
    private final PostbackRateLimiter limiter;
    private final ObjectMapper mapper;

    public PostbackRateLimitInterceptor(PostbackRateLimiter limiter, ObjectMapper mapper) {
        this.limiter = limiter;
        this.mapper = mapper;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws Exception {
        if (!"POST".equals(request.getMethod()) || request.getUserPrincipal() == null) {
            return true;
        }

        long retryAfter = limiter.acquire(Long.valueOf(request.getUserPrincipal().getName()));
        if (retryAfter == 0) {
            return true;
        }

        var problem = ProblemDetail.forStatusAndDetail(HttpStatus.TOO_MANY_REQUESTS,
                "Limite de déclarations dépassée. Réessayez plus tard.");
        problem.setTitle("Trop de déclarations");
        problem.setProperty("errors", List.of());
        response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
        response.setHeader(HttpHeaders.RETRY_AFTER, Long.toString(retryAfter));
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        mapper.writeValue(response.getOutputStream(), problem);
        return false;
    }
}
