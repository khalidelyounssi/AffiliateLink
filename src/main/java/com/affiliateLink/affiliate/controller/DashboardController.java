package com.affiliateLink.affiliate.controller;

import com.affiliateLink.affiliate.dto.*;
import com.affiliateLink.affiliate.service.DashboardService;
import java.security.Principal;
import org.springframework.web.bind.annotation.*;

@RestController
public class DashboardController {
    private final DashboardService dashboards;

    public DashboardController(DashboardService dashboards) {
        this.dashboards = dashboards;
    }

    @GetMapping("/api/v1/publishers/me/dashboard")
    public DashboardPage<ParticipationPerformance> publisher(
            Principal principal,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return dashboards.publisher(Long.valueOf(principal.getName()), page, size);
    }

    @GetMapping("/api/v1/advertisers/me/dashboard")
    public DashboardPage<CampaignPerformance> advertiser(
            Principal principal,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return dashboards.advertiser(Long.valueOf(principal.getName()), page, size);
    }
}
