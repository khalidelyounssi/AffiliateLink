package com.affiliateLink.affiliate.service;

import com.affiliateLink.affiliate.repository.ClickRepository;
import com.affiliateLink.affiliate.repository.ParticipationRepository;
import com.affiliateLink.affiliate.repository.ParticipationRepository.Participation;
import com.affiliateLink.common.exception.ResourceNotFoundException;
import com.affiliateLink.offer.CampaignSnapshot;
import com.affiliateLink.offer.OfferApi;
import com.affiliateLink.profile.ProfileApi;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Base64;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class TrackingServiceTest {
    private final ParticipationRepository participations = mock(ParticipationRepository.class);
    private final ClickRepository clicks = mock(ClickRepository.class);
    private final OfferApi offers = mock(OfferApi.class);
    private final ProfileApi profiles = mock(ProfileApi.class);
    private final CommissionService commissions = mock(CommissionService.class);
    private final TrackingService service = new TrackingService(participations, clicks, offers, profiles,
            commissions, Base64.getEncoder().encodeToString(new byte[32]));

    @Test
    void firstClickUsesAnOpaqueIdAndHashAndPreservesQuery() {
        var campaign = prepare("ACTIVE", "CPC");
        when(commissions.createForClick(any(), eq(campaign))).thenReturn(true);
        var redirect = service.track("code", "127.0.0.1");
        var id = ArgumentCaptor.forClass(UUID.class);
        var hash = ArgumentCaptor.forClass(String.class);
        verify(clicks).create(id.capture(), eq(1L), hash.capture(), any(), eq(true));
        assertThat(hash.getValue()).hasSize(64).isNotEqualTo("127.0.0.1");
        assertThat(redirect.toString()).isEqualTo("https://example.com/product?category=beauty&aff_click_id=" + id.getValue());
        verify(commissions).createForClick(id.getValue(), campaign);
    }

    @Test
    void repeatedClickRedirectsWithoutPayingAgain() {
        prepare("ACTIVE", "CPC");
        when(clicks.hasRecentBillableClick(eq(1L), anyString(), any())).thenReturn(true);

        assertThat(service.track("code", "127.0.0.1").toString()).contains("aff_click_id=");
        verify(clicks).create(any(), eq(1L), anyString(), any(), eq(false));
        verifyNoInteractions(commissions);
    }

    @Test
    void saleCampaignRecordsClickWithoutCommission() {
        prepare("ACTIVE", "CPA_FIXED");

        assertThat(service.track("code", "127.0.0.1").toString()).contains("aff_click_id=");
        verify(clicks).create(any(), eq(1L), anyString(), any(), eq(true));
        verifyNoInteractions(commissions);
    }

    @Test
    void rejectsUnknownAndPausedLinks() {
        assertThatThrownBy(() -> service.track("unknown", "127.0.0.1"))
                .isInstanceOf(ResourceNotFoundException.class);
        prepare("PAUSED", "CPC");
        assertThatThrownBy(() -> service.track("code", "127.0.0.1"))
                .isInstanceOf(ResourceNotFoundException.class);
        verifyNoInteractions(clicks, commissions);
    }

    private CampaignSnapshot prepare(String status, String model) {
        var campaign = new CampaignSnapshot(15L, 10L, 2L, status, model, BigDecimal.TEN,
                LocalDate.now().minusDays(1), LocalDate.now().plusDays(1), BigDecimal.valueOf(1000),
                "https://example.com/product?category=beauty");
        when(participations.findByCode("code")).thenReturn(Optional.of(new Participation(1L, 7L, 15L, true)));
        when(offers.getCampaign(15L)).thenReturn(campaign);
        when(offers.lockCampaign(15L)).thenReturn(campaign);
        return campaign;
    }
}
