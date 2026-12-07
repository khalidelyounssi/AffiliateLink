package com.affiliateLink.offer.controller;

import com.affiliateLink.offer.dto.*;
import com.affiliateLink.offer.entity.CampaignStatus;
import com.affiliateLink.offer.service.CampaignService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.net.URI;
import java.security.Principal;
import java.util.List;

@RestController
public class CampaignController {
    private final CampaignService service;

    public CampaignController(CampaignService service) {
        this.service = service;
    }

    @PostMapping("/api/offres/{id}/campaigns")
    public ResponseEntity<CampaignResponse> create(
            @PathVariable Long id, @Valid @RequestBody CreateCampaignRequest request, Principal principal) {
        CampaignResponse response = service.create(id, Long.valueOf(principal.getName()), request);
        return ResponseEntity.created(URI.create("/api/offres/" + id)).body(response);
    }

    @PatchMapping("/api/campaigns/{id}/status")
    public ResponseEntity<Void> changeStatus(
            @PathVariable Long id, @Valid @RequestBody ChangeCampaignStatusRequest request, Principal principal) {
        service.changeStatus(id, Long.valueOf(principal.getName()), request.status());
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/api/campaigns")
    public List<CampaignResponse> list(
            @RequestParam(defaultValue = "ACTIVE") CampaignStatus status) {
        return service.findByStatus(status);
    }
}
