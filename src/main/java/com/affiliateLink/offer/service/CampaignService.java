package com.affiliateLink.offer.service;

import com.affiliateLink.common.exception.*;
import com.affiliateLink.profile.ProfileApi;
import com.affiliateLink.offer.CampagneArretee;
import org.springframework.context.ApplicationEventPublisher;
import com.affiliateLink.offer.dto.*;
import com.affiliateLink.offer.entity.*;
import com.affiliateLink.offer.mapper.CampaignMapper;
import com.affiliateLink.offer.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.transaction.annotation.Transactional;
import org.slf4j.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Service
public class CampaignService {
    private static final Logger log = LoggerFactory.getLogger(CampaignService.class);
    private final CampaignRepository campaigns;
    private final OffreRepository offres;
    private final ProfileApi profiles;
    private final CampaignMapper mapper;
    private final ApplicationEventPublisher events;

    public CampaignService(
            CampaignRepository campaigns,
            OffreRepository offres,
            ProfileApi profiles,
            CampaignMapper mapper, ApplicationEventPublisher events) {
        this.campaigns = campaigns;
        this.offres = offres;
        this.profiles = profiles;
        this.mapper = mapper;
        this.events = events;
    }

    @Transactional
    public CampaignResponse create(Long offreId, Long advertiserId, CreateCampaignRequest request) {
        Long owner =
                offres.findAdvertiserId(offreId)
                        .orElseThrow(() -> new ResourceNotFoundException("Offre introuvable"));
        requireOwner(owner, advertiserId);
        Offre offre =
                offres.findLockedById(offreId)
                        .orElseThrow(() -> new ResourceNotFoundException("Offre introuvable"));
        validate(request);
        Campaign campaign = mapper.toEntity(request);
        campaign.attachTo(offre);
        Campaign saved = campaigns.saveAndFlush(campaign);
        log.info("Campaign {} created for offre {}", saved.getId(), offreId);
        return mapper.toResponse(saved);
    }

    private void requireOwner(Long owner, Long advertiserId) {
        if (!owner.equals(advertiserId)) {
            throw new AccessDeniedException("Campagne détenue par un autre advertiser");
        }
        profiles.requireActiveAdvertiser(advertiserId);
    }

    private void validate(CreateCampaignRequest request) {
        if (!request.endDate().isAfter(request.startDate())) {
            throw new InputValidationException("endDate", "Doit être après startDate");
        }
        if (request.payoutModel() == PayoutModel.CPA_PERCENT) {
            if (request.payoutValue().compareTo(BigDecimal.ZERO) < 0
                    || request.payoutValue().compareTo(new BigDecimal("100")) > 0) {
                throw new InputValidationException("payoutValue", "Pourcentage entre 0 et 100");
            }
        } else if (request.payoutValue().compareTo(BigDecimal.ZERO) <= 0) {
            throw new InputValidationException("payoutValue", "Doit être strictement positif");
        }
    }

    @Transactional
    public void changeStatus(Long id, Long advertiserId, CampaignStatus next) {
        Long offreId =
                campaigns
                        .findOffreId(id)
                        .orElseThrow(() -> new ResourceNotFoundException("Campagne introuvable"));
        Long owner =
                offres.findAdvertiserId(offreId)
                        .orElseThrow(() -> new ResourceNotFoundException("Offre introuvable"));
        requireOwner(owner, advertiserId);
        offres.findLockedById(offreId)
                .orElseThrow(() -> new ResourceNotFoundException("Offre introuvable"));
        Campaign target =
                campaigns
                        .findById(id)
                        .orElseThrow(() -> new ResourceNotFoundException("Campagne introuvable"));
        LocalDate today = LocalDate.now();
        target.checkTransition(next, today);
        if (next == CampaignStatus.ACTIVE) {
            for (Campaign old :
                    campaigns.findByOffreIdAndStatusOrderByIdAsc(offreId, CampaignStatus.ACTIVE)) {
                old.changeStatus(CampaignStatus.PAUSED, today);
                events.publishEvent(new CampagneArretee(old.getId()));
            }
            campaigns.flush();
        }
        target.changeStatus(next, today);
        campaigns.flush();
        if (next == CampaignStatus.PAUSED || next == CampaignStatus.ENDED) {
            events.publishEvent(new CampagneArretee(target.getId()));
        }
        log.info("Campaign {} changed to {}", id, next);
    }

    @Transactional(readOnly = true)
    public List<CampaignResponse> findByStatus(CampaignStatus status) {
        return mapper.toResponses(campaigns.findByStatusOrderByIdAsc(status));
    }
}
