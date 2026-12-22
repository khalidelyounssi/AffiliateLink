package com.affiliateLink.affiliate.repository;

import com.affiliateLink.affiliate.dto.Performance;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class DashboardRepository {
    private final JdbcTemplate jdbc;

    public DashboardRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public record ParticipationRow(Long id, Long campaignId, boolean active) {}

    public Page<ParticipationRow> findParticipations(Long publisherId, Pageable pageable) {
        var rows = jdbc.query("""
                SELECT id, campaign_id, active FROM affiliate_participations
                WHERE publisher_id = ? ORDER BY id LIMIT ? OFFSET ?
                """, (rs, index) -> new ParticipationRow(rs.getLong("id"),
                rs.getLong("campaign_id"), rs.getBoolean("active")),
                publisherId, pageable.getPageSize(), pageable.getOffset());
        long total = jdbc.queryForObject(
                "SELECT COUNT(*) FROM affiliate_participations WHERE publisher_id = ?",
                Long.class, publisherId);
        return new PageImpl<>(rows, pageable, total);
    }

    public Performance forParticipation(Long participationId) {
        return performance("p.id", participationId);
    }

    public Performance forCampaign(Long campaignId) {
        return performance("p.campaign_id", campaignId);
    }

    private Performance performance(String column, Long id) {
        String clickScope = """
                FROM affiliate_clicks c
                JOIN affiliate_participations p ON p.id = c.participation_id
                WHERE %s = ?
                """.formatted(column);
        long[] clicks = jdbc.queryForObject("""
                SELECT COUNT(*), COUNT(*) FILTER (WHERE c.billable)
                """ + clickScope, (rs, i) -> new long[]{rs.getLong(1), rs.getLong(2)}, id);
        long conversions = jdbc.queryForObject("""
                SELECT COUNT(*) FROM affiliate_conversions v
                JOIN affiliate_clicks c ON c.id = v.click_id
                JOIN affiliate_participations p ON p.id = c.participation_id
                WHERE %s = ?
                """.formatted(column), Long.class, id);
        String commissionScope = """
                FROM affiliate_commissions m
                JOIN affiliate_clicks c ON c.id = m.click_id
                JOIN affiliate_participations p ON p.id = c.participation_id
                WHERE %s = ?
                """.formatted(column);
        BigDecimal[] totals = jdbc.queryForObject("""
                SELECT COALESCE(SUM(m.amount) FILTER (WHERE m.status = 'EN_ATTENTE'), 0),
                       COALESCE(SUM(m.amount) FILTER (WHERE m.status = 'VALIDEE'), 0),
                       COALESCE(SUM(m.amount) FILTER (WHERE m.status = 'REFUSEE'), 0)
                """ + commissionScope, (rs, i) -> new BigDecimal[]{
                rs.getBigDecimal(1), rs.getBigDecimal(2), rs.getBigDecimal(3)}, id);
        List<Performance.Refusal> refusals = jdbc.query(
                "SELECT m.id, m.amount, m.reason " + commissionScope
                        + " AND m.status = 'REFUSEE' ORDER BY m.id",
                (rs, i) -> new Performance.Refusal(rs.getLong(1), rs.getBigDecimal(2),
                        rs.getString(3)), id);
        return new Performance(clicks[0], clicks[1], clicks[0] - clicks[1], conversions,
                totals[0], totals[1], totals[2], refusals);
    }
}
