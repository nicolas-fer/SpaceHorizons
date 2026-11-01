package com.spacehorizons.worldgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.spacehorizons.planet.Planets;

/** O teto do salto (D14 dos planetas distantes): Ceres, com a gravidade real, tem o salto limitado a 7 blocos; a Lua e a Terra não mudam. */
class PlanetGravityJumpTest {
    private static double height(double gravityFactor) {
        double v = 0.42 * PlanetGravity.jumpFactor(gravityFactor);
        return v * v / (2.0 * 0.08 * gravityFactor);
    }

    @Test
    void earthAndMoonKeepTheirJump() {
        assertEquals(1.0, PlanetGravity.jumpFactor(1.0));
        assertEquals(1.0, PlanetGravity.jumpFactor(Planets.MOON.surfaceGravity()));
    }

    @Test
    void ceresJumpIsCappedAtSevenBlocks() {
        double factor = PlanetGravity.jumpFactor(PlanetGravity.walkingGravity(Planets.CERES.surfaceGravity()));
        assertTrue(factor < 0.7, "força de salto " + factor);
        assertEquals(PlanetGravity.JUMP_CAP_BLOCKS, height(PlanetGravity.walkingGravity(Planets.CERES.surfaceGravity())), 1.0e-9);
    }

    @Test
    void ceresWalkingGravityHasAFloorSoThePlayerFalls() {
        assertEquals(PlanetGravity.MIN_WALK_GRAVITY, PlanetGravity.walkingGravity(Planets.CERES.surfaceGravity()));
        // abaixo de 0,003 b/t por tick o vanilla zera a velocidade: (g * 0,08) * 0,98 tem de passar disso
        assertTrue(0.08 * PlanetGravity.MIN_WALK_GRAVITY * 0.98 > 0.003);
        assertEquals(Planets.MOON.surfaceGravity(), PlanetGravity.walkingGravity(Planets.MOON.surfaceGravity()));
        assertEquals(0.0, PlanetGravity.walkingGravity(0.0));
    }

    @Test
    void zeroGravityLeavesTheJumpAlone() {
        assertEquals(1.0, PlanetGravity.jumpFactor(0.0));
    }
}
