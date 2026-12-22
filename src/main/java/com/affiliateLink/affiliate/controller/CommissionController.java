package com.affiliateLink.affiliate.controller;

import com.affiliateLink.affiliate.dto.CommissionDecision;
import com.affiliateLink.affiliate.dto.CommissionResponse;
import com.affiliateLink.affiliate.dto.DashboardPage;
import com.affiliateLink.affiliate.service.CommissionDecisionService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;

@RestController
public class CommissionController {
    private final CommissionDecisionService service;

    public CommissionController(CommissionDecisionService service) {
        this.service = service;
    }

    @GetMapping("/api/v1/campaigns/{campaignId}/commissions")
    public DashboardPage<CommissionResponse> list(@PathVariable Long campaignId,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size,
            Principal principal) {
        return service.list(Long.valueOf(principal.getName()), campaignId, page, size);
    }

    @PatchMapping("/api/v1/commissions/{id}")
    public CommissionResponse decide(@PathVariable Long id, @Valid @RequestBody CommissionDecision request,
                                     Principal principal) {
        return service.decide(Long.valueOf(principal.getName()), id, request);
    }
}
