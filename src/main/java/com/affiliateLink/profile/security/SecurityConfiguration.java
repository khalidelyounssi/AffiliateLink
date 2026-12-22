package com.affiliateLink.profile.security;

import com.affiliateLink.profile.entity.ProfileStatus;
import com.affiliateLink.profile.repository.ProfileRepository;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;
import jakarta.servlet.DispatcherType;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.crypto.password.Pbkdf2PasswordEncoder;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.web.servlet.HandlerExceptionResolver;
import org.springframework.security.web.util.matcher.OrRequestMatcher;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.time.Duration;
import java.util.Base64;
import java.util.List;

@Configuration
class SecurityConfiguration {
    @Bean
    PasswordEncoder passwordEncoder() {
        return Pbkdf2PasswordEncoder.defaultsForSpringSecurity_v5_8();
    }

    @Bean
    SecretKey jwtKey(@Value("${app.security.jwt-key}") String encodedKey) {
        byte[] key = Base64.getDecoder().decode(encodedKey);
        if (key.length < 32) {
            throw new IllegalArgumentException("La clé JWT doit contenir au moins 32 octets");
        }
        return new SecretKeySpec(key, "HmacSHA256");
    }

    @Bean
    JwtEncoder jwtEncoder(SecretKey key) {
        return NimbusJwtEncoder.withSecretKey(key).build();
    }

    @Bean
    JwtDecoder jwtDecoder(SecretKey key) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(key).build();
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                new JwtTimestampValidator(Duration.ZERO), new JwtIssuerValidator(AccessTokens.ISSUER),
                new JwtClaimValidator<>("exp", expiration -> expiration != null)));
        return decoder;
    }

    @Bean
    @Order(1)
    SecurityFilterChain publicEndpoints(HttpSecurity http) {
        var paths = PathPatternRequestMatcher.withDefaults();
        return stateless(http)
                .securityMatcher(new OrRequestMatcher(paths.matcher(HttpMethod.POST, "/api/advertisers"),
                        paths.matcher(HttpMethod.POST, "/api/publishers"),
                        paths.matcher(HttpMethod.POST, "/api/auth/login"),
                        paths.matcher(HttpMethod.POST, "/api/auth/refresh"),
                        paths.matcher(HttpMethod.POST, "/api/auth/logout"),
                        paths.matcher(HttpMethod.GET, "/r/{code}")))
                .authorizeHttpRequests(requests -> requests.anyRequest().permitAll())
                .build();
    }

    @Bean
    SecurityFilterChain protectedEndpoints(HttpSecurity http, ProfileRepository profiles,
            @Qualifier("handlerExceptionResolver") HandlerExceptionResolver resolver) {
        AuthenticationEntryPoint unauthorized = (request, response, exception) -> {
            response.setHeader("WWW-Authenticate", "Bearer");
            resolver.resolveException(request, response, null, exception);
        };
        return stateless(http)
                .authorizeHttpRequests(requests -> requests
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers(HttpMethod.PATCH, "/api/admin/profiles/{id}/status").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/advertisers", "/api/publishers").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/advertisers/{id}").access(profileAccess("ADVERTISER"))
                        .requestMatchers(HttpMethod.GET, "/api/publishers/{id}").access(profileAccess("PUBLISHER"))
                        .requestMatchers(HttpMethod.GET, "/api/offres", "/api/offres/{id}", "/api/campaigns")
                                .hasAnyRole("ADVERTISER", "PUBLISHER", "ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/offres", "/api/offres/{id}/campaigns")
                                .hasRole("ADVERTISER")
                        .requestMatchers(HttpMethod.PUT, "/api/offres/{id}").hasRole("ADVERTISER")
                        .requestMatchers(HttpMethod.PATCH, "/api/campaigns/{id}/status").hasRole("ADVERTISER")
                        .requestMatchers(HttpMethod.POST, "/api/v1/campaigns/{id}/participations").hasRole("PUBLISHER")
                        .requestMatchers(HttpMethod.POST, "/api/v1/postbacks").hasRole("ADVERTISER")
                        .requestMatchers(HttpMethod.PATCH, "/api/v1/commissions/{id}").hasRole("ADVERTISER")
                        .requestMatchers(HttpMethod.GET, "/api/v1/campaigns/{campaignId}/commissions").hasRole("ADVERTISER")
                        .requestMatchers(HttpMethod.GET, "/api/v1/publishers/me/dashboard").hasRole("PUBLISHER")
                        .requestMatchers(HttpMethod.GET, "/api/v1/advertisers/me/dashboard").hasRole("ADVERTISER")
                        .anyRequest().denyAll())
                .exceptionHandling(errors -> errors
                        .authenticationEntryPoint(unauthorized)
                        .accessDeniedHandler((request, response, exception) ->
                                resolver.resolveException(request, response, null, exception)))
                .oauth2ResourceServer(resource -> resource.authenticationEntryPoint(unauthorized).jwt(jwt -> jwt.jwtAuthenticationConverter(token -> {
                    long id;
                    try {
                        id = Long.parseLong(token.getSubject());
                    } catch (NumberFormatException exception) {
                        throw new InvalidBearerTokenException("Jeton invalide");
                    }
                    var profile = profiles.findById(id)
                            .filter(account -> account.getStatus() == ProfileStatus.ACTIVE)
                            .orElseThrow(() -> new InvalidBearerTokenException("Jeton invalide"));
                    return new JwtAuthenticationToken(token,
                            List.of(new SimpleGrantedAuthority(AccessTokens.authority(profile))));
                })))
                .build();
    }

    private AuthorizationManager<RequestAuthorizationContext> profileAccess(String role) {
        return (authentication, context) -> {
            var account = authentication.get();
            String profileId = context.getVariables().get("id");
            boolean allowed = account.getAuthorities().stream().anyMatch(authority ->
                    authority.getAuthority().equals("ROLE_ADMIN")
                            || (authority.getAuthority().equals("ROLE_" + role)
                                && account.getName().equals(profileId)));
            return new AuthorizationDecision(allowed);
        };
    }

    private HttpSecurity stateless(HttpSecurity http) {
        return http.csrf(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .requestCache(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS));
    }
}
