package com.spacehorizons.worldgen.density;

import java.util.Arrays;

import com.spacehorizons.planet.geometry.CubeGeometry;

import net.minecraft.world.level.levelgen.densityfunction.DensityBuffer;
import net.minecraft.world.level.levelgen.densityfunction.DensitySampler;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.levelgen.densityfunction.ScopedDensityBuffer;

/**
 * Sampler da FaceBlendLeaf: avalia o sampler de entrada nas coordenadas de plano de cada face que entra na mistura da coluna
 * (ver {@link FaceBlendMath}). Fora da faixa é a entrada sem mexer em nada (o volume inteiro de uma vez); dentro dela, coluna a
 * coluna (cada face vizinha tem coordenadas irregulares). Fica fora da record para ser testável sem inicializar os registros do
 * Minecraft.
 */
public record FaceBlendSampler(DensitySampler input, CubeGeometry cube, int configuredHalfBand) implements DensitySampler {
    @Override
    public float sampleValue(SamplerContext context, int blockX, int blockY, int blockZ) {
        int halfBand = FaceBlendMath.effectiveHalfBand(this.configuredHalfBand);
        if (!FaceBlendMath.needsBlend(this.cube, blockX, blockZ, halfBand)) {
            return this.input.sampleValue(context, blockX, blockY, blockZ);
        }
        FaceBlendMath.Terms terms = new FaceBlendMath.Terms();
        FaceBlendMath.terms(this.cube, blockX, blockZ, halfBand, terms);
        double sum = 0.0;
        for (int i = 0; i < terms.count; i++) {
            sum += terms.weight[i] * this.input.sampleValue(context, (int) Math.round(terms.x[i]), blockY, (int) Math.round(terms.z[i]));
        }
        return (float) sum;
    }

    @Override
    public void sampleVolume(SamplerContext context, DensityBuffer outputBuffer, DensityVolume volume) {
        int halfBand = FaceBlendMath.effectiveHalfBand(this.configuredHalfBand);
        int sizeX = volume.sizeX();
        int sizeZ = volume.sizeZ();
        int bandColumns = 0;
        boolean[] band = new boolean[sizeX * sizeZ];
        for (int z = 0; z < sizeZ; z++) {
            for (int x = 0; x < sizeX; x++) {
                boolean inBand = FaceBlendMath.needsBlend(this.cube, volume.blockX(x), volume.blockZ(z), halfBand);
                band[z * sizeX + x] = inBand;
                if (inBand) {
                    bandColumns++;
                }
            }
        }
        if (bandColumns < band.length) {
            // volume com colunas fora da faixa: elas saem direto da entrada (as da faixa são sobrescritas depois)
            this.input.sampleVolume(context, outputBuffer, volume);
            if (bandColumns == 0) {
                return;
            }
        }

        int sizeY = volume.sizeY();
        float[] column = new float[sizeY];
        FaceBlendMath.Terms terms = new FaceBlendMath.Terms();
        for (int z = 0; z < sizeZ; z++) {
            for (int x = 0; x < sizeX; x++) {
                if (!band[z * sizeX + x]) {
                    continue;
                }
                FaceBlendMath.terms(this.cube, volume.blockX(x), volume.blockZ(z), halfBand, terms);
                Arrays.fill(column, 0.0F);
                for (int i = 0; i < terms.count; i++) {
                    DensityVolume run = new DensityVolume(1, sizeY, 1, (int) Math.round(terms.x[i]), volume.minBlockY(),
                            (int) Math.round(terms.z[i]), volume.stepBlockX(), volume.stepBlockY(), volume.stepBlockZ());
                    try (ScopedDensityBuffer buffer = context.acquireBuffer(run)) {
                        this.input.sampleVolume(context, buffer, run);
                        double w = terms.weight[i];
                        for (int y = 0; y < sizeY; y++) {
                            column[y] += (float) (w * buffer.get(run.indexUnchecked(0, y, 0)));
                        }
                    }
                }
                for (int y = 0; y < sizeY; y++) {
                    outputBuffer.set(volume.indexUnchecked(x, y, z), column[y]);
                }
            }
        }
    }
}
