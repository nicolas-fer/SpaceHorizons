package com.spacehorizons.planet.terrain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.Set;

import com.spacehorizons.planet.PlanetDefinition;
import com.spacehorizons.planet.TerrainStyle;

import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

/** O mapa de cor de um corpo sem chão e o terreno de Júpiter que o usa. */
class SurfaceColorMapTest {
    /** Quatro quadrantes: noroeste 1, nordeste 2, sudoeste 3, sudeste 4. */
    private static final SurfaceColorMap QUADRANTS = new SurfaceColorMap(2, 2, new int[] {1, 2, 3, 4});

    private static PlanetDefinition giant(String path) {
        return new PlanetDefinition(Identifier.fromNamespaceAndPath("spacehorizons", path), 0L, 3 * 655_360, 63, 89.5, 0, TerrainStyle.PARAMETRIC, 1.0);
    }

    @Test
    void theTopRowIsTheNorthAndTheFirstColumnIsTheWest() {
        assertEquals(1, QUADRANTS.colorAt(-1.0, 1.0));
        assertEquals(2, QUADRANTS.colorAt(1.0, 1.0));
        assertEquals(3, QUADRANTS.colorAt(-1.0, -1.0));
        assertEquals(4, QUADRANTS.colorAt(1.0, -1.0));
    }

    @Test
    void theLongitudeWrapsAroundAndThePolesStayInTheMap() {
        assertEquals(QUADRANTS.colorAt(1.0, 1.0), QUADRANTS.colorAt(1.0 + 2.0 * Math.PI, 1.0));
        assertEquals(QUADRANTS.colorAt(-1.0, 1.0), QUADRANTS.colorAt(-1.0 - 4.0 * Math.PI, 1.0));
        assertEquals(1, QUADRANTS.colorAt(-1.0, Math.PI / 2));
        assertEquals(3, QUADRANTS.colorAt(-1.0, -Math.PI / 2));
        assertEquals(3, QUADRANTS.colorAt(-1.0, -2.0));
    }

    @Test
    void aMissingImageIsNull() {
        assertNull(SurfaceColorMap.load("assets/spacehorizons/textures/planet/nao_existe.png"));
    }

    @Test
    void theJupiterMapIsTwoByOneAndHasSeveralColors() {
        SurfaceColorMap map = SurfaceColorMap.load("assets/spacehorizons/textures/planet/jupiter.png");
        assertNotNull(map);
        assertEquals(2 * map.height(), map.width());
        Set<Integer> colors = new HashSet<>();
        for (int i = 0; i < map.height(); i++) {
            colors.add(map.colorAt(0.0, Math.PI * (0.5 - (i + 0.5) / map.height())));
        }
        assertTrue(colors.size() >= 5, "faixas ao longo de um meridiano: " + colors.size() + " cores");
    }

    @Test
    void theTerrainPaintsFromTheMapAndStaysAtSeaLevel() {
        PlanetDefinition planet = giant("jupiter");
        GiantTerrain terrain = new GiantTerrain(planet, QUADRANTS);
        assertTrue(terrain.hasSurfaceColors());
        int quarter = (int) Math.round(planet.radius());
        assertEquals(2, terrain.surfaceColor(quarter, quarter));
        assertEquals(3, terrain.surfaceColor(-quarter, -quarter));
        assertEquals(planet.seaLevel(), terrain.surfaceHeight(quarter, quarter));
        assertFalse(terrain.isWater(quarter, quarter));
    }

    @Test
    void withoutAMapTheTerrainFallsBackToThePalette() {
        GiantTerrain terrain = new GiantTerrain(giant("sem_mapa"), null);
        assertFalse(terrain.hasSurfaceColors());
    }
}
