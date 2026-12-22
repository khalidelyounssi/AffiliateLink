package com.affiliateLink.affiliate.controller;

import com.affiliateLink.affiliate.dto.ConversionResponse;
import com.affiliateLink.affiliate.dto.PostbackRequest;
import com.affiliateLink.affiliate.service.PostbackService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;

@RestController
public class PostbackController {
    private final PostbackService service;

    public PostbackController(PostbackService service) {
        this.service = service;
    }

    @PostMapping("/api/v1/postbacks")
    public ResponseEntity<ConversionResponse> register(@Valid @RequestBody PostbackRequest request,
                                                       Principal principal) {
        PostbackService.Result result = service.register(Long.valueOf(principal.getName()), request);
        return ResponseEntity.status(result.created() ? HttpStatus.CREATED : HttpStatus.OK)
                .body(result.conversion());
    }
}
