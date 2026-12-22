package com.affiliateLink.affiliate.repository;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

@Repository
public class ClickRepository {
    private final JdbcTemplate jdbc;

    public ClickRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public boolean hasRecentBillableClick(Long participationId, String ipHash, Instant cutoff) {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                select exists(select 1 from affiliate_clicks
                where participation_id = ? and ip_hash = ? and billable = true and clicked_at > ?)
                """, Boolean.class, participationId, ipHash, OffsetDateTime.ofInstant(cutoff, ZoneOffset.UTC)));
    }

    public void create(UUID id, Long participationId, String ipHash, Instant clickedAt, boolean billable) {
        jdbc.update("""
                insert into affiliate_clicks(id, participation_id, ip_hash, clicked_at, billable)
                values (?, ?, ?, ?, ?)
                """, id, participationId, ipHash, OffsetDateTime.ofInstant(clickedAt, ZoneOffset.UTC), billable);
    }

    public void markNonBillable(UUID clickId) {
        jdbc.update("update affiliate_clicks set billable = false where id = ?", clickId);
    }
}
