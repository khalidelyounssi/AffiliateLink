package com.affiliateLink.affiliate.service;

import com.affiliateLink.affiliate.dto.CommissionDecision;
import com.affiliateLink.affiliate.dto.CommissionResponse;
import com.affiliateLink.affiliate.dto.DashboardPage;
import org.springframework.data.domain.PageRequest;
import com.affiliateLink.affiliate.repository.CommissionRepository;
import com.affiliateLink.common.exception.BusinessConflictException;
import com.affiliateLink.common.exception.InputValidationException;
import com.affiliateLink.common.exception.ResourceNotFoundException;
import com.affiliateLink.offer.OfferApi;
import com.affiliateLink.profile.ProfileApi;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CommissionDecisionService {
    private final CommissionRepository commissions;
    private final OfferApi offers;
    private final ProfileApi profiles;

    public CommissionDecisionService(CommissionRepository commissions, OfferApi offers, ProfileApi profiles) {
        this.commissions = commissions;
        this.offers = offers;
        this.profiles = profiles;
    }

    @Transactional
    public CommissionResponse decide(Long advertiserId, Long id, CommissionDecision request) {
        profiles.requireActiveAdvertiser(advertiserId);
        CommissionResponse commission = findCommission(id);
        var campaign = offers.lockCampaign(commission.campaignId());
        if (!campaign.advertiserId().equals(advertiserId)) {
            throw new AccessDeniedException("Cette commission appartient à une autre marque");
        }

        // Relire l'état après le verrou pour éviter deux décisions simultanées.
        commission = findCommission(id);
        if (commission.status() != CommissionResponse.Status.EN_ATTENTE) {
            throw new BusinessConflictException("Une commission décidée ne peut plus être modifiée");
        }

        if (request.decision() == CommissionDecision.Decision.REFUSER) {
            if (request.motif() == null || request.motif().isBlank()) {
                throw new InputValidationException("motif", "Le motif de refus est obligatoire");
            }
            return commissions.decide(id, CommissionResponse.Status.REFUSEE, request.motif());
        }
        return commissions.decide(id, CommissionResponse.Status.VALIDEE, null);
    }

    @Transactional(readOnly = true)
    public DashboardPage<CommissionResponse> list(Long advertiserId, Long campaignId, int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw new InputValidationException("page", "Pagination invalide : page >= 0 et taille de 1 à 100");
        }
        var campaign = offers.getCampaign(campaignId);
        if (!campaign.advertiserId().equals(advertiserId)) {
            throw new AccessDeniedException("Cette campagne appartient à une autre marque");
        }
        return DashboardPage.from(commissions.findByCampaign(campaignId, PageRequest.of(page, size)));
    }

    private CommissionResponse findCommission(Long id) {
        return commissions.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Commission introuvable"));
    }
}
