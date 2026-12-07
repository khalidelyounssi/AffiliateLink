package com.affiliateLink.profile.dto;

import jakarta.validation.constraints.*;
import com.fasterxml.jackson.annotation.JsonProperty;

public record CreateAdvertiserRequest(
        @NotBlank(message = "L’email est obligatoire")
        @Email(message = "L’email est invalide")
        @Size(max = 254, message = "Maximum 254 caractères")
        String email,

        @NotBlank(message = "Le mot de passe est obligatoire")
        @Size(min = 12, max = 128, message = "Entre 12 et 128 caractères")
        @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
        String password,

        @NotBlank(message = "La raison sociale est obligatoire")
        @Size(max = 200, message = "Maximum 200 caractères")
        String companyName,

        @NotBlank(message = "Le secteur est obligatoire")
        @Size(max = 100, message = "Maximum 100 caractères")
        String sector,

        @NotBlank(message = "Le site web est obligatoire")
        @Size(max = 500, message = "Maximum 500 caractères")
        String website
) {
    @Override
    public String toString() {
        return getClass().getSimpleName();
    }
}