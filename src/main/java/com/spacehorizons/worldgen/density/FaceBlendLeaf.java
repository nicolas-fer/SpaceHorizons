package com.spacehorizons.worldgen.density;

import com.mojang.serialization.MapCodec;
import com.spacehorizons.planet.geometry.CubeGeometry;

import net.minecraft.util.Interval;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import net.minecraft.world.level.levelgen.densityfunction.DensitySampler;
import net.minecraft.world.level.levelgen.densityfunction.DfRewriteRule;

/**
 * Folha do cubo-esfera: avalia a função de entrada (um ruído e tudo que ele lê de X e Z, incluindo os shifts) nas coordenadas de
 * plano de cada face que entra na mistura da coluna (ver {@link FaceBlendMath}). Só nasce do FaceBlendRewrite, depois da leitura
 * dos dados; nunca é serializada.
 */
public record FaceBlendLeaf(DensityFunction input, CubeGeometry geometry, int halfBand) implements DensityFunction {
    private static final float SQRT_3 = (float) Math.sqrt(3.0);

    @Override
    public DensitySampler compileSampler(DensityFunction.CompileContext context) {
        return new FaceBlendSampler(this.input.compileSampler(context), this.geometry, this.halfBand);
    }

    @Override
    public DensityFunction rewriteChildren(DfRewriteRule rule) {
        DensityFunction newInput = rule.rewrite(this.input);
        return newInput == this.input ? this : new FaceBlendLeaf(newInput, this.geometry, this.halfBand);
    }

    /** Σ k·a com Σ k² = 1 e até 3 termos fica em [lo·raiz3 se lo&lt;0, hi·raiz3 se hi&gt;0]; senão não sai do intervalo. */
    @Override
    public Interval range() {
        Interval range = this.input.range();
        float lo = range.min();
        float hi = range.max();
        if (Float.isNaN(lo) || Float.isNaN(hi)) {
            return range;
        }
        return Interval.of(lo < 0.0F ? lo * SQRT_3 : lo, hi > 0.0F ? hi * SQRT_3 : hi);
    }

    @Override
    public @DensityFunction.Axes int domainAxes() {
        return this.input.domainAxes();
    }

    @Override
    public MapCodec<FaceBlendLeaf> codec() {
        throw new UnsupportedOperationException("FaceBlendLeaf nunca é serializado");
    }
}
