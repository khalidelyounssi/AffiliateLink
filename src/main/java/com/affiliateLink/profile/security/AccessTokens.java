package com.affiliateLink.profile.security;

import com.affiliateLink.profile.entity.Administrator;
import com.affiliateLink.profile.entity.Advertiser;
import com.affiliateLink.profile.entity.Profile;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.UUID;

@Service
class AccessTokens {
    static final String ISSUER = "affiliatelink";
    static final long LIFETIME_SECONDS = 300;

    private final JwtEncoder encoder;

    AccessTokens(JwtEncoder encoder) {
        this.encoder = encoder;
    }

    String issue(Profile profile) {
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(ISSUER)
                .subject(profile.getId().toString())
                .id(UUID.randomUUID().toString())
                .issuedAt(now)
                .expiresAt(now.plusSeconds(LIFETIME_SECONDS))
                .build();
        return encoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
    }

    static String authority(Profile profile) {
        if (profile instanceof Administrator) {
            return "ROLE_ADMIN";
        }
        if (profile instanceof Advertiser) {
            return "ROLE_ADVERTISER";
        }
        return "ROLE_PUBLISHER";
    }
}
