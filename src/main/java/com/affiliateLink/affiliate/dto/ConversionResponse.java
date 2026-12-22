package com.affiliateLink.affiliate.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record ConversionResponse(Long id, UUID clickId, Long advertiserId, String orderId,
                                 PostbackRequest.Type type, BigDecimal saleAmount, Instant createdAt) {}
