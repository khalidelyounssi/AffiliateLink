package com.affiliateLink.affiliate.controller;

import com.affiliateLink.affiliate.service.TrackingService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
public class RedirectionController {
    private final TrackingService tracking;

    public RedirectionController(TrackingService tracking) {
        this.tracking = tracking;
    }

    @GetMapping("/r/{code}")
    public ResponseEntity<Void> redirect(@PathVariable String code, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.FOUND)
                .location(tracking.track(code, request.getRemoteAddr()))
                .build();
    }
}
