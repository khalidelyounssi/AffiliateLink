package com.affiliateLink.offer;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface OfferApi {
    CampaignSnapshot getCampaign(Long campaignId);

    CampaignSnapshot lockCampaign(Long campaignId);

    Page<CampaignSnapshot> listCampaignsByAdvertiser(Long advertiserId, Pageable pageable);
}
