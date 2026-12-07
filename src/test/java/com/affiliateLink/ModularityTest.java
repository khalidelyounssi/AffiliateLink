package com.affiliateLink;

import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;

class ModularityTest {
    @Test
    void moduleDependenciesRespectTheirBoundaries() {
        ApplicationModules.of(AffiliatelinkApplication.class).verify();
    }
}