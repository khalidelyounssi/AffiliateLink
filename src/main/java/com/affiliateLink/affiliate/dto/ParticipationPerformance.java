package com.affiliateLink.affiliate.dto;

public record ParticipationPerformance(
        Long participationId, Long campaignId, boolean active, Performance performance) {}
