package com.spacehorizons.client;

import org.joml.Matrix4f;
import org.joml.Matrix4fc;

/**
 * A matriz que o vanilla multiplica à projeção do mundo em todo quadro: balanço dos passos ({@code bobView}), tranco do dano ({@code bobHurt}) e o
 * efeito de náusea/portal. A projeção que o vanilla usa no terreno, nas estrelas e no halo ({@code RenderSystem.getProjectionMatrixBuffer}) é
 * {@code cameraRenderState.projectionMatrix × esta}; quem monta a própria projeção (corpos, malha orbital, naves distantes) precisa multiplicá-la
 * também, senão o disco da Terra, a Lua e a malha ficam parados enquanto o céu balança com os passos ou treme com o dano. Preenchida por
 * {@code GameRendererMixin} no início de cada {@code renderLevel}.
 */
public final class FrameBob {
    private static final Matrix4f MATRIX = new Matrix4f();
    private static final Matrix4f IDENTITY = new Matrix4f();
    /** Só no autoteste do céu: ignora a matriz (reproduz o comportamento de antes da correção, para medir o "antes"). */
    public static volatile boolean disabled;

    private FrameBob() {
    }

    /** Guarda a matriz do quadro atual. */
    public static void set(Matrix4fc matrix) {
        MATRIX.set(matrix);
    }

    /** A matriz do quadro (identidade quando nada balança); não modifique. */
    public static Matrix4fc matrix() {
        return disabled ? IDENTITY : MATRIX;
    }
}
