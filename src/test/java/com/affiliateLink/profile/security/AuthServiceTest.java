package com.affiliateLink.profile.security;

import com.affiliateLink.profile.entity.Advertiser;
import com.affiliateLink.profile.entity.ProfileStatus;
import com.affiliateLink.profile.repository.ProfileRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import com.affiliateLink.profile.repository.RefreshTokenRepository;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.security.authentication.BadCredentialsException;

import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class AuthServiceTest {
    private final ProfileRepository profiles = mock(ProfileRepository.class);
    private final AccessTokens tokens = mock(AccessTokens.class);
    private final Advertiser profile = new Advertiser("brand@example.test", "Brand", "Tech", "https://example.test");
    private AuthService service;

    private final RefreshTokenRepository refreshTokens = mock(RefreshTokenRepository.class);

    @BeforeEach
    void setup() {
        var passwords = new SecurityConfiguration().passwordEncoder();
        profile.setPasswordHash(passwords.encode("valid-password-123"));
        ReflectionTestUtils.setField(profile, "id", 42L);
        when(profiles.findLockedByEmail("brand@example.test")).thenReturn(Optional.of(profile));
        service = new AuthService(profiles, passwords, tokens, refreshTokens);
    }

    @Test
    void validCredentialsIssueTokenForActiveProfile() {
        profile.changeStatus(ProfileStatus.ACTIVE);
        when(tokens.issue(profile)).thenReturn("access");

        assertThat(service.login(" Brand@Example.test ", "valid-password-123").accessToken())
                .isEqualTo("access");
    }

    @Test
    void badPasswordAndUnknownAccountAreRejected() {
        profile.changeStatus(ProfileStatus.ACTIVE);
        assertThatThrownBy(() -> service.login("brand@example.test", "incorrect"))
                .isInstanceOf(BadCredentialsException.class);
        assertThatThrownBy(() -> service.login("unknown@example.test", "incorrect"))
                .isInstanceOf(BadCredentialsException.class);
        verifyNoInteractions(tokens);
    }

    @Test
    void pendingAndSuspendedAccountsAreRejected() {
        assertThatThrownBy(() -> service.login("brand@example.test", "valid-password-123"))
                .isInstanceOf(BadCredentialsException.class);
        profile.changeStatus(ProfileStatus.ACTIVE);
        profile.changeStatus(ProfileStatus.SUSPENDED);
        assertThatThrownBy(() -> service.login("brand@example.test", "valid-password-123"))
                .isInstanceOf(BadCredentialsException.class);
        verifyNoInteractions(tokens);
    }

    @Test
    void validRefreshIsConsumedAndRotated() {
        profile.changeStatus(ProfileStatus.ACTIVE);
        when(refreshTokens.findProfileId(anyString())).thenReturn(Optional.of(42L));
        when(profiles.findLockedById(42L)).thenReturn(Optional.of(profile));
        when(refreshTokens.consume(anyString(), any())).thenReturn(true, false);
        var ordered = inOrder(refreshTokens);

        TokenPair pair = service.refresh("previous-refresh");

        assertThat(pair.refreshToken()).hasSize(43).isNotEqualTo("previous-refresh");
        ordered.verify(refreshTokens).consume(anyString(), any());
        ordered.verify(refreshTokens).save(argThat(digest -> digest.length() == 64), eq(42L), any());
        assertThatThrownBy(() -> service.refresh("previous-refresh"))
                .isInstanceOf(BadCredentialsException.class);
    }

    @Test
    void revokedAndInactiveRefreshAreRejected() {
        assertThatThrownBy(() -> service.refresh("revoked"))
                .isInstanceOf(BadCredentialsException.class);

        when(refreshTokens.findProfileId(anyString())).thenReturn(Optional.of(42L));
        when(profiles.findLockedById(42L)).thenReturn(Optional.of(profile));
        assertThatThrownBy(() -> service.refresh("inactive"))
                .isInstanceOf(BadCredentialsException.class);
        verify(refreshTokens, never()).consume(anyString(), any());
        verifyNoInteractions(tokens);
    }

    @Test
    void logoutRevokesTheDigest() {
        service.logout("old-refresh");
        verify(refreshTokens).revoke(argThat(digest -> digest.length() == 64));
    }
}
