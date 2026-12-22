package com.affiliateLink.affiliate.service;

import com.affiliateLink.affiliate.repository.CommissionRepository;
import com.affiliateLink.affiliate.repository.ConversionRepository;
import com.affiliateLink.common.event.BudgetEpuise;
import com.affiliateLink.common.exception.BusinessConflictException;
import com.affiliateLink.common.exception.InputValidationException;
import com.affiliateLink.offer.CampaignSnapshot;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.UUID;

@Service
public class CommissionService {
    private final CommissionRepository commissions;
    private final ConversionRepository conversions;
    private final ApplicationEventPublisher events;

    public CommissionService(CommissionRepository commissions, ConversionRepository conversions,
                             ApplicationEventPublisher events) {
        this.commissions = commissions;
        this.conversions = conversions;
        this.events = events;
    }

    // L'appelant doit déjà détenir le verrou de la campagne via OfferApi.
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean createForClick(UUID clickId, CampaignSnapshot campaign) {
        BigDecimal amount = fixedAmount(campaign);
        BigDecimal remaining = remainingBudget(campaign);
        if (remaining.compareTo(amount) < 0) {
            events.publishEvent(new BudgetEpuise(campaign.id()));
            return false;
        }

        Long publisherId = conversions.findAttribution(clickId).orElseThrow().publisherId();
        commissions.create(campaign.id(), publisherId, clickId, null, amount);
        signalIfExhausted(campaign, remaining.subtract(amount));
        return true;
    }

    // Aucun enregistrement n'est créé si le budget est insuffisant.
    // Le postback peut alors publier la pause et répondre 409 dans la même transaction.
    void requireAvailableBudget(CampaignSnapshot campaign, BigDecimal saleAmount) {
        BigDecimal amount = conversionAmount(campaign, saleAmount);
        BigDecimal remaining = remainingBudget(campaign);
        if (remaining.compareTo(amount) < 0) {
            signalIfExhausted(campaign, remaining);
            throw new BudgetInsufficientException();
        }
    }

    static class BudgetInsufficientException extends BusinessConflictException {
        BudgetInsufficientException() {
            super("Budget de campagne insuffisant");
        }
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void createForConversion(Long conversionId, UUID clickId, Long publisherId,
                                    CampaignSnapshot campaign, BigDecimal saleAmount) {
        BigDecimal amount = conversionAmount(campaign, saleAmount);
        BigDecimal remaining = remainingBudget(campaign);
        if (remaining.compareTo(amount) < 0) {
            throw new BusinessConflictException("Budget de campagne insuffisant");
        }
        commissions.create(campaign.id(), publisherId, clickId, conversionId, amount);
        signalIfExhausted(campaign, remaining.subtract(amount));
    }

    BigDecimal conversionAmount(CampaignSnapshot campaign, BigDecimal saleAmount) {
        if ("CPA_PERCENT".equals(campaign.payoutModel())) {
            if (saleAmount == null) {
                throw new InputValidationException("saleAmount", "Montant de la vente obligatoire pour CPA_PERCENT");
            }
            return saleAmount.multiply(campaign.payoutValue()).movePointLeft(2)
                    .setScale(2, RoundingMode.HALF_UP);
        }
        return fixedAmount(campaign);
    }

    private BigDecimal remainingBudget(CampaignSnapshot campaign) {
        return campaign.budget().subtract(commissions.engagedBudget(campaign.id()));
    }

    private BigDecimal fixedAmount(CampaignSnapshot campaign) {
        return campaign.payoutValue().setScale(2, RoundingMode.HALF_UP);
    }

    private void signalIfExhausted(CampaignSnapshot campaign, BigDecimal remaining) {
        boolean exhausted = remaining.signum() <= 0;
        boolean fixedPayout = !"CPA_PERCENT".equals(campaign.payoutModel());
        if (exhausted || (fixedPayout && remaining.compareTo(fixedAmount(campaign)) < 0)) {
            events.publishEvent(new BudgetEpuise(campaign.id()));
        }
    }
}
