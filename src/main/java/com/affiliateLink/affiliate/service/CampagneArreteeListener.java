package com.affiliateLink.affiliate.service;

import com.affiliateLink.offer.CampagneArretee;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

@Component
public class CampagneArreteeListener {
    private final JdbcTemplate jdbc;

    public CampagneArreteeListener(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @ApplicationModuleListener
    public void on(CampagneArretee event) {
        jdbc.update("update affiliate_participations set active = false where campaign_id = ?",
                event.campaignId());
    }
}
