package com.spacehorizons.planet.terrain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;

import org.junit.jupiter.api.Test;

import com.spacehorizons.planet.PlanetDefinition;
import com.spacehorizons.planet.PlanetTerrain;
import com.spacehorizons.planet.PlanetTerrains;
import com.spacehorizons.planet.Planets;
import com.spacehorizons.planet.geometry.CubeGeometry;
import com.spacehorizons.planet.geometry.PlanetGeometries;

/**
 * O terreno da dimensão de teste do cubo-esfera (spike F1): função do ponto da esfera, então o chão não pula na aresta nem
 * na zona fantasma, e não depende de nenhuma costura em X.
 */
class CubeTestTerrainTest {
    private static final PlanetDefinition PLANET = Planets.CUBETEST;
    private static final CubeGeometry CUBE = PlanetGeometries.cubeOf(PLANET);
    private static final PlanetTerrain TERRAIN = PlanetTerrains.analytic(PLANET);

    @Test
    void theTestPlanetIsACubeOfFourThousandBlocks() {
        assertNotNull(CUBE);
        assertEquals(4_096, CUBE.faceSize());
        assertEquals(1_024, CUBE.ghostHalf());
        assertEquals(16_384, PLANET.circumferenceBlocks());
        // os planetas de verdade seguem no cilindro
        assertTrue(!PlanetGeometries.isCube(Planets.EARTH));
        assertTrue(!PlanetGeometries.isCube(Planets.MOON));
        assertTrue(!PlanetGeometries.isCube(Planets.MARS));
    }

    @Test
    void groundDoesNotJumpAcrossAnyEdgeOrCorner() {
        Random random = new Random(42);
        double[] dir = new double[3];
        double[] plane = new double[2];
        int worst = 0;
        int checked = 0;
        for (int k = 0; k < 40_000; k++) {
            int face = random.nextInt(6);
            // um ponto da zona fantasma de `face` (além da aresta) e o mesmo ponto da esfera na face vizinha
            double extent = CUBE.faceSize() / 2.0 + CUBE.ghostHalf() * 0.9;
            double x = CUBE.centerX(face) + (random.nextDouble() * 2 - 1) * extent;
            double z = CUBE.centerZ(face) + (random.nextDouble() * 2 - 1) * extent;
            if (!CUBE.isGhost(x, z)) {
                continue;
            }
            CUBE.toDirection(x, z, dir);
            double[] real = new double[3];
            CUBE.fromDirection(dir[0], dir[1], dir[2], real);
            plane[0] = real[1];
            plane[1] = real[2];
            // a mesma coluna da esfera: a altura é a mesma (±1 do arredondamento de coordenadas inteiras)
            int bx = (int) Math.floor(x);
            int bz = (int) Math.floor(z);
            CUBE.toDirection(bx, bz, dir);
            CUBE.fromDirection(dir[0], dir[1], dir[2], real);
            int h1 = TERRAIN.surfaceHeight(bx, bz);
            int h2 = TERRAIN.surfaceHeight((int) Math.round(real[1]), (int) Math.round(real[2]));
            // a coluna inteira vizinha pode arredondar para o outro lado: compara com a altura da direção exata
            worst = Math.max(worst, Math.abs(h1 - h2));
            checked++;
        }
        assertTrue(checked > 10_000, "amostras: " + checked);
        // uma coluna de diferença no arredondamento da posição, nunca um degrau de terreno (a Lua tem até ~1 bloco por bloco nas bordas)
        assertTrue(worst <= 6, "maior diferença de altura entre a zona fantasma e a face real: " + worst);
    }

    @Test
    void sameSphereDirectionGivesTheSameHeightFromBothCartas() {
        // altura = função de direção: as duas cartas de um ponto da aresta dão a mesma coluna de terreno (pontos exatos, sem arredondar)
        double[] dir = new double[3];
        double[] a = new double[2];
        double[] b = new double[2];
        for (int t = -9; t <= 9; t++) {
            double ny = Math.tan(t / 10.0 * Math.PI / 4);
            double n = Math.sqrt(2 + ny * ny);
            dir[0] = 1 / n;
            dir[1] = ny / n;
            dir[2] = 1 / n;
            CUBE.projectOnFace(0, dir[0], dir[1], dir[2], a);
            CUBE.projectOnFace(1, dir[0], dir[1], dir[2], b);
            // 20 blocos além da aresta, em linha reta no plano da face 0, e o mesmo ponto da esfera na carta da face 1
            double x = a[0] + 20;
            double z = a[1];
            double[] there = new double[3];
            CUBE.toDirectionOnFace(0, x, z, there);
            double[] onB = new double[2];
            CUBE.projectOnFace(1, there[0], there[1], there[2], onB);
            int hGhost = TERRAIN.surfaceHeight((int) Math.round(x), (int) Math.round(z));
            int hReal = TERRAIN.surfaceHeight((int) Math.round(onB[0]), (int) Math.round(onB[1]));
            assertTrue(Math.abs(hGhost - hReal) <= 2, "t=" + t + ": " + hGhost + " contra " + hReal);
        }
    }

    @Test
    void polesAreNotAWallAndHaveTheIceCap() {
        // o polo norte (centro da face 4) é jogável: sem parede, e a calota (tipo highland do JSON) aparece perto dele
        int h = TERRAIN.surfaceHeight((int) CUBE.centerX(4), (int) CUBE.centerZ(4));
        assertTrue(h < PLANET.seaLevel() + 150, "sem parede no polo: " + h);
        assertEquals(com.spacehorizons.planet.SurfaceType.HIGHLAND, TERRAIN.surfaceType((int) CUBE.centerX(4), (int) CUBE.centerZ(4)));
        assertEquals(com.spacehorizons.planet.SurfaceType.HIGHLAND, TERRAIN.surfaceType((int) CUBE.centerX(5), (int) CUBE.centerZ(5)));
    }
}
