package com.affiliateLink.affiliate.repository;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public class ParticipationRepository {
    private final JdbcTemplate jdbc;

    public ParticipationRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public boolean exists(Long publisherId, Long campaignId) {
        return Boolean.TRUE.equals(jdbc.queryForObject(
                "select exists(select 1 from affiliate_participations where publisher_id = ? and campaign_id = ?)",
                Boolean.class, publisherId, campaignId));
    }

    public Long create(Long publisherId, Long campaignId, String code) {
        return jdbc.queryForObject("""
                insert into affiliate_participations(publisher_id, campaign_id, code)
                values (?, ?, ?) returning id
                """, Long.class, publisherId, campaignId, code);
    }

    public Optional<Participation> findByCode(String code) {
        return jdbc.query("""
                select id, publisher_id, campaign_id, active
                from affiliate_participations where code = ?
                """, (rs, row) -> new Participation(
                rs.getLong("id"), rs.getLong("publisher_id"), rs.getLong("campaign_id"),
                rs.getBoolean("active")), code).stream().findFirst();
    }

    public record Participation(Long id, Long publisherId, Long campaignId, boolean active) {}
}
