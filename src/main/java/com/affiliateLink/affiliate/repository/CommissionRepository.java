package com.affiliateLink.affiliate.repository;

import com.affiliateLink.affiliate.dto.CommissionResponse;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

@Repository
public class CommissionRepository {
    private static final RowMapper<CommissionResponse> COMMISSION = (row, index) ->
            new CommissionResponse(row.getLong("id"), row.getLong("campaign_id"),
                    row.getLong("publisher_id"), row.getObject("click_id", UUID.class),
                    row.getObject("conversion_id", Long.class), row.getBigDecimal("amount"),
                    CommissionResponse.Status.valueOf(row.getString("status")), row.getString("reason"),
                    row.getTimestamp("created_at").toInstant());

    private final JdbcTemplate jdbc;

    public CommissionRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public BigDecimal engagedBudget(Long campaignId) {
        return jdbc.queryForObject("""
                select coalesce(sum(amount), 0) from affiliate_commissions
                where campaign_id = ? and status <> 'REFUSEE'
                """, BigDecimal.class, campaignId);
    }

    public CommissionResponse create(Long campaignId, Long publisherId, UUID clickId,
                                     Long conversionId, BigDecimal amount) {
        return jdbc.queryForObject("""
                insert into affiliate_commissions(campaign_id, publisher_id, click_id, conversion_id, amount)
                values (?, ?, ?, ?, ?) returning *
                """, COMMISSION, campaignId, publisherId, clickId, conversionId, amount);
    }

    public Page<CommissionResponse> findByCampaign(Long campaignId, Pageable page) {
        var rows = jdbc.query("""
                select * from affiliate_commissions where campaign_id = ?
                order by id limit ? offset ?
                """, COMMISSION, campaignId, page.getPageSize(), page.getOffset());
        long count = jdbc.queryForObject("select count(*) from affiliate_commissions where campaign_id = ?",
                Long.class, campaignId);
        return new PageImpl<>(rows, page, count);
    }

    public Optional<CommissionResponse> findById(Long id) {
        return jdbc.query("select * from affiliate_commissions where id = ?", COMMISSION, id)
                .stream().findFirst();
    }

    public CommissionResponse decide(Long id, CommissionResponse.Status status, String reason) {
        return jdbc.queryForObject("""
                update affiliate_commissions set status = ?, reason = ?
                where id = ? returning *
                """, COMMISSION, status.name(), reason, id);
    }
}
