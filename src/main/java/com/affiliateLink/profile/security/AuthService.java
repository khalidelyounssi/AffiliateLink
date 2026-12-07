package com.affiliateLink.profile.security;

import com.affiliateLink.profile.entity.Profile;
import com.affiliateLink.profile.entity.ProfileStatus;
import com.affiliateLink.profile.repository.ProfileRepository;
import com.affiliateLink.profile.repository.RefreshTokenRepository;
import org.springframework.security.crypto.codec.Hex;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

@Service
class AuthService {
    private static final Duration REFRESH_LIFETIME = Duration.ofDays(7);
    private final SecureRandom random = new SecureRandom();
    private final RefreshTokenRepository refreshTokens;
    private final ProfileRepository profiles;
    private final PasswordEncoder passwords;
    private final AccessTokens tokens;
    private final String dummyHash;

    AuthService(ProfileRepository profiles, PasswordEncoder passwords, AccessTokens tokens,
            RefreshTokenRepository refreshTokens) {
        this.profiles = profiles;
        this.passwords = passwords;
        this.tokens = tokens;
        this.refreshTokens = refreshTokens;
        this.dummyHash = passwords.encode("unused-password-for-timing");
    }

    @Transactional
    public TokenPair login(String email, String password) {
        Profile profile = profiles.findLockedByEmail(email.strip().toLowerCase(Locale.ROOT)).orElse(null);
        String hash = profile == null ? null : profile.passwordHash();
        boolean matches = passwords.matches(password, hash == null ? dummyHash : hash);
        if (!matches || hash == null || profile.getStatus() != ProfileStatus.ACTIVE) {
            throw invalidCredentials();
        }
        return issuePair(profile);
    }

    @Transactional
    public TokenPair refresh(String refreshToken) {
        String digest = digest(refreshToken);
        Profile profile = refreshTokens.findProfileId(digest)
                .flatMap(profiles::findLockedById)
                .filter(account -> account.getStatus() == ProfileStatus.ACTIVE)
                .orElseThrow(AuthService::invalidCredentials);
        if (!refreshTokens.consume(digest, Instant.now())) {
            throw invalidCredentials();
        }
        return issuePair(profile);
    }

    @Transactional
    public void logout(String refreshToken) {
        refreshTokens.revoke(digest(refreshToken));
    }

    private TokenPair issuePair(Profile profile) {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String refresh = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        Instant now = Instant.now();
        refreshTokens.removeExpired(profile.getId(), now);
        refreshTokens.save(digest(refresh), profile.getId(), now.plus(REFRESH_LIFETIME));
        return new TokenPair(tokens.issue(profile), refresh, AccessTokens.LIFETIME_SECONDS);
    }

    private static String digest(String token) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.US_ASCII));
            return new String(Hex.encode(hash));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 indisponible", exception);
        }
    }

    private static BadCredentialsException invalidCredentials() {
        return new BadCredentialsException("Authentification requise ou invalide");
    }
}
