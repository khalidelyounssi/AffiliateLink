package com.affiliateLink.affiliate.service;

import com.affiliateLink.affiliate.dto.ConversionResponse;
import com.affiliateLink.affiliate.dto.PostbackRequest;
import com.affiliateLink.affiliate.repository.ConversionRepository;
import com.affiliateLink.common.exception.BusinessConflictException;
import com.affiliateLink.common.exception.ResourceNotFoundException;
import com.affiliateLink.offer.CampaignSnapshot;
import com.affiliateLink.offer.OfferApi;
import com.affiliateLink.profile.ProfileApi;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PostbackServiceTest {
    private final ConversionRepository conversions = mock(ConversionRepository.class);
    private final ProfileApi profiles = mock(ProfileApi.class);
    private final OfferApi offers = mock(OfferApi.class);
    private final CommissionService commissions = mock(CommissionService.class);
    private final PostbackService service = new PostbackService(conversions, profiles, offers, commissions);
    private final UUID clickId = UUID.randomUUID();
    private final PostbackRequest request = new PostbackRequest(clickId, "CMD-1001",
            PostbackRequest.Type.SALE, null);

    @Test
    void createsConversionAndCommissionForOwnedCampaign() {
        CampaignSnapshot campaign = campaign(2L, "CPA_FIXED");
        var response = new ConversionResponse(10L, clickId, 2L, "CMD-1001", request.type(), null,
                Instant.now());
        when(conversions.findAttribution(clickId)).thenReturn(Optional.of(
                new ConversionRepository.Attribution(5L, 9L, Instant.now())));
        when(offers.lockCampaign(5L)).thenReturn(campaign);
        when(conversions.create(2L, request)).thenReturn(response);

        var result = service.register(2L, request);

        assertTrue(result.created());
        assertEquals(response, result.conversion());
        verify(commissions).createForConversion(10L, clickId, 9L, campaign, null);
    }

    @Test
    void repeatedOrderReturnsExistingConversionWithoutCommission() {
        var response = new ConversionResponse(10L, clickId, 2L, "CMD-1001", request.type(), null,
                Instant.now());
        when(conversions.findByOrder(2L, request.orderId())).thenReturn(Optional.of(response));

        var result = service.register(2L, request);

        assertFalse(result.created());
        assertEquals(response, result.conversion());
        verifyNoInteractions(commissions, offers);
    }

    @Test
    void conflictingOrderIsRejected() {
        var response = new ConversionResponse(10L, UUID.randomUUID(), 2L, "CMD-1001",
                request.type(), null, Instant.now());
        when(conversions.findByOrder(2L, request.orderId())).thenReturn(Optional.of(response));
        assertThrows(BusinessConflictException.class, () -> service.register(2L, request));
        verifyNoInteractions(commissions);
    }

    @Test
    void rejectsMissingClick() {
        assertThrows(ResourceNotFoundException.class, () -> service.register(2L, request));
        verifyNoInteractions(commissions);
    }

    @Test
    void rejectsOtherAdvertiser() {
        when(conversions.findAttribution(clickId)).thenReturn(Optional.of(
                new ConversionRepository.Attribution(5L, 9L, Instant.now())));
        when(offers.lockCampaign(5L)).thenReturn(campaign(3L, "CPA_FIXED"));

        assertThrows(AccessDeniedException.class, () -> service.register(2L, request));
        verifyNoInteractions(commissions);
    }

    @Test
    void rejectsClicksOlderThanThirtyDays() {
        when(conversions.findAttribution(clickId)).thenReturn(Optional.of(
                new ConversionRepository.Attribution(5L, 9L, Instant.now().minus(31, ChronoUnit.DAYS))));
        when(offers.lockCampaign(5L)).thenReturn(campaign(2L, "CPA_FIXED"));

        assertThrows(BusinessConflictException.class, () -> service.register(2L, request));
        verifyNoInteractions(commissions);
    }

    @Test
    void rejectsSaleForCpcCampaign() {
        when(conversions.findAttribution(clickId)).thenReturn(Optional.of(
                new ConversionRepository.Attribution(5L, 9L, Instant.now())));
        when(offers.lockCampaign(5L)).thenReturn(campaign(2L, "CPC"));

        assertThrows(BusinessConflictException.class, () -> service.register(2L, request));
        verifyNoInteractions(commissions);
    }

    private CampaignSnapshot campaign(Long owner, String model) {
        return new CampaignSnapshot(5L, 1L, owner, "ACTIVE", model, BigDecimal.TEN,
                LocalDate.now().minusDays(1), LocalDate.now().plusDays(1),
                new BigDecimal("1000.00"), "https://example.com");
    }
}
