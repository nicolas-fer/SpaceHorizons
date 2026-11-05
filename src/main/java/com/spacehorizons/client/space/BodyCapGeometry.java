package com.spacehorizons.client.space;

import java.util.concurrent.ExecutionException;
import java.util.concurrent.ForkJoinPool;
import java.util.stream.IntStream;

import com.spacehorizons.client.planetmesh.PlanetMeshGeometry;
import com.spacehorizons.planet.PlanetDefinition;
import com.spacehorizons.planet.PlanetTerrain;
import com.spacehorizons.planet.geometry.CubeGeometry;
import com.spacehorizons.planet.geometry.PlanetGeometries;

/**
 * A calota da esfera de um corpo (Java puro, sem Minecraft): a mesma grade adaptativa da malha orbital ({@link PlanetMeshGeometry.Layout}), centrada no ponto da superfície embaixo da câmera, com os vértices
 * nos eixos fixos no corpo, como os de {@link BodyMeshGeometry}. Altura e cor vêm de {@link PlanetMeshGeometry#shadeVertex}, a mesma fonte da malha e da esfera, e o shader é o da esfera. Por isso, desenhada sobre a
 * esfera, ela só acrescenta resolução: perto da câmera, onde os {@link BodyMeshGeometry#fill 2.048 segmentos} viram facetas e não enxergam a pirâmide de dados do terreno.
 */
public final class BodyCapGeometry {
    private static final double SUPERSAMPLE_RADIUS = 0.35;
    private static final double[] SUPERSAMPLE_COS = {Math.cos(Math.PI / 2), Math.cos(Math.PI * 7 / 6), Math.cos(Math.PI * 11 / 6)};
    private static final double[] SUPERSAMPLE_SIN = {Math.sin(Math.PI / 2), Math.sin(Math.PI * 7 / 6), Math.sin(Math.PI * 11 / 6)};

    private BodyCapGeometry() {
    }

    /** Dois eixos tangentes ortonormais ao nadir unitário: {@code e1} em out[0..2] e {@code e2} em out[3..5]. */
    static void tangents(double[] nadir, double[] out) {
        // o eixo do mundo menos alinhado com o nadir: nunca degenera
        double ax = Math.abs(nadir[0]) < 0.6 ? 1.0 : 0.0;
        double ay = ax == 0.0 ? 1.0 : 0.0;
        double e1x = ay * nadir[2];
        double e1y = -ax * nadir[2];
        double e1z = ax * nadir[1] - ay * nadir[0];
        double n = Math.sqrt(e1x * e1x + e1y * e1y + e1z * e1z);
        e1x /= n;
        e1y /= n;
        e1z /= n;
        out[0] = e1x;
        out[1] = e1y;
        out[2] = e1z;
        out[3] = nadir[1] * e1z - nadir[2] * e1y;
        out[4] = nadir[2] * e1x - nadir[0] * e1z;
        out[5] = nadir[0] * e1y - nadir[1] * e1x;
    }

    /**
     * O ponto (x, z) do mundo do planeta na direção unitária fixa no corpo: o inverso do que {@link BodyMeshGeometry} faz, no cubo pela face da direção e no cilindro por longitude e latitude. Devolve em
     * {@code out[0]} e {@code out[1]}.
     */
    public static void terrainPoint(PlanetDefinition planet, double dx, double dy, double dz, double[] out) {
        CubeGeometry cube = PlanetGeometries.cubeOf(planet);
        if (cube != null) {
            double[] point = new double[3];
            cube.fromDirection(dx, dy, dz, point);
            out[0] = point[1];
            out[1] = point[2];
            return;
        }
        double radius = planet.radius();
        out[0] = Math.atan2(dz, dx) * radius;
        out[1] = Math.asin(Math.max(-1.0, Math.min(1.0, dy))) * radius;
    }

    /**
     * Preenche posições (3 floats por vértice, relativas ao centro do corpo, eixos fixos no corpo) e cores (0xAARRGGBB, alfa = máscara de água) da calota em volta do {@code nadir} unitário. Se pool não for
     * nulo os anéis são calculados em paralelo nele; o terreno é thread-safe.
     */
    public static void fill(PlanetTerrain terrain, PlanetMeshGeometry.Palette palette, PlanetMeshGeometry.Layout layout, double[] nadir, float[] outPos, int[] outColor, ForkJoinPool pool) {
        if (outPos.length < layout.vertexCount() * 3 || outColor.length < layout.vertexCount()) {
            throw new IllegalArgumentException("buffers pequenos para " + layout.vertexCount() + " vértices");
        }
        double[] frame = new double[6];
        tangents(nadir, frame);
        if (pool == null) {
            for (int i = 0; i < layout.rings(); i++) {
                fillRing(terrain, palette, layout, nadir, frame, i, outPos, outColor);
            }
            return;
        }
        Runnable all = () -> IntStream.range(0, layout.rings()).parallel().forEach(i -> fillRing(terrain, palette, layout, nadir, frame, i, outPos, outColor));
        try {
            pool.submit(all).get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("calota do corpo interrompida", e);
        } catch (ExecutionException e) {
            throw new IllegalStateException("falha ao gerar a calota do corpo", e.getCause());
        }
    }

    private static void fillRing(PlanetTerrain terrain, PlanetMeshGeometry.Palette palette, PlanetMeshGeometry.Layout layout, double[] nadir, double[] frame, int ring, float[] outPos, int[] outColor) {
        PlanetDefinition planet = terrain.planet();
        double radius = planet.radius();
        int sea = planet.seaLevel();
        double r = layout.ringRadius(ring);
        double theta = r / radius;
        double cosTheta = Math.cos(theta);
        double sinTheta = Math.sin(theta);
        int segments = layout.segments(ring);
        double cell = 2.0 * Math.PI * r / segments;
        boolean supersample = cell >= PlanetMeshGeometry.SUPERSAMPLE_MIN_CELL_BLOCKS;
        double[] xz = new double[2];
        double[] extra = new double[SUPERSAMPLE_COS.length * 2];
        double[] height = new double[1];
        for (int j = 0; j < segments; j++) {
            double phi = 2.0 * Math.PI * j / segments;
            double cosPhi = Math.cos(phi);
            double sinPhi = Math.sin(phi);
            // a direção do vértice e as duas tangentes dele (ao longo do raio do anel e ao longo do anel)
            double ox = cosPhi * frame[0] + sinPhi * frame[3];
            double oy = cosPhi * frame[1] + sinPhi * frame[4];
            double oz = cosPhi * frame[2] + sinPhi * frame[5];
            double dx = cosTheta * nadir[0] + sinTheta * ox;
            double dy = cosTheta * nadir[1] + sinTheta * oy;
            double dz = cosTheta * nadir[2] + sinTheta * oz;
            terrainPoint(planet, dx, dy, dz, xz);
            double x = xz[0];
            double z = xz[1];
            int extras = 0;
            if (supersample) {
                extras = SUPERSAMPLE_COS.length;
                double tx = -sinPhi * frame[0] + cosPhi * frame[3];
                double ty = -sinPhi * frame[1] + cosPhi * frame[4];
                double tz = -sinPhi * frame[2] + cosPhi * frame[5];
                double rx = -sinTheta * nadir[0] + cosTheta * ox;
                double ry = -sinTheta * nadir[1] + cosTheta * oy;
                double rz = -sinTheta * nadir[2] + cosTheta * oz;
                for (int s = 0; s < extras; s++) {
                    double along = SUPERSAMPLE_RADIUS * cell * SUPERSAMPLE_COS[s] / radius;
                    double across = SUPERSAMPLE_RADIUS * cell * SUPERSAMPLE_SIN[s] / radius;
                    double px = dx + along * rx + across * tx;
                    double py = dy + along * ry + across * ty;
                    double pz = dz + along * rz + across * tz;
                    double n = Math.sqrt(px * px + py * py + pz * pz);
                    terrainPoint(planet, px / n, py / n, pz / n, xz);
                    extra[s * 2] = xz[0];
                    extra[s * 2 + 1] = xz[1];
                }
            }
            int argb = PlanetMeshGeometry.shadeVertex(terrain, palette, x, z, extra, extras, height);
            double shell = radius + (height[0] - PlanetMeshGeometry.SINK - sea);
            int v = layout.vertexOffset(ring) + j;
            outPos[v * 3] = (float) (shell * dx);
            outPos[v * 3 + 1] = (float) (shell * dy);
            outPos[v * 3 + 2] = (float) (shell * dz);
            outColor[v] = argb;
        }
    }
}
