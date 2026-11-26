package com.spacehorizons.space;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class SpaceLimitsTest {
    private static final double LIMIT = 29_999_000.0;

    @Test
    void dentroDoLimite() {
        assertTrue(SpaceDimension.insideWorldLimit(0.0, 0.0));
        assertTrue(SpaceDimension.insideWorldLimit(-1_000_000.0, 2_000_000.0));
    }

    @Test
    void naBorda() {
        assertTrue(SpaceDimension.insideWorldLimit(LIMIT, LIMIT));
        assertTrue(SpaceDimension.insideWorldLimit(-LIMIT, -LIMIT));
    }

    @Test
    void foraDoLimite() {
        assertFalse(SpaceDimension.insideWorldLimit(LIMIT + 1.0, 0.0));
        assertFalse(SpaceDimension.insideWorldLimit(-LIMIT - 1.0, 0.0));
        assertFalse(SpaceDimension.insideWorldLimit(0.0, LIMIT + 1.0));
        assertFalse(SpaceDimension.insideWorldLimit(0.0, -LIMIT - 1.0));
    }

    @Test
    void saturnoForaJupiterDentro() {
        assertFalse(SpaceDimension.insideWorldLimit(Heliocentric.SATURN_ORBIT.radius(), 0.0));
        assertTrue(SpaceDimension.insideWorldLimit(Heliocentric.JUPITER_ORBIT.radius(), 0.0));
    }
}
