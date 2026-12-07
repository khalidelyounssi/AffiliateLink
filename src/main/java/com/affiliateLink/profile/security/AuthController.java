package com.affiliateLink.profile.security;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
class AuthController {
    private final AuthService service;

    AuthController(AuthService service) {
        this.service = service;
    }

    @PostMapping("/login")
    ResponseEntity<TokenResponse> login(@Valid @RequestBody LoginRequest request) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(new TokenResponse(service.login(request.email(), request.password()),
                        AccessTokens.LIFETIME_SECONDS));
    }

    record LoginRequest(@NotBlank @Email @Size(max = 254) String email,
                        @NotBlank @Size(max = 128) String password) {
        @Override
        public String toString() {
            return "LoginRequest";
        }
    }

    record TokenResponse(String accessToken, long expiresIn) {
        @Override
        public String toString() {
            return "TokenResponse";
        }
    }
}
