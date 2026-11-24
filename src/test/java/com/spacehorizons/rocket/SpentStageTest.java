package com.spacehorizons.rocket;

import org.joml.Quaternionf;
import org.junit.jupiter.api.Test;

import com.spacehorizons.rocket.stage.StageSeparation;

import net.minecraft.world.phys.Vec3;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SpentStageTest {
    @Test
    void separationImpulsePointsBackwardAlongRocketAxis() {
        Quaternionf identity = new Quaternionf();
        Vec3 impulse = StageSeparation.separationImpulse(identity, 0.25);
        assertEquals(0.0, impulse.x, 1e-6);
        assertEquals(-0.25, impulse.y, 1e-6);
        assertEquals(0.0, impulse.z, 1e-6);

        Quaternionf pitched90 = new Quaternionf().rotateX((float) (Math.PI / 2.0));
        Vec3 rotated = StageSeparation.separationImpulse(pitched90, 0.25);
        assertEquals(0.0, rotated.x, 1e-5);
        assertEquals(0.0, rotated.y, 1e-5);
        assertEquals(-0.25, rotated.z, 1e-5);
    }

    @Test
    void spaceCleanupDiscardsByDistanceOrTtl() {
        assertFalse(StageSeparation.shouldDiscardInSpace(100.0, 100L));
        assertFalse(StageSeparation.shouldDiscardInSpace(-1.0, 100L));
        assertTrue(StageSeparation.shouldDiscardInSpace(StageSeparation.MAX_SPACE_DISTANCE + 1.0, 100L));
        assertTrue(StageSeparation.shouldDiscardInSpace(10.0, StageSeparation.MAX_SPACE_AGE_TICKS));
    }

    @Test
    void atmosphereCleanupDiscardsWhenUnloadedOrExpired() {
        assertFalse(StageSeparation.shouldDiscardInAtmosphere(true, 100L));
        assertTrue(StageSeparation.shouldDiscardInAtmosphere(false, 100L));
        assertTrue(StageSeparation.shouldDiscardInAtmosphere(true, StageSeparation.MAX_ATMOSPHERE_AGE_TICKS));
    }
}
