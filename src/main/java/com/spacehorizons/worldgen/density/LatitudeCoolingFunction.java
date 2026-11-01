package com.spacehorizons.worldgen.density;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.spacehorizons.planet.PlanetDefinition;
import com.spacehorizons.planet.Planets;
import com.spacehorizons.planet.geometry.CubeGeometry;
import com.spacehorizons.planet.geometry.PlanetGeometries;
import com.spacehorizons.planet.geometry.WorldShape;

import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Interval;
import net.minecraft.world.level.levelgen.densityfunction.DensityBuffer;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import net.minecraft.world.level.levelgen.densityfunction.DensitySampler;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.densityfunction.DfRewriteRule;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;

/**
 * Função de densidade "spacehorizons:latitude_cooling": só depende de Z e devolve o deslocamento de
 * temperatura por latitude (LatitudeClimate) do planeta. O datapack soma isto à temperatura do Overworld.
 */
public record LatitudeCoolingFunction(Identifier planet, WorldShape geometry) implements DensityFunction {
    public static final MapCodec<LatitudeCoolingFunction> CODEC = RecordCodecBuilder.mapCodec(
            instance -> instance.group(
                    Identifier.CODEC.fieldOf("planet").forGetter(LatitudeCoolingFunction::planet),
                    WorldShape.CODEC.optionalFieldOf("geometry", WorldShape.CYLINDER).forGetter(LatitudeCoolingFunction::geometry))
                    .apply(instance, LatitudeCoolingFunction::new));

    @Override
    public DensitySampler compileSampler(DensityFunction.CompileContext context) {
        PlanetDefinition definition = Planets.byId(this.planet)
                .orElseThrow(() -> new IllegalStateException("planeta desconhecido em latitude_cooling: " + this.planet));
        CubeGeometry cube = PlanetGeometries.cubeOf(definition, this.geometry);
        if (cube != null) {
            return new CubeSampler(cube, definition.maxLatitudeDegrees());
        }
        return new Sampler(definition.maxLatitudeBlocks());
    }

    @Override
    public DensityFunction rewriteChildren(DfRewriteRule rule) {
        return this;
    }

    @Override
    public Interval range() {
        return Interval.of(-LatitudeClimate.POLE_COOLING, LatitudeClimate.EQUATOR_WARMTH);
    }

    @Override
    public @DensityFunction.Axes int domainAxes() {
        // no cubo a latitude vem da direção na esfera, que depende de X e de Z do plano
        boolean cube = Planets.byId(this.planet).map(p -> PlanetGeometries.cubeOf(p, this.geometry) != null).orElse(false);
        return cube ? DensityFunction.axesFrom(Direction.Axis.X) | DensityFunction.axesFrom(Direction.Axis.Z)
                : DensityFunction.axesFrom(Direction.Axis.Z);
    }

    @Override
    public MapCodec<LatitudeCoolingFunction> codec() {
        return CODEC;
    }

    private record Sampler(double maxLatitudeBlocks) implements DensitySampler {
        @Override
        public float sampleValue(SamplerContext context, int blockX, int blockY, int blockZ) {
            return LatitudeClimate.offset(blockZ, this.maxLatitudeBlocks);
        }

        @Override
        public void sampleVolume(SamplerContext context, DensityBuffer outputBuffer, DensityVolume volume) {
            for (int z = 0; z < volume.sizeZ(); z++) {
                float value = LatitudeClimate.offset(volume.blockZ(z), this.maxLatitudeBlocks);
                for (int x = 0; x < volume.sizeX(); x++) {
                    outputBuffer.setRange(volume.indexUnchecked(x, 0, z), volume.sizeY(), value);
                }
            }
        }
    }

    /** Clima do cubo-esfera: latitude real da direção da coluna (D7 do plano do cubo). */
    private record CubeSampler(CubeGeometry cube, double maxLatitudeDegrees) implements DensitySampler {
        float at(int blockX, int blockZ) {
            double[] dir = new double[3];
            this.cube.toDirection(blockX, blockZ, dir);
            double latitude = Math.asin(Math.max(-1.0, Math.min(1.0, dir[1])));
            return LatitudeClimate.offsetForFraction(LatitudeClimate.fractionForLatitude(latitude, this.maxLatitudeDegrees));
        }

        @Override
        public float sampleValue(SamplerContext context, int blockX, int blockY, int blockZ) {
            return at(blockX, blockZ);
        }

        @Override
        public void sampleVolume(SamplerContext context, DensityBuffer outputBuffer, DensityVolume volume) {
            for (int z = 0; z < volume.sizeZ(); z++) {
                for (int x = 0; x < volume.sizeX(); x++) {
                    outputBuffer.setRange(volume.indexUnchecked(x, 0, z), volume.sizeY(), at(volume.blockX(x), volume.blockZ(z)));
                }
            }
        }
    }
}
