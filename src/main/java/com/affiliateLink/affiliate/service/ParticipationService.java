package com.affiliateLink.affiliate.service;

import com.affiliateLink.affiliate.dto.ParticipationResponse;
import com.affiliateLink.affiliate.repository.ParticipationRepository;
import com.affiliateLink.common.exception.BusinessConflictException;
import com.affiliateLink.offer.OfferApi;
import com.affiliateLink.profile.ProfileApi;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class ParticipationService {
    private final ParticipationRepository participations;
    private final ProfileApi profiles;
    private final OfferApi offers;
    private final String baseUrl;

    public ParticipationService(ParticipationRepository participations, ProfileApi profiles, OfferApi offers,
                                @Value("${app.affiliate.base-url:http://localhost:8081}") String baseUrl) {
        this.participations = participations;
        this.profiles = profiles;
        this.offers = offers;
        this.baseUrl = baseUrl;
    }

    @Transactional
    public ParticipationResponse join(Long publisherId, Long campaignId) {
        profiles.requireActivePublisher(publisherId);
        var campaign = offers.lockCampaign(campaignId);
        if (!campaign.isActive()) {
            throw new BusinessConflictException("Campagne non active");
        }
        if (participations.exists(publisherId, campaignId)) {
            throw new BusinessConflictException("Vous participez déjà à cette campagne");
        }
        String code = UUID.randomUUID().toString();
        Long id = participations.create(publisherId, campaignId, code);
        return new ParticipationResponse(id, publisherId, campaignId, baseUrl + "/r/" + code);
    }
}
