package com.spacehorizons.dh;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class DhLodPolicyTest {
    @Test
    void spaceAndShipyardHaveNoLod() {
        assertTrue(DhLodPolicy.noLod("spacehorizons", "space"));
        assertTrue(DhLodPolicy.noLod("spacehorizons", "shipyard"));
    }

    @Test
    void planetsKeepLod() {
        for (String planet : new String[] {"earth", "moon", "mars", "venus", "mercury"}) {
            assertFalse(DhLodPolicy.noLod("spacehorizons", planet), planet);
        }
    }

    @Test
    void otherNamespacesAreUntouched() {
        assertFalse(DhLodPolicy.noLod("minecraft", "overworld"));
        assertFalse(DhLodPolicy.noLod("minecraft", "space"));
    }
}
