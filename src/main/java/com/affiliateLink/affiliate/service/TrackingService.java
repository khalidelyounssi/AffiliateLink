package com.affiliateLink.affiliate.service;

import com.affiliateLink.affiliate.repository.ClickRepository;
import com.affiliateLink.affiliate.repository.ParticipationRepository;
import com.affiliateLink.common.exception.BusinessConflictException;
import com.affiliateLink.common.exception.ResourceNotFoundException;
import com.affiliateLink.offer.OfferApi;
import com.affiliateLink.profile.ProfileApi;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.util.UriComponentsBuilder;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;

@Service
public class TrackingService {
    private final ParticipationRepository participations;
    private final ClickRepository clicks;
    private final OfferApi offers;
    private final ProfileApi profiles;
    private final CommissionService commissions;
    private final SecretKeySpec ipHashKey;

    public TrackingService(ParticipationRepository participations, ClickRepository clicks,
                           OfferApi offers, ProfileApi profiles, CommissionService commissions,
                           @Value("${app.affiliate.ip-hash-key:${app.security.jwt-key}}") String encodedKey) {
        this.participations = participations;
        this.clicks = clicks;
        this.offers = offers;
        this.profiles = profiles;
        this.commissions = commissions;
        this.ipHashKey = new SecretKeySpec(Base64.getDecoder().decode(encodedKey), "HmacSHA256");
    }

    @Transactional
    public URI track(String code, String ipAddress) {
        var participation = participations.findByCode(code)
                .orElseThrow(() -> new ResourceNotFoundException("Lien introuvable"));
        if (!participation.active()) {
            throw new ResourceNotFoundException("Lien introuvable");
        }

        // Acquire profile lock first, then the offer lock, as in the Offer module.
        var snapshot = offers.getCampaign(participation.campaignId());
        try {
            profiles.requireActiveAdvertiser(snapshot.advertiserId());
        } catch (BusinessConflictException exception) {
            throw new ResourceNotFoundException("Lien introuvable");
        }
        var campaign = offers.lockCampaign(participation.campaignId());
        if (!campaign.isActive() || !participations.findByCode(code).orElseThrow().active()) {
            throw new ResourceNotFoundException("Lien introuvable");
        }

        UUID clickId = UUID.randomUUID();
        Instant now = Instant.now();
        String ipHash = hashIp(ipAddress);
        boolean billable = !clicks.hasRecentBillableClick(participation.id(), ipHash,
                now.minus(Duration.ofMinutes(10)));
        clicks.create(clickId, participation.id(), ipHash, now, billable);

        if (billable && "CPC".equals(campaign.payoutModel())) {
            if (!commissions.createForClick(clickId, campaign)) {
                clicks.markNonBillable(clickId);
            }
        }
        return UriComponentsBuilder.fromUriString(campaign.landingUrl())
                .replaceQueryParam("aff_click_id", clickId)
                .build(true).toUri();
    }

    private String hashIp(String ipAddress) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(ipHashKey);
            return HexFormat.of().formatHex(mac.doFinal(("affiliate-ip:" + ipAddress)
                    .getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("Impossible de hacher l'adresse IP", exception);
        }
    }
}
