package com.affiliateLink.profile.repository;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;

@Repository
public class RefreshTokenRepository {
    private final JdbcTemplate jdbc;

    public RefreshTokenRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<Long> findProfileId(String digest) {
        return jdbc.query("select profile_id from profile_refresh_tokens where digest = ?",
                (row, index) -> row.getLong("profile_id"), digest).stream().findFirst();
    }

    public void save(String digest, Long profileId, Instant expiresAt) {
        jdbc.update("insert into profile_refresh_tokens (digest, profile_id, expires_at) values (?, ?, ?)",
                digest, profileId, Timestamp.from(expiresAt));
    }

    public boolean consume(String digest, Instant now) {
        return jdbc.update("delete from profile_refresh_tokens where digest = ? and expires_at > ?",
                digest, Timestamp.from(now)) == 1;
    }

    public void revoke(String digest) {
        jdbc.update("delete from profile_refresh_tokens where digest = ?", digest);
    }

    public void revokeAll(Long profileId) {
        jdbc.update("delete from profile_refresh_tokens where profile_id = ?", profileId);
    }

    public void removeExpired(Long profileId, Instant now) {
        jdbc.update("delete from profile_refresh_tokens where profile_id = ? and expires_at <= ?",
                profileId, Timestamp.from(now));
    }
}
