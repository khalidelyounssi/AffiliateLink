package com.affiliateLink.profile.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;

@Entity
@Table(name = "profile_administrators")
public class Administrator extends Profile {
    protected Administrator() {
    }
}
