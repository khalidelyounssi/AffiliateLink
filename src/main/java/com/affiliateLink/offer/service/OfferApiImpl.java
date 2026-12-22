package com.affiliateLink.offer.service;

import com.affiliateLink.offer.*;
import com.affiliateLink.offer.mapper.CampaignMapper;
import com.affiliateLink.offer.repository.CampaignRepository;
import com.affiliateLink.offer.repository.OffreRepository;
import com.affiliateLink.common.exception.ResourceNotFoundException;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Service;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OfferApiImpl implements OfferApi {
    private final CampaignRepository repository;
    private final CampaignMapper mapper;
    private final OffreRepository offres;
    private final EntityManager entityManager;

    public OfferApiImpl(CampaignRepository repository, CampaignMapper mapper, OffreRepository offres, EntityManager entityManager) {
        this.repository = repository;
        this.mapper = mapper;
        this.offres = offres;
        this.entityManager = entityManager;
    }

    @Override
    @Transactional(readOnly = true)
    public CampaignSnapshot getCampaign(Long id) {
        return mapper.toSnapshot(
                repository
                        .findById(id)
                        .orElseThrow(() -> new ResourceNotFoundException("Campagne introuvable")));
    }

    @Override
    @Transactional(readOnly = true)
    public Page<CampaignSnapshot> listCampaignsByAdvertiser(Long advertiserId, Pageable pageable) {
        return repository.findByOffreAdvertiserIdOrderByIdAsc(advertiserId, pageable)
                .map(mapper::toSnapshot);
    }

    @Override
    @Transactional
    public CampaignSnapshot lockCampaign(Long campaignId) {
        Long offreId = repository.findOffreId(campaignId)
                .orElseThrow(() -> new ResourceNotFoundException("Campagne introuvable"));
        var offre = offres.findLockedById(offreId)
                .orElseThrow(() -> new ResourceNotFoundException("Offre introuvable"));
        var campaign = repository.findById(campaignId)
                .orElseThrow(() -> new ResourceNotFoundException("Campagne introuvable"));
        // A previous snapshot in the same transaction may be cached by JPA.
        entityManager.refresh(offre);
        entityManager.refresh(campaign);
        return mapper.toSnapshot(campaign);
    }
}
