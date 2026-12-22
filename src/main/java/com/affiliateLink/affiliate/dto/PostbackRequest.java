package com.affiliateLink.affiliate.dto;

import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.util.UUID;

public record PostbackRequest(
        @NotNull UUID clickId,
        @NotBlank @Size(max = 200) String orderId,
        @NotNull Type type,
        @PositiveOrZero @Digits(integer = 17, fraction = 2) BigDecimal saleAmount) {

    public enum Type {
        LEAD, REGISTRATION, SALE
    }
}
