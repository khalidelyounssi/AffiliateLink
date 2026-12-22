package com.affiliateLink.affiliate.service;

import com.affiliateLink.affiliate.dto.Performance;
import com.affiliateLink.affiliate.repository.DashboardRepository;
import com.affiliateLink.common.exception.InputValidationException;
import com.affiliateLink.offer.CampaignSnapshot;
import com.affiliateLink.offer.OfferApi;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class DashboardServiceTest {
    private final DashboardRepository repository = mock(DashboardRepository.class);
    private final OfferApi offers = mock(OfferApi.class);
    private final DashboardService service = new DashboardService(repository, offers);
    private final Performance performance = new Performance(3, 2, 1, 2,
            new BigDecimal("20.00"), new BigDecimal("50.00"), new BigDecimal("50.00"),
            List.of(new Performance.Refusal(12L, new BigDecimal("50.00"), "Vente annulée")));

    @Test
    void publisherSeesOnlyOwnParticipationAndHistoricalPerformance() {
        var pageable = PageRequest.of(0, 1);
        when(repository.findParticipations(7L, pageable)).thenReturn(new PageImpl<>(
                List.of(new DashboardRepository.ParticipationRow(11L, 15L, false)), pageable, 2));
        when(repository.forParticipation(11L)).thenReturn(performance);

        var page = service.publisher(7L, 0, 1);

        assertThat(page.totalPages()).isEqualTo(2);
        assertThat(page.totalElements()).isEqualTo(2);
        assertThat(page.content()).hasSize(1);
        assertThat(page.content().get(0).active()).isFalse();
        assertThat(page.content().get(0).performance()).isEqualTo(performance);
        verify(repository).findParticipations(7L, pageable);
        verifyNoInteractions(offers);
    }

    @Test
    void advertiserBudgetExcludesRefusedCommissions() {
        var campaign = new CampaignSnapshot(15L, 2L, 8L, "PAUSED", "CPA_FIXED",
                new BigDecimal("50"), LocalDate.now(), LocalDate.now().plusDays(1),
                new BigDecimal("1000.00"), "https://example.test");
        var pageable = PageRequest.of(0, 20);
        when(offers.listCampaignsByAdvertiser(8L, pageable)).thenReturn(
                new PageImpl<>(List.of(campaign), pageable, 1));
        when(repository.forCampaign(15L)).thenReturn(performance);

        var result = service.advertiser(8L, 0, 20).content().get(0);

        assertThat(result.engaged()).isEqualByComparingTo("70");
        assertThat(result.remaining()).isEqualByComparingTo("930");
        verify(offers).listCampaignsByAdvertiser(8L, pageable);
    }

    @Test
    void invalidPaginationIsRejectedBeforeQuerying() {
        assertThatThrownBy(() -> service.publisher(7L, -1, 20))
                .isInstanceOf(InputValidationException.class);
        assertThatThrownBy(() -> service.advertiser(8L, 0, 101))
                .isInstanceOf(InputValidationException.class);
        verifyNoInteractions(repository, offers);
    }
}
