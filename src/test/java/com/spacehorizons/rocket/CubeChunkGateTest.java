package com.spacehorizons.rocket;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.spacehorizons.planet.Planets;
import com.spacehorizons.planet.geometry.Crossing;
import com.spacehorizons.planet.geometry.CubeGeometry;
import com.spacehorizons.planet.geometry.PlanetGeometries;
import com.spacehorizons.rocket.ChunkGate.Cell;
import com.spacehorizons.space.SolarSystem;
import com.spacehorizons.space.travel.TravelMath;

/** F3 do cubo-esfera: o corredor de chunks do foguete passa pela aresta (o foguete reaparece na face vizinha). */
class CubeChunkGateTest {
    private static final CubeGeometry CUBE = PlanetGeometries.cubeOf(Planets.CUBETEST);
    private static final double HALF = CUBE.faceSize() / 2.0;

    private static boolean has(List<Cell> cells, int chunkX, int chunkZ) {
        return cells.stream().anyMatch(c -> c.chunkX() == chunkX && c.chunkZ() == chunkZ);
    }

    @Test
    void corridorAcrossAnEdgeIncludesTheDestinationFace() {
        // 40 blocos da aresta 0/1, a 8 blocos por tick para o leste: em ~5 ticks o foguete reaparece na face 1
        double x = CUBE.centerX(0) + HALF - 40.0;
        double z = CUBE.centerZ(0) + 300.0;
        List<Cell> cells = ChunkGate.corridor(x, z, 8.0, 0.0, CUBE, 2.0, 40);
        Crossing c = CUBE.crossing(CUBE.centerX(0) + HALF + 40.0, z);
        int destX = (int) Math.floor(c.x()) >> 4;
        int destZ = (int) Math.floor(c.z()) >> 4;
        assertTrue(has(cells, destX, destZ), "o chunk do destino (" + destX + ", " + destZ + ") está no corredor");
        // o chunk em que o foguete está agora segura o passo
        assertTrue(cells.stream().anyMatch(cell -> cell.gating() && cell.chunkX() == (int) Math.floor(x) >> 4), "o chunk de agora segura o passo");
        // e o corredor cobre a zona fantasma, que tem chunks de verdade (a pegada do foguete a toca antes do salto)
        int ghostX = (int) Math.floor(CUBE.centerX(0) + HALF + 20.0) >> 4;
        assertTrue(has(cells, ghostX, (int) Math.floor(z) >> 4), "o chunk da zona fantasma também");
    }

    @Test
    void corridorInsideAFaceIsTheSameAsTheCylinderOne() {
        // longe de qualquer aresta o cubo pede os mesmos chunks do cilindro sem costura (circunferência 0)
        List<Cell> cube = ChunkGate.corridor(100.0, 200.0, 20.0, 5.0, CUBE, 2.0, 30);
        List<Cell> flat = ChunkGate.corridor(100.0, 200.0, 20.0, 5.0, 0.0, 2.0, 30);
        assertEquals(flat.size(), cube.size());
        for (Cell cell : flat) {
            assertTrue(has(cube, cell.chunkX(), cell.chunkZ()));
        }
    }

    @Test
    void normalizeXIsTheIdentityOnTheCubeAndKeepsTheCylinderWrap() {
        // cubo: o x de fromBodyFixed já é canônico, não há costura em X
        assertEquals(1_234.5, TravelMath.normalizeX(SolarSystem.CUBETEST, 1_234.5), 0.0);
        // cilindro: igual a antes
        double c = Planets.MOON.circumferenceBlocks();
        assertEquals(-c / 2.0 + 10.0, TravelMath.normalizeX(SolarSystem.MOON, c / 2.0 + 10.0), 1e-9);
        double[] out = new double[2];
        TravelMath.normalizePoint(SolarSystem.CUBETEST, CUBE.centerX(0) + HALF + 300.0, CUBE.centerZ(0), out);
        assertEquals(1, CUBE.faceOf(out[0], out[1]), "um ponto da zona fantasma volta como o da face vizinha");
    }
}
