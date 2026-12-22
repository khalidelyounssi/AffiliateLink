package com.affiliateLink.affiliate.dto;

import java.math.BigDecimal;

public record CampaignPerformance(
        Long campaignId,
        String status,
        BigDecimal budget,
        BigDecimal engaged,
        BigDecimal remaining,
        Performance performance) {}
