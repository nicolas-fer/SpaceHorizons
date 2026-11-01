package com.spacehorizons.worldgen.density;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.spacehorizons.planet.PlanetDefinition;
import com.spacehorizons.planet.Planets;
import com.spacehorizons.planet.geometry.CubeGeometry;
import com.spacehorizons.planet.geometry.PlanetGeometries;
import com.spacehorizons.planet.geometry.WorldShape;

import net.minecraft.resources.Identifier;
import net.minecraft.util.Interval;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import net.minecraft.world.level.levelgen.densityfunction.DensitySampler;
import net.minecraft.world.level.levelgen.densityfunction.DfRewriteRule;

/**
 * Função de densidade "spacehorizons:face_blend": torna a função de entrada contínua nas arestas e nos cantos do cubo-esfera do
 * planeta (mistura de 2 faces nas arestas, de 3 nos cantos; ver {@link FaceBlendMath}) e igual dos dois lados (função da direção),
 * sem mudar nada longe delas. É o equivalente de "spacehorizons:periodic_x" para o cubo.
 *
 * Como o periodic_x, não avalia nada sozinha: no otimizador ela se substitui pela entrada reescrita por FaceBlendRewrite.
 */
public record FaceBlendFunction(Identifier planet, int halfBand, DensityFunction input) implements DensityFunction {
    public static final MapCodec<FaceBlendFunction> CODEC = RecordCodecBuilder.mapCodec(
            instance -> instance.group(
                    Identifier.CODEC.fieldOf("planet").forGetter(FaceBlendFunction::planet),
                    Codec.INT.optionalFieldOf("half_band", FaceBlendMath.DEFAULT_HALF_BAND).forGetter(FaceBlendFunction::halfBand),
                    DensityFunction.CODEC.fieldOf("input").forGetter(FaceBlendFunction::input))
                    .apply(instance, FaceBlendFunction::new));

    @Override
    public DensitySampler compileSampler(DensityFunction.CompileContext context) {
        throw new IllegalStateException("face_blend precisa passar pelo otimizador antes de compilar");
    }

    @Override
    public DensityFunction rewriteChildren(DfRewriteRule rule) {
        PlanetDefinition definition = Planets.byId(this.planet)
                .orElseThrow(() -> new IllegalStateException("planeta desconhecido em face_blend: " + this.planet));
        CubeGeometry cube = PlanetGeometries.cubeOf(definition, WorldShape.CUBE);
        if (cube == null) {
            throw new IllegalStateException("face_blend exige um planeta em cubo-esfera: " + this.planet);
        }
        DensityFunction blended = new FaceBlendRewrite(cube, this.halfBand).rewrite(this.input);
        return rule.rewrite(blended);
    }

    @Override
    public Interval range() {
        return this.input.range();
    }

    @Override
    public @DensityFunction.Axes int domainAxes() {
        return this.input.domainAxes();
    }

    @Override
    public MapCodec<FaceBlendFunction> codec() {
        return CODEC;
    }
}
