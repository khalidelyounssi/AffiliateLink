package com.affiliateLink.affiliate.service;

import com.affiliateLink.affiliate.dto.ConversionResponse;
import com.affiliateLink.affiliate.dto.PostbackRequest;
import com.affiliateLink.affiliate.repository.ConversionRepository;
import com.affiliateLink.common.exception.BusinessConflictException;
import com.affiliateLink.common.exception.ResourceNotFoundException;
import com.affiliateLink.offer.CampaignSnapshot;
import com.affiliateLink.offer.OfferApi;
import com.affiliateLink.profile.ProfileApi;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

@Service
public class PostbackService {
    private final ConversionRepository conversions;
    private final ProfileApi profiles;
    private final OfferApi offers;
    private final CommissionService commissions;

    public PostbackService(ConversionRepository conversions, ProfileApi profiles, OfferApi offers,
                           CommissionService commissions) {
        this.conversions = conversions;
        this.profiles = profiles;
        this.offers = offers;
        this.commissions = commissions;
    }

    public record Result(ConversionResponse conversion, boolean created) {}

    @Transactional(noRollbackFor = CommissionService.BudgetInsufficientException.class)
    public Result register(Long advertiserId, PostbackRequest request) {
        // Le verrou du profil sérialise les commandes d'une même marque.
        profiles.requireActiveAdvertiser(advertiserId);

        var existing = conversions.findByOrder(advertiserId, request.orderId());
        if (existing.isPresent()) {
            ConversionResponse conversion = existing.get();
            if (!conversion.clickId().equals(request.clickId()) || conversion.type() != request.type()
                    || !sameAmount(conversion.saleAmount(), request.saleAmount())) {
                throw new BusinessConflictException("Ce numéro de commande est déjà associé à une autre déclaration");
            }
            return new Result(conversion, false);
        }

        var attribution = conversions.findAttribution(request.clickId())
                .orElseThrow(() -> new ResourceNotFoundException("Clic introuvable"));
        CampaignSnapshot campaign = offers.lockCampaign(attribution.campaignId());
        if (!campaign.advertiserId().equals(advertiserId)) {
            throw new AccessDeniedException("Ce clic appartient à une autre marque");
        }
        if (!campaign.isActive()) {
            throw new BusinessConflictException("Campagne inactive");
        }
        if (attribution.clickedAt().isBefore(Instant.now().minus(30, ChronoUnit.DAYS))) {
            throw new BusinessConflictException("Clic hors de la fenêtre d'attribution de 30 jours");
        }
        validateType(campaign, request.type());
        commissions.requireAvailableBudget(campaign, request.saleAmount());

        ConversionResponse conversion = conversions.create(advertiserId, request);
        commissions.createForConversion(conversion.id(), request.clickId(), attribution.publisherId(),
                campaign, request.saleAmount());
        return new Result(conversion, true);
    }

    private void validateType(CampaignSnapshot campaign, PostbackRequest.Type type) {
        boolean compatible = switch (campaign.payoutModel()) {
            case "CPL" -> type == PostbackRequest.Type.LEAD || type == PostbackRequest.Type.REGISTRATION;
            case "CPA_FIXED", "CPA_PERCENT" -> type == PostbackRequest.Type.SALE;
            default -> false;
        };
        if (!compatible) {
            throw new BusinessConflictException("Type de conversion incompatible avec le modèle de rémunération");
        }
    }

    private boolean sameAmount(BigDecimal left, BigDecimal right) {
        if (left == null || right == null) {
            return left == right;
        }
        return left.compareTo(right) == 0;
    }
}
