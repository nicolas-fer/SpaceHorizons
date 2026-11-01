package com.spacehorizons.worldgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

import com.spacehorizons.planet.Planets;
import com.spacehorizons.planet.geometry.CubeGeometry;
import com.spacehorizons.planet.geometry.PlanetGeometries;

/** Pontos do plano dos comandos goto: face/u/v e lat/lon (no cilindro, o padrão dos testes, só lat/lon vale). */
class GotoPointsTest {
    @Test
    void facePointsExistOnlyOnTheCube() {
        assertNull(PlanetCommands.facePoint(Planets.EARTH, 4, 0, 0));
        CubeGeometry cube = PlanetGeometries.cubeOf(Planets.CUBETEST);
        double[] p = PlanetCommands.facePoint(Planets.CUBETEST, 4, 10, -20);
        assertEquals(cube.centerX(4) + 10, p[0]);
        assertEquals(cube.centerZ(4) - 20, p[1]);
    }

    @Test
    void latLonOfThePolesAndTheEquatorLandOnTheRightFaces() {
        CubeGeometry cube = PlanetGeometries.cubeOf(Planets.CUBETEST);
        double[] north = PlanetCommands.latLonPoint(Planets.CUBETEST, 90, 0);
        assertEquals(4, cube.faceOf(north[0], north[1]));
        assertEquals(cube.centerX(4), north[0], 1e-6);
        double[] south = PlanetCommands.latLonPoint(Planets.CUBETEST, -90, 0);
        assertEquals(5, cube.faceOf(south[0], south[1]));
        assertEquals(1, cube.faceOf(PlanetCommands.latLonPoint(Planets.CUBETEST, 0, 90)[0], 0));
        double[] p = PlanetCommands.latLonPoint(Planets.CUBETEST, 0, 0);
        assertEquals(0, p[0], 1e-6);
        assertEquals(0, p[1], 1e-6);
    }
}
