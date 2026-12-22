package com.affiliateLink.affiliate.controller;

import com.affiliateLink.affiliate.dto.ParticipationResponse;
import com.affiliateLink.affiliate.service.ParticipationService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;

@RestController
@RequestMapping("/api/v1/campaigns")
public class ParticipationController {
    private final ParticipationService service;

    public ParticipationController(ParticipationService service) {
        this.service = service;
    }

    @PostMapping("/{id}/participations")
    @ResponseStatus(HttpStatus.CREATED)
    public ParticipationResponse join(@PathVariable Long id, Principal principal) {
        return service.join(Long.valueOf(principal.getName()), id);
    }
}
