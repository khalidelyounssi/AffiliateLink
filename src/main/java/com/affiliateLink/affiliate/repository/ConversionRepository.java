package com.affiliateLink.affiliate.repository;

import com.affiliateLink.affiliate.dto.ConversionResponse;
import com.affiliateLink.affiliate.dto.PostbackRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

@Repository
public class ConversionRepository {
    private static final RowMapper<ConversionResponse> CONVERSION = (row, index) ->
            new ConversionResponse(
                    row.getLong("id"), row.getObject("click_id", UUID.class),
                    row.getLong("advertiser_id"), row.getString("order_id"),
                    PostbackRequest.Type.valueOf(row.getString("type")),
                    row.getBigDecimal("sale_amount"), row.getTimestamp("created_at").toInstant());

    private final JdbcTemplate jdbc;

    public ConversionRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public record Attribution(Long campaignId, Long publisherId, Instant clickedAt) {}

    public Optional<Attribution> findAttribution(UUID clickId) {
        return jdbc.query("""
                select p.campaign_id, p.publisher_id, c.clicked_at
                from affiliate_clicks c
                join affiliate_participations p on p.id = c.participation_id
                where c.id = ?
                """, (row, index) -> new Attribution(row.getLong("campaign_id"),
                        row.getLong("publisher_id"), row.getTimestamp("clicked_at").toInstant()), clickId)
                .stream().findFirst();
    }

    public Optional<ConversionResponse> findByOrder(Long advertiserId, String orderId) {
        return jdbc.query("""
                select * from affiliate_conversions where advertiser_id = ? and order_id = ?
                """, CONVERSION, advertiserId, orderId).stream().findFirst();
    }

    public ConversionResponse create(Long advertiserId, PostbackRequest request) {
        return jdbc.queryForObject("""
                insert into affiliate_conversions(click_id, advertiser_id, order_id, type, sale_amount)
                values (?, ?, ?, ?, ?) returning *
                """, CONVERSION, request.clickId(), advertiserId, request.orderId(),
                request.type().name(), request.saleAmount());
    }
}
