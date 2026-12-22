package com.affiliateLink.affiliate.service;

import com.affiliateLink.affiliate.repository.CommissionRepository;
import com.affiliateLink.affiliate.repository.ConversionRepository;
import com.affiliateLink.common.event.BudgetEpuise;
import com.affiliateLink.common.exception.BusinessConflictException;
import com.affiliateLink.common.exception.InputValidationException;
import com.affiliateLink.offer.CampaignSnapshot;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CommissionServiceTest {
    private final CommissionRepository commissions = mock(CommissionRepository.class);
    private final ConversionRepository conversions = mock(ConversionRepository.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final CommissionService service = new CommissionService(commissions, conversions, events);
    private final UUID clickId = UUID.randomUUID();

    @Test
    void cpcCreatesCommissionAndSignalsInsufficientRemainingBudget() {
        var campaign = campaign("CPC", "400");
        when(commissions.engagedBudget(5L)).thenReturn(new BigDecimal("400.00"));
        when(conversions.findAttribution(clickId)).thenReturn(Optional.of(
                new ConversionRepository.Attribution(5L, 9L, Instant.now())));

        assertTrue(service.createForClick(clickId, campaign));

        verify(commissions).create(5L, 9L, clickId, null, new BigDecimal("400.00"));
        verify(events).publishEvent(new BudgetEpuise(5L));
    }

    @Test
    void cpcDoesNotOverspend() {
        var campaign = campaign("CPC", "400");
        when(commissions.engagedBudget(5L)).thenReturn(new BigDecimal("800.00"));

        assertFalse(service.createForClick(clickId, campaign));

        verify(commissions, never()).create(any(), any(), any(), any(), any());
        verify(events).publishEvent(new BudgetEpuise(5L));
    }

    @Test
    void conversionDoesNotOverspend() {
        var campaign = campaign("CPA_FIXED", "50");
        when(commissions.engagedBudget(5L)).thenReturn(new BigDecimal("990.00"));

        assertThrows(BusinessConflictException.class,
                () -> service.createForConversion(10L, clickId, 9L, campaign, null));
        verify(commissions, never()).create(any(), any(), any(), any(), any());
    }

    @Test
    void fixedCommissionUsesRemainingBudget() {
        var campaign = campaign("CPA_FIXED", "50");
        when(commissions.engagedBudget(5L)).thenReturn(new BigDecimal("950.00"));

        service.createForConversion(10L, clickId, 9L, campaign, null);

        verify(commissions).create(5L, 9L, clickId, 10L, new BigDecimal("50.00"));
        verify(events).publishEvent(new BudgetEpuise(5L));
    }

    @Test
    void calculatesPercentageWithSaleAmount() {
        assertEquals(new BigDecimal("12.35"),
                service.conversionAmount(campaign("CPA_PERCENT", "10"), new BigDecimal("123.45")));
        assertThrows(InputValidationException.class,
                () -> service.conversionAmount(campaign("CPA_PERCENT", "10"), null));
    }

    private CampaignSnapshot campaign(String model, String payout) {
        return new CampaignSnapshot(5L, 1L, 2L, "ACTIVE", model, new BigDecimal(payout),
                LocalDate.now().minusDays(1), LocalDate.now().plusDays(1),
                new BigDecimal("1000.00"), "https://example.com");
    }
}
