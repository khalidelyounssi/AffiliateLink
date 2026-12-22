package com.affiliateLink.affiliate.service;

import com.affiliateLink.affiliate.dto.*;
import com.affiliateLink.affiliate.repository.DashboardRepository;
import com.affiliateLink.common.exception.InputValidationException;
import com.affiliateLink.offer.OfferApi;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DashboardService {
    private final DashboardRepository dashboards;
    private final OfferApi offers;

    public DashboardService(DashboardRepository dashboards, OfferApi offers) {
        this.dashboards = dashboards;
        this.offers = offers;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public DashboardPage<ParticipationPerformance> publisher(Long publisherId, int page, int size) {
        var rows = dashboards.findParticipations(publisherId, pageRequest(page, size));
        return DashboardPage.from(rows.map(row -> new ParticipationPerformance(
                row.id(), row.campaignId(), row.active(), dashboards.forParticipation(row.id()))));
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public DashboardPage<CampaignPerformance> advertiser(Long advertiserId, int page, int size) {
        var campaigns = offers.listCampaignsByAdvertiser(advertiserId, pageRequest(page, size));
        return DashboardPage.from(campaigns.map(campaign -> {
            Performance performance = dashboards.forCampaign(campaign.id());
            var engaged = performance.pending().add(performance.validated());
            return new CampaignPerformance(campaign.id(), campaign.status(), campaign.budget(),
                    engaged, campaign.budget().subtract(engaged), performance);
        }));
    }

    private PageRequest pageRequest(int page, int size) {
        if (page < 0) {
            throw new InputValidationException("page", "La page doit être positive ou nulle");
        }
        if (size < 1 || size > 100) {
            throw new InputValidationException("size", "La taille doit être comprise entre 1 et 100");
        }
        return PageRequest.of(page, size);
    }
}
