package com.spacehorizons.worldgen.density;

import com.spacehorizons.planet.geometry.CubeGeometry;

/**
 * Matemática pura da mistura de faces do cubo-esfera (F2 de {@code docs/PLANO_CUBO_ESFERA.md}, seção 2.2.1). Sem Minecraft,
 * para ser testável.
 *
 * Uma função {@code f(x, z)} do plano (o ruído do Overworld) vira uma {@code g(x, z)} que só depende da DIREÇÃO na esfera,
 * inclusive na zona fantasma, e é contínua nas arestas e nos cantos:
 *  - longe das arestas (margem {@code m >= W}) {@code g = f(x, z)}, o terreno de sempre;
 *  - perto delas cada face {@code f} com margem {@code m_f > −W} entra com o peso {@code ω_f = smoothstep((m_f + W) / 2W)} e a
 *    avaliação {@code f(p_f)}, onde {@code p_f} é o ponto do plano da carta da face {@code f} que tem a direção do ponto;
 *  - o resultado é {@code Σ ω_f f(p_f) / √Σ ω_f²} (preserva a variância, como o cos·a + sin·b da costura em X). Nas arestas
 *    são 2 termos; nos cantos, 3.
 *
 * {@code m_f} é a distância (em blocos da carta) da direção até a aresta da face {@code f}: positiva dentro dela, negativa
 * fora. Vizinhas simétricas: do outro lado da aresta os mesmos dois termos entram com os mesmos pesos.
 */
public final class FaceBlendMath {
    /** Meia largura padrão da faixa de mistura, em blocos (decisão D8, medida no autoteste {@code cubeseam}). */
    public static final int DEFAULT_HALF_BAND = 512;

    private static volatile int halfBandOverride;

    private FaceBlendMath() {
    }

    /** Só para o autoteste: troca a meia-faixa em uso (0 = a configurada) para medir {@code W} numa corrida só. */
    public static void setHalfBandOverride(int halfBand) {
        halfBandOverride = halfBand;
    }

    /** A meia-faixa em uso: a do autoteste, se houver, senão a configurada. */
    public static int effectiveHalfBand(int configured) {
        int override = halfBandOverride;
        return override > 0 ? override : configured;
    }

    /** Termos de uma coluna: até 3 faces. {@code count == 1} com peso 1 é o caso comum (identidade, {@code blended} falso). */
    public static final class Terms {
        public final int[] face = new int[6];
        public final double[] x = new double[6];
        public final double[] z = new double[6];
        public final double[] weight = new double[6];
        public int count;
        /** A coluna está dentro da faixa de mistura (ou na zona fantasma)? Falso: um termo só, o ponto original. */
        public boolean blended;

        private final double[] dir = new double[3];
        private final double[] plane = new double[2];
    }

    /** Peso suave (smoothstep) em [0, 1] de uma face com margem {@code margin}. */
    public static double rawWeight(double margin, int halfBand) {
        double t = (margin + halfBand) / (2.0 * halfBand);
        if (t <= 0.0) {
            return 0.0;
        }
        if (t >= 1.0) {
            return 1.0;
        }
        return t * t * (3.0 - 2.0 * t);
    }

    /** A coluna (x, z) do plano precisa de mistura? (a menos de {@code halfBand} da aresta da própria face, ou na zona fantasma). */
    public static boolean needsBlend(CubeGeometry cube, double x, double z, int halfBand) {
        return cube.edgeDistance(x, z) < halfBand;
    }

    /**
     * Calcula os termos da coluna (x, z). Os pesos já saem normalizados (Σ k² = 1). Os pontos dos termos de outras faces são os da
     * carta delas (reais, para o chamador arredondar); o da face da própria coluna é o ponto original.
     */
    public static void terms(CubeGeometry cube, double x, double z, int halfBand, Terms out) {
        int own = cube.faceOf(x, z);
        double edge = cube.edgeDistance(x, z);
        if (edge >= halfBand) {
            out.count = 1;
            out.blended = false;
            out.face[0] = own;
            out.x[0] = x;
            out.z[0] = z;
            out.weight[0] = 1.0;
            return;
        }
        out.blended = true;
        cube.toDirection(x, z, out.dir);
        double half = cube.faceSize() / 2.0;
        int n = 0;
        double sumSquares = 0.0;
        for (int f = 0; f < 6; f++) {
            double px;
            double pz;
            double margin;
            if (f == own) {
                px = x;
                pz = z;
                margin = edge;
            } else {
                cube.projectOnFace(f, out.dir[0], out.dir[1], out.dir[2], out.plane);
                px = out.plane[0];
                pz = out.plane[1];
                margin = half - Math.max(Math.abs(px - cube.centerX(f)), Math.abs(pz - cube.centerZ(f)));
            }
            if (margin <= -halfBand) {
                continue;
            }
            double w = rawWeight(margin, halfBand);
            out.face[n] = f;
            out.x[n] = px;
            out.z[n] = pz;
            out.weight[n] = w;
            sumSquares += w * w;
            n++;
        }
        double norm = 1.0 / Math.sqrt(sumSquares);
        for (int i = 0; i < n; i++) {
            out.weight[i] *= norm;
        }
        out.count = n;
    }
}
