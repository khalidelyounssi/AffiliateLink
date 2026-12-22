package com.affiliateLink.affiliate.service;

import com.affiliateLink.affiliate.repository.ParticipationRepository;
import com.affiliateLink.common.exception.BusinessConflictException;
import com.affiliateLink.offer.CampaignSnapshot;
import com.affiliateLink.offer.OfferApi;
import com.affiliateLink.profile.ProfileApi;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ParticipationServiceTest {
    private final ParticipationRepository repository = mock(ParticipationRepository.class);
    private final ProfileApi profiles = mock(ProfileApi.class);
    private final OfferApi offers = mock(OfferApi.class);
    private final ParticipationService service = new ParticipationService(
            repository, profiles, offers, "http://localhost:8081");

    @Test
    void createsUniqueLinkForThePublisher() {
        when(offers.lockCampaign(15L)).thenReturn(campaign("ACTIVE"));
        when(repository.create(eq(7L), eq(15L), anyString())).thenReturn(1L);

        var response = service.join(7L, 15L);

        assertThat(response.id()).isEqualTo(1L);
        assertThat(response.publisherId()).isEqualTo(7L);
        assertThat(response.affiliateLink()).startsWith("http://localhost:8081/r/");
        verify(profiles).requireActivePublisher(7L);
        verify(repository).create(7L, 15L, response.affiliateLink().substring("http://localhost:8081/r/".length()));
    }

    @Test
    void refusesDuplicateParticipation() {
        when(offers.lockCampaign(15L)).thenReturn(campaign("ACTIVE"));
        when(repository.exists(7L, 15L)).thenReturn(true);

        assertThatThrownBy(() -> service.join(7L, 15L)).isInstanceOf(BusinessConflictException.class);
        verify(repository, never()).create(anyLong(), anyLong(), anyString());
    }

    @Test
    void refusesInactiveCampaign() {
        when(offers.lockCampaign(15L)).thenReturn(campaign("PAUSED"));

        assertThatThrownBy(() -> service.join(7L, 15L)).isInstanceOf(BusinessConflictException.class);
        verifyNoInteractions(repository);
    }

    @Test
    void refusesInactivePublisher() {
        doThrow(new BusinessConflictException("Publisher non actif")).when(profiles).requireActivePublisher(7L);

        assertThatThrownBy(() -> service.join(7L, 15L)).isInstanceOf(BusinessConflictException.class);
        verifyNoInteractions(repository, offers);
    }

    private CampaignSnapshot campaign(String status) {
        return new CampaignSnapshot(15L, 10L, 2L, status, "CPC", BigDecimal.TEN,
                LocalDate.now().minusDays(1), LocalDate.now().plusDays(1), BigDecimal.valueOf(1000),
                "https://example.com/product");
    }
}
