package com.spacehorizons.worldgen.density;

import java.util.IdentityHashMap;
import java.util.Map;

import com.spacehorizons.planet.geometry.CubeGeometry;

import net.minecraft.core.Direction;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunctions;
import net.minecraft.world.level.levelgen.densityfunction.DfRewriteRule;
import net.minecraft.world.level.levelgen.densityfunction.generator.GradientFunction;

/**
 * Regra de reescrita do cubo-esfera: embrulha em FaceBlendLeaf toda função que lê X ou Z diretamente (as mesmas do SeamRewrite,
 * mais os gradientes em Z), com a mesma memória por identidade, referências expandidas e folhas não percorridas por dentro. Uma
 * instância por raiz.
 *
 * Mesma limitação do SeamRewrite: o ruído das regras de superfície (SurfaceSystem) e o sorteio posicional das células dos
 * aquíferos continuam indexados pelo plano e podem destoar na aresta.
 */
final class FaceBlendRewrite implements DfRewriteRule {
    private final CubeGeometry cube;
    private final int halfBand;
    private final Map<DensityFunction, DensityFunction> memo = new IdentityHashMap<>();

    FaceBlendRewrite(CubeGeometry cube, int halfBand) {
        if (halfBand <= 0 || halfBand > cube.ghostHalf()) {
            throw new IllegalArgumentException("faixa de mistura inválida: " + halfBand + " (zona fantasma " + cube.ghostHalf() + ")");
        }
        this.cube = cube;
        this.halfBand = halfBand;
    }

    @Override
    public DensityFunction rewrite(DensityFunction function) {
        DensityFunction source = function;
        while (source instanceof DensityFunctions.HolderHolder holder) {
            source = holder.function().value();
        }

        DensityFunction cached = this.memo.get(source);
        if (cached != null) {
            return cached;
        }

        DensityFunction result;
        if (source instanceof FaceBlendLeaf) {
            result = source;
        } else if (source instanceof FaceBlendFunction nested) {
            result = this.rewrite(nested.input());
        } else if (readsPlane(source)) {
            result = new FaceBlendLeaf(source, this.cube, this.halfBand);
        } else {
            result = source.rewriteChildren(this);
        }
        this.memo.put(source, result);
        return result;
    }

    /** Funções que obtêm X ou Z do contexto: as de ruído (SeamRewrite.readsX) e os gradientes em X ou Z. */
    static boolean readsPlane(DensityFunction function) {
        return SeamRewrite.readsX(function)
                || function instanceof GradientFunction gradient && gradient.axis() == Direction.Axis.Z;
    }
}
