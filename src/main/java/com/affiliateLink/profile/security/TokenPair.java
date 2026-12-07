package com.affiliateLink.profile.security;

record TokenPair(String accessToken, String refreshToken, long expiresIn) {
    @Override
    public String toString() {
        return "TokenPair";
    }
}
