package com.affiliateLink.offer.service;

import com.affiliateLink.common.event.BudgetEpuise;
import com.affiliateLink.offer.CampagneArretee;
import com.affiliateLink.offer.entity.Campaign;
import com.affiliateLink.offer.entity.CampaignStatus;
import com.affiliateLink.offer.repository.CampaignRepository;
import com.affiliateLink.offer.repository.OffreRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

import java.time.LocalDate;

@Component
public class BudgetEpuiseListener {
    private final CampaignRepository campaigns;
    private final OffreRepository offres;
    private final ApplicationEventPublisher events;

    public BudgetEpuiseListener(CampaignRepository campaigns, OffreRepository offres,
                               ApplicationEventPublisher events) {
        this.campaigns = campaigns;
        this.offres = offres;
        this.events = events;
    }

    @ApplicationModuleListener
    public void on(BudgetEpuise event) {
        Long offreId = campaigns.findOffreId(event.campaignId()).orElse(null);
        if (offreId == null) {
            return;
        }
        offres.findLockedById(offreId).orElseThrow();
        Campaign campaign = campaigns.findById(event.campaignId()).orElseThrow();
        if (campaign.getStatus() == CampaignStatus.ACTIVE) {
            campaign.changeStatus(CampaignStatus.PAUSED, LocalDate.now());
            campaigns.flush();
            events.publishEvent(new CampagneArretee(campaign.getId()));
        }
    }
}
