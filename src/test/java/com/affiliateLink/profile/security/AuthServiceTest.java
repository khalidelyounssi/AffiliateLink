package com.affiliateLink.profile.security;

import com.affiliateLink.profile.entity.Advertiser;
import com.affiliateLink.profile.entity.ProfileStatus;
import com.affiliateLink.profile.repository.ProfileRepository;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.BadCredentialsException;

import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class AuthServiceTest {
    private final ProfileRepository profiles = mock(ProfileRepository.class);
    private final AccessTokens tokens = mock(AccessTokens.class);
    private final Advertiser profile = new Advertiser("brand@example.test", "Brand", "Tech", "https://example.test");
    private AuthService service;

    @org.junit.jupiter.api.BeforeEach
    void setup() {
        var passwords = new SecurityConfiguration().passwordEncoder();
        profile.setPasswordHash(passwords.encode("valid-password-123"));
        when(profiles.findByEmail("brand@example.test")).thenReturn(Optional.of(profile));
        service = new AuthService(profiles, passwords, tokens);
    }

    @Test
    void validCredentialsIssueTokenForActiveProfile() {
        profile.changeStatus(ProfileStatus.ACTIVE);
        when(tokens.issue(profile)).thenReturn("access");

        assertThat(service.login(" Brand@Example.test ", "valid-password-123"))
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

}
