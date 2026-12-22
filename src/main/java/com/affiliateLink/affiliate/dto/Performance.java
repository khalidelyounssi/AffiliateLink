package com.affiliateLink.affiliate.dto;

import java.math.BigDecimal;
import java.util.List;

public record Performance(
        long clicks,
        long billableClicks,
        long nonBillableClicks,
        long conversions,
        BigDecimal pending,
        BigDecimal validated,
        BigDecimal refused,
        List<Refusal> refusals) {
    public record Refusal(Long commissionId, BigDecimal amount, String reason) {}
}
