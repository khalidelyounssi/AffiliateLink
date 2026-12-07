package com.affiliateLink.profile.security;

import com.affiliateLink.profile.entity.Profile;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class AccessTokensTest {
    private final SecurityConfiguration configuration = new SecurityConfiguration();
    private final javax.crypto.SecretKey signingKey = key();
    private final JwtEncoder encoder = configuration.jwtEncoder(signingKey);
    private final JwtDecoder decoder = configuration.jwtDecoder(signingKey);

    private static javax.crypto.SecretKey key() {
        byte[] seed = new byte[32];
        new SecureRandom().nextBytes(seed);
        return new SecurityConfiguration().jwtKey(Base64.getEncoder().encodeToString(seed));
    }

    @Test
    void issuedTokenHasProfileIdAndFiveMinuteLifetime() {
        Profile profile = mock(Profile.class);
        when(profile.getId()).thenReturn(42L);

        Jwt decoded = decoder.decode(new AccessTokens(encoder).issue(profile));

        assertThat(decoded.getSubject()).isEqualTo("42");
        assertThat(decoded.getExpiresAt()).isEqualTo(decoded.getIssuedAt().plusSeconds(300));
        assertThat(decoded.getClaims()).doesNotContainKeys("email", "password");
    }

    @Test
    void rejectsExpiredAndWrongSignatureTokens() {
        Instant past = Instant.now().minusSeconds(600);
        var expired = JwtClaimsSet.builder().issuer(AccessTokens.ISSUER).subject("42")
                .issuedAt(past).expiresAt(past.plusSeconds(300)).build();
        String value = encoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(), expired)).getTokenValue();

        assertThatThrownBy(() -> decoder.decode(value)).isInstanceOf(JwtException.class);
        Profile profile = mock(Profile.class);
        when(profile.getId()).thenReturn(42L);
        assertThatThrownBy(() -> decoder.decode(new AccessTokens(configuration.jwtEncoder(key())).issue(profile)))
                .isInstanceOf(JwtException.class);
    }

}
