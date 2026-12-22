package com.affiliateLink.affiliate.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CommissionDecision(@NotNull Decision decision, @Size(max = 1000) String motif) {
    public enum Decision {
        VALIDER, REFUSER
    }
}
