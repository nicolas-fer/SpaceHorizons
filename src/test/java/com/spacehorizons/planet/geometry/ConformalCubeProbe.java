package com.spacehorizons.planet.geometry;

/**
 * Medidor do cubo CONFORMAL (só para a tabela e a decisão D2 do plano; não é uma geometria do jogo). A projeção conformal
 * leva a face (um quadrado esférico de cantos de 120°) a um quadrado de blocos por uma aplicação conforme f = φ + iψ, que preserva
 * ângulos: a grade é ortogonal em todo lugar e as duas faces de uma aresta se encontram sem giro.
 *
 * Como achar f: φ é harmônica na face (metade esquerda e direita do contorno em φ = ∓1; as outras duas sem fluxo) e ψ(x, y) =
 * φ(y, x) pela simetria de 90° do quadrado. A equação de Laplace é invariante por mapas conformes, então é resolvida na carta
 * gnomônica (x = tan α, y = tan β), onde o operador da esfera é {@code ∇·(K ∇φ) = 0} com {@code K = √g gⁱʲ =
 * (1/ρ)·[[1+x², xy], [xy, 1+y²]]} e {@code ρ² = 1 + x² + y²}. Elementos finitos Q1 numa grade uniforme, gradiente conjugado.
 *
 * A escala (comprimento de arco por bloco, o que a tabela 1.2 chama de escala) sai de {@code s = 4 / (π · |∇φ|_esfera)}: φ varia
 * de −1 a 1 em S = πR/2 blocos.
 */
final class ConformalCubeProbe {
    private final int n;
    private final double h;
    private final double[] phi;
    private final double[] gradX;
    private final double[] gradY;
    private double energy;

    /** Resolve com {@code n} elementos por lado (n par). */
    ConformalCubeProbe(int n) {
        this.n = n;
        this.h = 2.0 / n;
        this.phi = new double[(n + 1) * (n + 1)];
        solve();
        this.gradX = new double[phi.length];
        this.gradY = new double[phi.length];
        nodalGradients();
    }

    private int idx(int i, int j) {
        return i * (n + 1) + j;
    }

    /** K em (x, y): {kxx, kxy, kyy}. */
    private static void k(double x, double y, double[] out) {
        double rho = Math.sqrt(1.0 + x * x + y * y);
        out[0] = (1.0 + x * x) / rho;
        out[1] = x * y / rho;
        out[2] = (1.0 + y * y) / rho;
    }

    /** y = A·v (rigidez Q1 com K nos 2x2 pontos de Gauss). */
    private void apply(double[] v, double[] out) {
        java.util.Arrays.fill(out, 0.0);
        double g = 1.0 / Math.sqrt(3.0);
        double[] points = {-g, g};
        double[] kk = new double[3];
        double w = h * h / 4.0;
        double[] gx = new double[4];
        double[] gy = new double[4];
        for (int i = 0; i < n; i++) {
            for (int j = 0; j < n; j++) {
                int[] node = {idx(i, j), idx(i + 1, j), idx(i + 1, j + 1), idx(i, j + 1)};
                double cx = -1.0 + (i + 0.5) * h;
                double cy = -1.0 + (j + 0.5) * h;
                for (double xi : points) {
                    for (double eta : points) {
                        // N = ¼(1 + ξ_k ξ)(1 + η_k η), com (ξ_k, η_k) = (−1,−1), (1,−1), (1,1), (−1,1)
                        double[] sx = {-1, 1, 1, -1};
                        double[] sy = {-1, -1, 1, 1};
                        double dxdxi = h / 2.0;
                        double fx = 0;
                        double fy = 0;
                        for (int m = 0; m < 4; m++) {
                            gx[m] = 0.25 * sx[m] * (1 + sy[m] * eta) / dxdxi;
                            gy[m] = 0.25 * sy[m] * (1 + sx[m] * xi) / dxdxi;
                            fx += v[node[m]] * gx[m];
                            fy += v[node[m]] * gy[m];
                        }
                        k(cx + xi * h / 2.0, cy + eta * h / 2.0, kk);
                        double fluxX = kk[0] * fx + kk[1] * fy;
                        double fluxY = kk[1] * fx + kk[2] * fy;
                        for (int m = 0; m < 4; m++) {
                            out[node[m]] += w * (gx[m] * fluxX + gy[m] * fluxY);
                        }
                    }
                }
            }
        }
    }

    private void solve() {
        int size = phi.length;
        boolean[] fixed = new boolean[size];
        for (int j = 0; j <= n; j++) {
            fixed[idx(0, j)] = true;
            fixed[idx(n, j)] = true;
            phi[idx(0, j)] = -1.0;
            phi[idx(n, j)] = 1.0;
        }
        for (int i = 1; i < n; i++) {
            for (int j = 0; j <= n; j++) {
                phi[idx(i, j)] = -1.0 + i * h;
            }
        }
        double[] r = new double[size];
        apply(phi, r);
        for (int i = 0; i < size; i++) {
            r[i] = fixed[i] ? 0.0 : -r[i];
        }
        double[] d = r.clone();
        double[] delta = new double[size];
        double[] ad = new double[size];
        double rr = dot(r, r);
        double stop = 1e-24 * Math.max(rr, 1e-30);
        for (int it = 0; it < 20_000 && rr > stop; it++) {
            apply(d, ad);
            for (int i = 0; i < size; i++) {
                if (fixed[i]) {
                    ad[i] = 0.0;
                }
            }
            double alpha = rr / dot(d, ad);
            for (int i = 0; i < size; i++) {
                delta[i] += alpha * d[i];
                r[i] -= alpha * ad[i];
            }
            double next = dot(r, r);
            double beta = next / rr;
            rr = next;
            for (int i = 0; i < size; i++) {
                d[i] = r[i] + beta * d[i];
            }
        }
        for (int i = 0; i < size; i++) {
            phi[i] += delta[i];
        }
        double[] a = new double[size];
        apply(phi, a);
        energy = dot(phi, a);
    }

    private static double dot(double[] a, double[] b) {
        double s = 0;
        for (int i = 0; i < a.length; i++) {
            s += a[i] * b[i];
        }
        return s;
    }

    /** ∬ ∇φ·K∇φ: para a aplicação conforme exata é a área do quadrado imagem, 4. */
    double energy() {
        return energy;
    }

    /** Gradiente nos nós: média dos centros dos elementos vizinhos. */
    private void nodalGradients() {
        double[] cellX = new double[n * n];
        double[] cellY = new double[n * n];
        for (int i = 0; i < n; i++) {
            for (int j = 0; j < n; j++) {
                double p00 = phi[idx(i, j)];
                double p10 = phi[idx(i + 1, j)];
                double p11 = phi[idx(i + 1, j + 1)];
                double p01 = phi[idx(i, j + 1)];
                cellX[i * n + j] = ((p10 - p00) + (p11 - p01)) / (2 * h);
                cellY[i * n + j] = ((p01 - p00) + (p11 - p10)) / (2 * h);
            }
        }
        for (int i = 0; i <= n; i++) {
            for (int j = 0; j <= n; j++) {
                double sx = 0;
                double sy = 0;
                int count = 0;
                for (int di = -1; di <= 0; di++) {
                    for (int dj = -1; dj <= 0; dj++) {
                        int ci = i + di;
                        int cj = j + dj;
                        if (ci >= 0 && ci < n && cj >= 0 && cj < n) {
                            sx += cellX[ci * n + cj];
                            sy += cellY[ci * n + cj];
                            count++;
                        }
                    }
                }
                gradX[idx(i, j)] = sx / count;
                gradY[idx(i, j)] = sy / count;
            }
        }
    }

    private double interpolate(double[] field, double x, double y) {
        double fx = (x + 1.0) / h;
        double fy = (y + 1.0) / h;
        int i = Math.max(0, Math.min(n - 1, (int) Math.floor(fx)));
        int j = Math.max(0, Math.min(n - 1, (int) Math.floor(fy)));
        double tx = fx - i;
        double ty = fy - j;
        return (1 - tx) * (1 - ty) * field[idx(i, j)] + tx * (1 - ty) * field[idx(i + 1, j)]
                + tx * ty * field[idx(i + 1, j + 1)] + (1 - tx) * ty * field[idx(i, j + 1)];
    }

    /** Norma ao quadrado do gradiente de uma função com derivadas (gx, gy) em (x, y), na métrica da esfera. */
    private static double norm2(double gx, double gy, double x, double y) {
        double rho2 = 1.0 + x * x + y * y;
        return rho2 * ((1 + x * x) * gx * gx + 2 * x * y * gx * gy + (1 + y * y) * gy * gy);
    }

    /** Escala conformal (arco por bloco) em (α, β). */
    double scale(double alpha, double beta) {
        double x = Math.tan(alpha);
        double y = Math.tan(beta);
        double gx = interpolate(gradX, x, y);
        double gy = interpolate(gradY, x, y);
        return 4.0 / (Math.PI * Math.sqrt(norm2(gx, gy, x, y)));
    }

    /**
     * Medida de conformalidade da solução: |∇φ| / |∇ψ| (deve ser 1) e o cosseno do ângulo entre os gradientes (deve ser 0),
     * com ψ(x, y) = φ(y, x), em (α, β). out = {razão, cosseno}.
     */
    void conformality(double alpha, double beta, double[] out) {
        double x = Math.tan(alpha);
        double y = Math.tan(beta);
        double px = interpolate(gradX, x, y);
        double py = interpolate(gradY, x, y);
        // ψ(x, y) = φ(y, x) → ψ_x = φ_y(y, x), ψ_y = φ_x(y, x)
        double qx = interpolate(gradY, y, x);
        double qy = interpolate(gradX, y, x);
        double rho2 = 1.0 + x * x + y * y;
        double cross = rho2 * ((1 + x * x) * px * qx + x * y * (px * qy + py * qx) + (1 + y * y) * py * qy);
        double a = Math.sqrt(norm2(px, py, x, y));
        double b = Math.sqrt(norm2(qx, qy, x, y));
        out[0] = a / b;
        out[1] = cross / (a * b);
    }

    /** Direção conformal do eixo u em (α, β), na carta gnomônica: o vetor (vx, vy) com ∇φ·v = 1 e ∇ψ·v = 0. */
    void uDirection(double alpha, double beta, double[] out) {
        double x = Math.tan(alpha);
        double y = Math.tan(beta);
        double px = interpolate(gradX, x, y);
        double py = interpolate(gradY, x, y);
        double qx = interpolate(gradY, y, x);
        double qy = interpolate(gradX, y, x);
        double det = px * qy - py * qx;
        out[0] = qy / det;
        out[1] = -qx / det;
    }
}
