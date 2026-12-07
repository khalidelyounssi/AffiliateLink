package com.affiliateLink.offer;

import com.affiliateLink.offer.entity.*;
import com.affiliateLink.offer.repository.CampaignRepository;
import com.affiliateLink.offer.repository.OffreRepository;
import com.affiliateLink.profile.ProfileSuspended;
import com.affiliateLink.support.PostgresTestConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.modulith.test.ApplicationModuleTest;
import org.springframework.modulith.test.Scenario;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

@ApplicationModuleTest(mode = ApplicationModuleTest.BootstrapMode.DIRECT_DEPENDENCIES)
@Import(PostgresTestConfig.class)
@ActiveProfiles("test")
class OfferSuspensionIT {
    @Autowired OffreRepository offres;
    @Autowired CampaignRepository campaigns;

    @Test
    void suspensionPausesOnlyActiveCampaignsOfThatAdvertiser(Scenario scenario) {
        Long target = createCampaign(7L, true);
        Long draft = createCampaign(7L, false);
        Long other = createCampaign(9L, true);

        scenario.publish(new ProfileSuspended(7L))
                .andWaitAtMost(Duration.ofSeconds(10))
                .andWaitForStateChange(() -> statusOf(target),
                        status -> status == CampaignStatus.PAUSED)
                .andVerify(status -> {
                    assertThat(status).isEqualTo(CampaignStatus.PAUSED);
                    assertThat(statusOf(draft)).isEqualTo(CampaignStatus.DRAFT);
                    assertThat(statusOf(other)).isEqualTo(CampaignStatus.ACTIVE);
                });
    }

    private Long createCampaign(Long owner, boolean active) {
        Offre offre = offres.saveAndFlush(new Offre(owner, "Offre", "Description",
                "https://example.test", OfferNiche.TECH));
        LocalDate today = LocalDate.now();
        Campaign campaign = new Campaign("Campagne", today.minusDays(1), today.plusDays(10),
                BigDecimal.TEN, PayoutModel.CPC, BigDecimal.ONE);
        campaign.attachTo(offre);
        if (active) {
            campaign.changeStatus(CampaignStatus.ACTIVE, today);
        }
        return campaigns.saveAndFlush(campaign).getId();
    }

    private CampaignStatus statusOf(Long id) {
        return campaigns.findById(id).orElseThrow().getStatus();
    }
}