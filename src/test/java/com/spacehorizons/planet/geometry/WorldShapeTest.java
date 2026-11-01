package com.spacehorizons.planet.geometry;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;

import org.junit.jupiter.api.Test;

import com.spacehorizons.SpaceHorizons;
import com.spacehorizons.planet.PlanetDefinition;
import com.spacehorizons.planet.Planets;
import com.spacehorizons.planet.terrain.ParametricTerrain;
import com.spacehorizons.story.StoryEntry.Site;
import com.spacehorizons.story.StorySites;

import net.minecraft.resources.Identifier;

/** F4 do cubo: a forma do mundo escolhe a geometria dos corpos reais; o cilindro (legado) continua o padrão. */
class WorldShapeTest {
    @Test
    void cylinderIsTheDefaultAndCubeTestBodiesAreAlwaysCubes() {
        assertEquals(WorldShape.CYLINDER, WorldShape.current());
        assertNull(PlanetGeometries.cubeOf(Planets.EARTH));
        assertNotNull(PlanetGeometries.cubeOf(Planets.CUBETEST));
        assertNotNull(PlanetGeometries.cubeOf(Planets.CUBETEST_EARTH, WorldShape.CYLINDER));
    }

    @Test
    void cubeShapeGivesEveryRealBodyAFaceOfAQuarterOfTheCircumference() {
        for (PlanetDefinition planet : Planets.ALL) {
            CubeGeometry cube = PlanetGeometries.cubeOf(planet, WorldShape.CUBE);
            assertNotNull(cube, planet.id().toString());
            assertEquals(planet.circumferenceBlocks() / 4, cube.faceSize());
            assertEquals(0, cube.faceSize() % 16);
            assertNull(PlanetGeometries.cubeOf(planet, WorldShape.CYLINDER));
        }
    }

    @Test
    void dimensionTypesOfTheCubePointToTheSamePlanet() {
        Identifier earthCube = Identifier.fromNamespaceAndPath(SpaceHorizons.MODID, "earth_cube");
        assertEquals(Planets.EARTH, Planets.byDimensionType(earthCube).orElseThrow());
        assertEquals(Planets.MARS, Planets.byDimensionType(Identifier.fromNamespaceAndPath(SpaceHorizons.MODID, "mars_cube")).orElseThrow());
        assertEquals(WorldShape.CUBE, WorldShape.ofDimensionType(earthCube));
        assertEquals(WorldShape.CYLINDER, WorldShape.ofDimensionType(Identifier.fromNamespaceAndPath(SpaceHorizons.MODID, "earth")));
        assertTrue(Planets.byDimensionType(Identifier.fromNamespaceAndPath(SpaceHorizons.MODID, "space_cube")).isEmpty());
    }

    @Test
    void cubeTerrainIsTheAnalyticFunctionOfTheDirection() {
        PlanetDefinition moon = Planets.MOON;
        CubeGeometry cube = PlanetGeometries.cubeOf(moon, WorldShape.CUBE);
        ParametricTerrain terrain = new ParametricTerrain(moon, WorldShape.CUBE);
        Random random = new Random(7);
        double[] dir = new double[3];
        for (int i = 0; i < 300; i++) {
            int x = (int) cube.centerX(i % 6) + random.nextInt(40_000) - 20_000;
            int z = (int) cube.centerZ(i % 6) + random.nextInt(40_000) - 20_000;
            cube.toDirection(x, z, dir);
            assertEquals((int) Math.round(terrain.heightAtDirection(dir[0], dir[1], dir[2])), terrain.surfaceHeight(x, z));
        }
    }

    @Test
    void cubeTerrainHasNoPolarWallAndTheCapIsTheRealLatitude() {
        CubeGeometry cube = PlanetGeometries.cubeOf(Planets.MARS, WorldShape.CUBE);
        ParametricTerrain terrain = new ParametricTerrain(Planets.MARS, WorldShape.CUBE);
        // o polo norte (centro da face 4) é calota e alcançável: sem a parede do cilindro, a altura fica no relevo normal
        int x = (int) cube.centerX(4);
        int z = (int) cube.centerZ(4);
        assertEquals(com.spacehorizons.planet.SurfaceType.POLAR_ICE, terrain.surfaceType(x, z));
        assertTrue(terrain.surfaceHeight(x, z) < Planets.MARS.seaLevel() + 400);
    }

    @Test
    void moonStorySitesStayNearTheEarthFacingCenterOfFaceTwo() {
        CubeGeometry cube = PlanetGeometries.cubeOf(Planets.MOON, WorldShape.CUBE);
        int[] base = StorySites.moonNominal(Site.MOON_BASE, WorldShape.CUBE);
        assertEquals((int) cube.centerX(2) + 449, base[0]);
        assertEquals((int) cube.centerZ(2) + 320, base[1]);
        assertEquals(2, cube.faceOf(base[0], base[1]));
        int[] legacy = StorySites.moonNominal(Site.MOON_BASE, WorldShape.CYLINDER);
        assertEquals(StorySites.MOON_BASE_NOMINAL_X, legacy[0]);
    }
}
