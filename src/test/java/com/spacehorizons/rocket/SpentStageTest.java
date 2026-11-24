package com.spacehorizons.rocket;

import org.joml.Quaternionf;
import org.junit.jupiter.api.Test;

import com.spacehorizons.rocket.stage.StageSeparation;
import com.spacehorizons.space.SolarSystem;
import com.spacehorizons.space.flight.FlightState;
import com.spacehorizons.space.flight.V3;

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

    @Test
    void separationSpawnPositionOffsetsAlongAttitude() {
        Vec3 rocketPos = new Vec3(10.0, 20.0, 30.0);
        Quaternionf pitched90 = new Quaternionf().rotateX((float) (Math.PI / 2.0));
        Vec3 spawn = StageSeparation.separationSpawnPosition(rocketPos, pitched90, 0.5);
        assertEquals(10.0, spawn.x, 1e-5);
        assertEquals(20.0, spawn.y, 1e-5);
        assertEquals(29.5, spawn.z, 1e-5);
    }

    @Test
    void worldVelocityFromStateUsesInertialInSpaceAndDimensionOnBody() {
        FlightState state = new FlightState(SolarSystem.EARTH, new V3(1000.0, 2000.0, 3000.0), new V3(1.5, -2.5, 3.5), 0.0, 0.0);
        Vec3 spaceVel = StageSeparation.worldVelocityFromState(state, null, 0.0, 1.0);
        assertEquals(1.5, spaceVel.x, 1e-6);
        assertEquals(-2.5, spaceVel.y, 1e-6);
        assertEquals(3.5, spaceVel.z, 1e-6);

        Vec3 earthVel = StageSeparation.worldVelocityFromState(state, SolarSystem.EARTH, 0.0, 1.0);
        assertTrue(Double.isFinite(earthVel.x) && Double.isFinite(earthVel.y) && Double.isFinite(earthVel.z));
    }
}
