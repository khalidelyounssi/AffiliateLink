package com.affiliateLink.affiliate.service;

import com.affiliateLink.affiliate.dto.CommissionDecision;
import com.affiliateLink.affiliate.dto.CommissionResponse;
import com.affiliateLink.affiliate.repository.CommissionRepository;
import com.affiliateLink.common.exception.BusinessConflictException;
import com.affiliateLink.common.exception.InputValidationException;
import com.affiliateLink.offer.CampaignSnapshot;
import com.affiliateLink.offer.OfferApi;
import com.affiliateLink.profile.ProfileApi;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

class CommissionDecisionServiceTest {
    private final CommissionRepository commissions = mock(CommissionRepository.class);
    private final OfferApi offers = mock(OfferApi.class);
    private final ProfileApi profiles = mock(ProfileApi.class);
    private final CommissionDecisionService service = new CommissionDecisionService(commissions, offers, profiles);

    @Test
    void ownerValidatesPendingCommission() {
        prepare(CommissionResponse.Status.EN_ATTENTE, 2L);
        service.decide(2L, 1L, new CommissionDecision(CommissionDecision.Decision.VALIDER, null));
        verify(commissions).decide(1L, CommissionResponse.Status.VALIDEE, null);
    }

    @Test
    void ownerRefusesPendingCommissionWithReason() {
        prepare(CommissionResponse.Status.EN_ATTENTE, 2L);
        service.decide(2L, 1L, new CommissionDecision(CommissionDecision.Decision.REFUSER, "Annulation"));
        verify(commissions).decide(1L, CommissionResponse.Status.REFUSEE, "Annulation");
    }

    @Test
    void refusesEmptyReason() {
        prepare(CommissionResponse.Status.EN_ATTENTE, 2L);
        assertThrows(InputValidationException.class, () -> service.decide(2L, 1L,
                new CommissionDecision(CommissionDecision.Decision.REFUSER, " ")));
        verify(commissions, never()).decide(any(), any(), any());
    }

    @Test
    void refusesOtherOwner() {
        prepare(CommissionResponse.Status.EN_ATTENTE, 3L);
        assertThrows(AccessDeniedException.class, () -> service.decide(2L, 1L,
                new CommissionDecision(CommissionDecision.Decision.VALIDER, null)));
        verify(commissions, never()).decide(any(), any(), any());
    }

    @Test
    void refusesChangeOfFinalStatus() {
        prepare(CommissionResponse.Status.REFUSEE, 2L);
        assertThrows(BusinessConflictException.class, () -> service.decide(2L, 1L,
                new CommissionDecision(CommissionDecision.Decision.VALIDER, null)));
        verify(commissions, never()).decide(any(), any(), any());
    }

    private void prepare(CommissionResponse.Status status, Long owner) {
        when(commissions.findById(1L)).thenReturn(Optional.of(new CommissionResponse(1L, 5L, 9L,
                UUID.randomUUID(), 10L, new BigDecimal("50.00"), status, null, Instant.now())));
        when(offers.lockCampaign(5L)).thenReturn(new CampaignSnapshot(5L, 1L, owner,
                "PAUSED", "CPA_FIXED", new BigDecimal("50"),
                LocalDate.now().minusDays(1), LocalDate.now().plusDays(1),
                new BigDecimal("1000.00"), "https://example.com"));
    }
}
