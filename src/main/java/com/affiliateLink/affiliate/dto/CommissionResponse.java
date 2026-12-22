package com.affiliateLink.affiliate.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record CommissionResponse(Long id, Long campaignId, Long publisherId, UUID clickId,
                                 Long conversionId, BigDecimal amount, Status status, String reason,
                                 Instant createdAt) {
    public enum Status {
        EN_ATTENTE, VALIDEE, REFUSEE
    }
}
