package com.spacehorizons.worldgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;

import org.junit.jupiter.api.Test;

import com.spacehorizons.planet.geometry.CubeGeometry;
import com.spacehorizons.planet.geometry.Crossing;
import com.spacehorizons.planet.geometry.PlanetGeometry;
import com.spacehorizons.worldgen.density.FaceBlendMath;
import com.spacehorizons.worldgen.density.FaceBlendSampler;

import net.minecraft.world.level.levelgen.densityfunction.DensityBuffer;
import net.minecraft.world.level.levelgen.densityfunction.DensitySampler;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;

/** Mistura de faces do cubo-esfera (F2 do plano do cubo): matemática pura e sampler com entrada sintética. */
class FaceBlendTest {
    private static final CubeGeometry CUBE = new CubeGeometry(8_192, 1_024);
    private static final int W = 512;

    /** Ruído sintético suave (gradiente máximo ~0,01 por bloco), diferente em cada ponto do plano. */
    private static double f(double x, double z) {
        return Math.sin(x * 0.0031) * Math.cos(z * 0.0023) + 0.5 * Math.sin((x + 2.0 * z) * 0.0017);
    }

    private static double blended(double x, double z, FaceBlendMath.Terms terms) {
        FaceBlendMath.terms(CUBE, x, z, W, terms);
        double sum = 0.0;
        for (int i = 0; i < terms.count; i++) {
            sum += terms.weight[i] * f(terms.x[i], terms.z[i]);
        }
        return sum;
    }

    @Test
    void pesosNormalizadosEIdentidadeForaDaFaixa() {
        FaceBlendMath.Terms t = new FaceBlendMath.Terms();
        Random random = new Random(7);
        for (int i = 0; i < 20_000; i++) {
            int face = random.nextInt(6);
            double x = CUBE.centerX(face) + (random.nextDouble() * 2.0 - 1.0) * (4_096 + 1_024);
            double z = CUBE.centerZ(face) + (random.nextDouble() * 2.0 - 1.0) * (4_096 + 1_024);
            FaceBlendMath.terms(CUBE, x, z, W, t);
            double sumSquares = 0.0;
            for (int k = 0; k < t.count; k++) {
                sumSquares += t.weight[k] * t.weight[k];
                assertTrue(t.weight[k] > 0.0);
            }
            assertEquals(1.0, sumSquares, 1e-12);
            assertTrue(t.count >= 1 && t.count <= 3, "termos=" + t.count);
            if (CUBE.edgeDistance(x, z) >= W) {
                assertFalse(t.blended);
                assertEquals(1, t.count);
                assertEquals(x, t.x[0]);
                assertEquals(z, t.z[0]);
            }
        }
    }

    @Test
    void doisTermosNaAresta_tresNoCanto() {
        FaceBlendMath.Terms t = new FaceBlendMath.Terms();
        // meio da aresta entre as faces 0 e 1: u = metade da face
        FaceBlendMath.terms(CUBE, CUBE.centerX(0) + 4_096.0 - 0.01, 0.0, W, t);
        assertEquals(2, t.count);
        assertEquals(t.weight[0], t.weight[1], 1e-3);
        // a 100 blocos de um canto, na diagonal: as três faces entram
        FaceBlendMath.terms(CUBE, CUBE.centerX(0) + 4_096.0 - 100.0, CUBE.centerZ(0) + 4_096.0 - 100.0, W, t);
        assertEquals(3, t.count);
        // exatamente no canto os três pesos são iguais
        FaceBlendMath.terms(CUBE, CUBE.centerX(0) + 4_096.0, CUBE.centerZ(0) + 4_096.0, W, t);
        assertEquals(3, t.count);
        assertEquals(1.0 / Math.sqrt(3.0), t.weight[0], 1e-6);
        assertEquals(t.weight[0], t.weight[1], 1e-6);
        assertEquals(t.weight[0], t.weight[2], 1e-6);
    }

    /** O valor é função da direção: o ponto da zona fantasma e o mesmo ponto da esfera na face vizinha dão o mesmo valor. */
    @Test
    void valorIgualDosDoisLadosDaAresta() {
        FaceBlendMath.Terms t = new FaceBlendMath.Terms();
        Random random = new Random(11);
        int checked = 0;
        for (int i = 0; i < 30_000; i++) {
            int face = random.nextInt(6);
            double u = (random.nextDouble() * 2.0 - 1.0) * (4_096 + 900);
            double v = (random.nextDouble() * 2.0 - 1.0) * (4_096 + 900);
            double x = CUBE.centerX(face) + u;
            double z = CUBE.centerZ(face) + v;
            if (CUBE.edgeDistance(x, z) >= W || CUBE.edgeDistance(x, z) < -900) {
                continue;
            }
            // o mesmo ponto da esfera na carta de cada uma das outras faces que o veem
            double[] dir = new double[3];
            CUBE.toDirection(x, z, dir);
            double expected = blended(x, z, t);
            for (int other = 0; other < 6; other++) {
                if (other == CUBE.faceOf(x, z)) {
                    continue;
                }
                double[] plane = new double[2];
                CUBE.projectOnFace(other, dir[0], dir[1], dir[2], plane);
                double margin = 4_096 - Math.max(Math.abs(plane[0] - CUBE.centerX(other)), Math.abs(plane[1] - CUBE.centerZ(other)));
                if (margin <= -900 || CUBE.faceOf(plane[0], plane[1]) != other) {
                    continue; // fora da área da carta daquela face
                }
                assertEquals(expected, blended(plane[0], plane[1], t), 1e-8,
                        "face " + CUBE.faceOf(x, z) + " (" + x + ", " + z + ") contra a face " + other);
                checked++;
            }
        }
        assertTrue(checked > 1_000, "pares conferidos: " + checked);
    }

    /** Contínuo ao andar pelo plano de uma face em direção à aresta e além (zona fantasma): sem degraus. */
    @Test
    void continuoAoAtravessarAFaixa() {
        FaceBlendMath.Terms t = new FaceBlendMath.Terms();
        double maxStep = 0.0;
        double z = 1_234.0;
        double previous = blended(CUBE.centerX(0) + 4_096.0 - 1_200.0, z, t);
        for (double x = CUBE.centerX(0) + 4_096.0 - 1_199.0; x <= CUBE.centerX(0) + 4_096.0 + 900.0; x += 1.0) {
            double value = blended(x, z, t);
            maxStep = Math.max(maxStep, Math.abs(value - previous));
            previous = value;
        }
        // o gradiente do ruído sintético é ~0,01 por bloco; a mistura não pode passar muito disso
        assertTrue(maxStep < 0.02, "maior degrau entre blocos vizinhos: " + maxStep);
    }

    /** Entrada sintética com o caminho de volume ingênuo: o volume tem de igualar o ponto a ponto, dentro e fora da faixa. */
    private static final DensitySampler INNER = new DensitySampler() {
        @Override
        public void sampleVolume(SamplerContext context, DensityBuffer out, DensityVolume volume) {
            DensitySampler.sampleVolumeNaive(context, out, volume, this);
        }

        @Override
        public float sampleValue(SamplerContext context, int x, int y, int z) {
            return (float) (f(x, z) + 0.01 * y);
        }
    };

    @Test
    void volumeIgualAoPontoAPonto() {
        FaceBlendSampler sampler = new FaceBlendSampler(INNER, CUBE, W);
        SamplerContext ctx = SamplerContext.EMPTY_UNCACHED;
        int edgeX = (int) (CUBE.centerX(0) + 4_096);
        // volumes dentro da faixa, na fronteira dela, na zona fantasma, no canto e no interior
        int[][] origins = {{edgeX - 40, 0}, {edgeX - W - 8, 100}, {edgeX + 16, -300}, {edgeX - 8, 4_096 - 8}, {0, 0},
            {edgeX + 700, 2_000}};
        for (int[] origin : origins) {
            for (int[] step : new int[][] {{1, 1, 1}, {4, 8, 4}}) {
                DensityVolume volume = new DensityVolume(5, 4, 5, origin[0], -8, origin[1], step[0], step[1], step[2]);
                DensityBuffer out = DensityBuffer.createUnpooled(volume.size());
                sampler.sampleVolume(ctx, out, volume);
                for (int z = 0; z < volume.sizeZ(); z++) {
                    for (int x = 0; x < volume.sizeX(); x++) {
                        for (int y = 0; y < volume.sizeY(); y++) {
                            float expected = sampler.sampleValue(ctx, volume.blockX(x), volume.blockY(y), volume.blockZ(z));
                            assertEquals(expected, out.get(volume.indexUnchecked(x, y, z)), 1e-5F,
                                    "origem=" + origin[0] + "," + origin[1] + " passo=" + step[0] + " x=" + x + " y=" + y + " z=" + z);
                        }
                    }
                }
            }
        }
    }

    @Test
    void terraDeTesteDoCuboTemFaceDe8192() {
        CubeGeometry cube = com.spacehorizons.planet.geometry.PlanetGeometries.cubeOf(com.spacehorizons.planet.Planets.CUBETEST_EARTH);
        assertTrue(cube != null);
        assertEquals(8_192, cube.faceSize());
        assertEquals(1_024, cube.ghostHalf());
        // o spawn (centro da face 0) fica no plano em (0, 0), como na Terra de hoje
        assertEquals(0.0, cube.centerX(0));
        assertEquals(0.0, cube.centerZ(0));
        // a meia-faixa padrão cabe na zona fantasma
        assertTrue(FaceBlendMath.DEFAULT_HALF_BAND <= cube.ghostHalf());
    }

    @Test
    void climaPorLatitudeReal() {
        double equator = com.spacehorizons.worldgen.density.LatitudeClimate.offsetForFraction(
                com.spacehorizons.worldgen.density.LatitudeClimate.fractionForLatitude(0.0, 70.0));
        double mid = com.spacehorizons.worldgen.density.LatitudeClimate.offsetForFraction(
                com.spacehorizons.worldgen.density.LatitudeClimate.fractionForLatitude(Math.toRadians(35.0), 70.0));
        double pole = com.spacehorizons.worldgen.density.LatitudeClimate.offsetForFraction(
                com.spacehorizons.worldgen.density.LatitudeClimate.fractionForLatitude(Math.PI / 2.0, 70.0));
        double south = com.spacehorizons.worldgen.density.LatitudeClimate.offsetForFraction(
                com.spacehorizons.worldgen.density.LatitudeClimate.fractionForLatitude(-Math.PI / 2.0, 70.0));
        assertTrue(equator > mid && mid > pole, equator + " " + mid + " " + pole);
        assertEquals(pole, south, 1e-9);
        // o polo é de fato frio (D7): o mesmo esfriamento total que a barreira polar tinha no cilindro
        assertEquals(-com.spacehorizons.worldgen.density.LatitudeClimate.POLE_COOLING, pole, 1e-6);
    }

    @Test
    void margemDeEstruturasValeParaQualquerArestaEAZonaFantasma() {
        PlanetGeometry geometry = CUBE;
        double inside = CUBE.centerX(0) + 4_096.0 - 700.0;
        assertTrue(geometry.edgeDistance(inside, 0.0) >= PlanetNoiseChunkGenerator.STRUCTURE_SEAM_MARGIN);
        assertTrue(geometry.edgeDistance(CUBE.centerX(0) + 4_096.0 - 600.0, 0.0) < PlanetNoiseChunkGenerator.STRUCTURE_SEAM_MARGIN);
        assertTrue(geometry.edgeDistance(CUBE.centerX(0) + 4_096.0 + 100.0, 0.0) < 0.0);
        Crossing none = CUBE.crossing(inside, 0.0);
        assertEquals(null, none);
    }
}
