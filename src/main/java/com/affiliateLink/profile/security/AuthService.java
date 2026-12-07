package com.affiliateLink.profile.security;

import com.affiliateLink.profile.entity.Profile;
import com.affiliateLink.profile.entity.ProfileStatus;
import com.affiliateLink.profile.repository.ProfileRepository;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

@Service
class AuthService {
    private final ProfileRepository profiles;
    private final PasswordEncoder passwords;
    private final AccessTokens tokens;
    private final String dummyHash;

    AuthService(ProfileRepository profiles, PasswordEncoder passwords, AccessTokens tokens) {
        this.profiles = profiles;
        this.passwords = passwords;
        this.tokens = tokens;
        this.dummyHash = passwords.encode("unused-password-for-timing");
    }

    @Transactional(readOnly = true)
    public String login(String email, String password) {
        Profile profile = profiles.findByEmail(email.strip().toLowerCase(Locale.ROOT)).orElse(null);
        String hash = profile == null ? null : profile.passwordHash();
        boolean matches = passwords.matches(password, hash == null ? dummyHash : hash);
        if (!matches || hash == null || profile.getStatus() != ProfileStatus.ACTIVE) {
            throw new BadCredentialsException("Authentification requise ou invalide");
        }
        return tokens.issue(profile);
    }
}
