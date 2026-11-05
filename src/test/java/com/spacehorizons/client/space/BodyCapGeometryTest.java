package com.spacehorizons.client.space;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.spacehorizons.client.planetmesh.PlanetMeshGeometry;
import com.spacehorizons.planet.PlanetDefinition;
import com.spacehorizons.planet.PlanetTerrain;
import com.spacehorizons.planet.Planets;
import com.spacehorizons.planet.SurfaceType;

import org.junit.jupiter.api.Test;

/** A calota da esfera: fica em volta do nadir, na mesma casca da esfera, e no terreno certo. Sem GPU. */
class BodyCapGeometryTest {
    private static PlanetMeshGeometry.Palette palette() {
        int[] land = new int[SurfaceType.values().length];
        for (int i = 0; i < land.length; i++) {
            land[i] = 0x808080;
        }
        return new PlanetMeshGeometry.Palette(land, 0x3F76E4, 0x1A3A8C);
    }

    /** Terreno em que a altura diz a longitude, para conferir que cada vértice lê o ponto embaixo dele. */
    private static PlanetTerrain byLongitude(PlanetDefinition planet) {
        return new PlanetTerrain() {
            @Override
            public PlanetDefinition planet() {
                return planet;
            }

            @Override
            public int surfaceHeight(int blockX, int blockZ) {
                return planet.seaLevel() + (int) Math.round(10.0 * blockX / planet.radius());
            }

            @Override
            public SurfaceType surfaceType(int blockX, int blockZ) {
                return SurfaceType.REGOLITH;
            }
        };
    }

    private static double[] normalized(double x, double y, double z) {
        double n = Math.sqrt(x * x + y * y + z * z);
        return new double[] {x / n, y / n, z / n};
    }

    private static PlanetMeshGeometry.Layout layout(PlanetDefinition planet, double altitude) {
        return PlanetMeshGeometry.Layout.adaptive(planet.radius(), altitude, BodyCap.INNER_RADIUS, PlanetMeshGeometry.outerRadius(planet, altitude), PlanetMeshGeometry.Layout.DEFAULT_PIXEL_ANGLE, 8_000);
    }

    @Test
    void theTangentsAreOrthonormalForAnyNadir() {
        for (double[] nadir : new double[][] {{1, 0, 0}, {0, 1, 0}, {0, 0, -1}, normalized(1, 1, 1), normalized(-0.2, 0.9, 0.3)}) {
            double[] f = new double[6];
            BodyCapGeometry.tangents(nadir, f);
            assertEquals(1.0, f[0] * f[0] + f[1] * f[1] + f[2] * f[2], 1e-12);
            assertEquals(1.0, f[3] * f[3] + f[4] * f[4] + f[5] * f[5], 1e-12);
            assertEquals(0.0, f[0] * f[3] + f[1] * f[4] + f[2] * f[5], 1e-12);
            assertEquals(0.0, f[0] * nadir[0] + f[1] * nadir[1] + f[2] * nadir[2], 1e-12);
            assertEquals(0.0, f[3] * nadir[0] + f[4] * nadir[1] + f[5] * nadir[2], 1e-12);
        }
    }

    @Test
    void theFirstRingSurroundsTheNadirAndTheLastReachesTheOuterRadius() {
        PlanetDefinition planet = Planets.MOON;
        double altitude = 800.0;
        PlanetMeshGeometry.Layout layout = layout(planet, altitude);
        float[] pos = new float[layout.vertexCount() * 3];
        int[] colors = new int[layout.vertexCount()];
        double[] nadir = normalized(0.3, 0.8, -0.5);
        BodyCapGeometry.fill(byLongitude(planet), palette(), layout, nadir, pos, colors, null);
        double radius = planet.radius();
        for (int ring : new int[] {0, layout.rings() - 1}) {
            int v = layout.vertexOffset(ring);
            double n = Math.sqrt((double) pos[v * 3] * pos[v * 3] + (double) pos[v * 3 + 1] * pos[v * 3 + 1] + (double) pos[v * 3 + 2] * pos[v * 3 + 2]);
            double cos = (pos[v * 3] * nadir[0] + pos[v * 3 + 1] * nadir[1] + pos[v * 3 + 2] * nadir[2]) / n;
            assertEquals(layout.ringRadius(ring), Math.acos(Math.min(1.0, cos)) * radius, 2.0, "anel " + ring);
        }
    }

    @Test
    void theVerticesLieOnTheSameShellAsTheSphereAtThatPoint() {
        PlanetDefinition planet = Planets.MOON;
        PlanetTerrain terrain = byLongitude(planet);
        PlanetMeshGeometry.Layout layout = layout(planet, 800.0);
        float[] pos = new float[layout.vertexCount() * 3];
        int[] colors = new int[layout.vertexCount()];
        BodyCapGeometry.fill(terrain, palette(), layout, normalized(1, 0.2, 0.1), pos, colors, null);
        double[] xz = new double[2];
        int[] extra = {0};
        for (int v = 0; v < layout.vertexCount(); v += 97) {
            double x = pos[v * 3];
            double y = pos[v * 3 + 1];
            double z = pos[v * 3 + 2];
            double n = Math.sqrt(x * x + y * y + z * z);
            BodyCapGeometry.terrainPoint(planet, x / n, y / n, z / n, xz);
            double expected = planet.radius() + (terrain.surfaceHeight((int) Math.round(xz[0]), (int) Math.round(xz[1])) - PlanetMeshGeometry.SINK - planet.seaLevel());
            assertEquals(expected, n, 1.5, "vértice " + v);
            extra[0]++;
        }
        assertTrue(extra[0] > 10);
    }

    @Test
    void theColorsComeFromTheSameFunctionAsTheSphere() {
        PlanetDefinition planet = Planets.MOON;
        PlanetTerrain terrain = byLongitude(planet);
        PlanetMeshGeometry.Layout layout = layout(planet, 800.0);
        float[] pos = new float[layout.vertexCount() * 3];
        int[] colors = new int[layout.vertexCount()];
        BodyCapGeometry.fill(terrain, palette(), layout, normalized(0, 1, 0.4), pos, colors, null);
        for (int color : colors) {
            assertEquals(0x808080, color & 0xFFFFFF);
            assertEquals(0, color >>> 24, "sem água");
        }
    }

    @Test
    void theCapStopsWhereTheSphereIsFineEnough() {
        double pixel = PlanetMeshGeometry.Layout.DEFAULT_PIXEL_ANGLE;
        double earth = BodyCap.maxAltitude(Planets.EARTH, pixel);
        // a nave de teste fica em órbita a 30.000 de altitude: ali a esfera da Terra ainda tem facetas de vários pixels
        assertTrue(earth > 30_000.0, "alcance " + earth);
        assertTrue(earth < 200_000.0, "alcance " + earth);
        assertTrue(BodyCap.maxAltitude(Planets.MOON, pixel) < earth);
    }
}
