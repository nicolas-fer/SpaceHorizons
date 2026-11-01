package com.spacehorizons.planet.geometry;

/**
 * Cubo-esfera: seis faces quadradas de lado {@code S} blocos (S = C/4: o raio {@code R = 2S/π} e a física orbital ficam os de
 * hoje), projeção equiangular ({@code dir = normalize(eixo + tan α · eU + tan β · eV)}, {@code α = u/R}) e as faces num plano
 * de blocos separadas por lacunas {@code G = 2·Gh}. A metade {@code Gh} de cada lado é a zona fantasma da face: terreno de
 * verdade (a projeção continua além da aresta), onde nada se constrói. Ao passar da aresta o jogador é levado à face vizinha
 * ({@link #crossing}).
 *
 * Faces (eixo no corpo-fixo): 0 = +X (centro do plano, o spawn), 1 = +Z, 2 = −X, 3 = −Z (cinturão equatorial, em x = 0, P, 2P e
 * −P), 4 = +Y (polo norte, em z = +P), 5 = −Y (polo sul, em z = −P), com {@code P = S + G}. Em todas, {@code eU × eixo = eV} (a
 * orientação da esfera) e u cresce para o leste, v para o norte; nas faces polares u/v continuam o cinturão no meio da aresta
 * que as une ao plano da face 0.
 */
public final class CubeGeometry implements PlanetGeometry {
    /** Cada travessia deixa o destino a pelo menos esta distância (blocos) da aresta, para não voltar no tick seguinte. */
    public static final double MIN_INSET = 0.5;

    /** Limite do |α| na extensão (rad): longe disto a tangente explode; as células do plano ficam bem aquém. */
    private static final double MAX_ANGLE = 1.45;
    private static final double QUARTER_PI = Math.PI / 4.0;

    private static final double[][] AXIS = {
        {1, 0, 0}, {0, 0, 1}, {-1, 0, 0}, {0, 0, -1}, {0, 1, 0}, {0, -1, 0}};
    private static final double[][] EAST = {
        {0, 0, 1}, {-1, 0, 0}, {0, 0, -1}, {1, 0, 0}, {0, 0, 1}, {0, 0, 1}};
    private static final double[][] NORTH = {
        {0, 1, 0}, {0, 1, 0}, {0, 1, 0}, {0, 1, 0}, {-1, 0, 0}, {1, 0, 0}};
    /** Centro de cada face na grade do plano, em passos P: {i, j} → (i·P, j·P). */
    private static final int[][] GRID = {{0, 0}, {1, 0}, {2, 0}, {-1, 0}, {0, 1}, {0, -1}};

    private final int faceSize;
    private final int ghostHalf;
    private final double radius;
    private final double half;
    private final double pitch;
    private final double[] centerX = new double[6];
    private final double[] centerZ = new double[6];

    /** Cubo com face de {@code faceSize} blocos e zona fantasma de {@code ghostHalf} blocos de cada lado. */
    public CubeGeometry(int faceSize, int ghostHalf) {
        if (faceSize <= 0 || faceSize % 16 != 0) {
            throw new IllegalArgumentException("o lado da face deve ser múltiplo positivo de 16: " + faceSize);
        }
        if (ghostHalf <= 0 || ghostHalf % 16 != 0) {
            throw new IllegalArgumentException("a zona fantasma deve ser múltiplo positivo de 16: " + ghostHalf);
        }
        this.faceSize = faceSize;
        this.ghostHalf = ghostHalf;
        this.radius = 2.0 * faceSize / Math.PI;
        this.half = faceSize / 2.0;
        this.pitch = faceSize + 2.0 * ghostHalf;
        for (int f = 0; f < 6; f++) {
            centerX[f] = GRID[f][0] * pitch;
            centerZ[f] = GRID[f][1] * pitch;
        }
        if ((half + ghostHalf) / radius >= MAX_ANGLE) {
            throw new IllegalArgumentException("zona fantasma grande demais para o raio: " + ghostHalf);
        }
    }

    /** Metade da lacuna de um lado S: S/8 limitado a [1.024, 8.192] e arredondado para baixo a múltiplo de 16. */
    public static int ghostHalfFor(int faceSize) {
        int gh = Math.max(1_024, Math.min(8_192, faceSize / 8));
        return gh / 16 * 16;
    }

    /** Cubo do corpo de circunferência {@code circumference}, que precisa ser múltiplo de 64 (S = C/4 alinha a chunks). */
    public static CubeGeometry ofCircumference(int circumference) {
        if (circumference <= 0 || circumference % 64 != 0) {
            throw new IllegalArgumentException("a circunferência de um cubo deve ser múltiplo positivo de 64: " + circumference);
        }
        int s = circumference / 4;
        return new CubeGeometry(s, ghostHalfFor(s));
    }

    public int faceSize() {
        return faceSize;
    }

    public int ghostHalf() {
        return ghostHalf;
    }

    /** Lacuna entre faces vizinhas no plano (G = 2·Gh). */
    public int gap() {
        return 2 * ghostHalf;
    }

    /** Passo entre centros de faces vizinhas na grade do plano (P = S + G). */
    public int pitch() {
        return faceSize + gap();
    }

    public double centerX(int face) {
        return centerX[face];
    }

    public double centerZ(int face) {
        return centerZ[face];
    }

    /** Largura do plano (de borda a borda das células das faces, sem a folga final): 3P + S. */
    public long planeWidth() {
        return 3L * pitch() + faceSize;
    }

    /** Altura do plano: 2P + S. */
    public long planeHeight() {
        return 2L * pitch() + faceSize;
    }

    @Override
    public double radius() {
        return radius;
    }

    @Override
    public int faceCount() {
        return 6;
    }

    @Override
    public int faceOf(double x, double z) {
        int best = 0;
        double bestDistance = Double.MAX_VALUE;
        for (int f = 0; f < 6; f++) {
            double d = Math.max(Math.abs(x - centerX[f]), Math.abs(z - centerZ[f]));
            if (d < bestDistance) {
                bestDistance = d;
                best = f;
            }
        }
        return best;
    }

    /** Direção da face {@code f} para os ângulos (α, β): out = p/|p|, e devolve |p| (para a derivada). */
    private static double direction(int f, double alpha, double beta, double[] out) {
        double ta = Math.tan(alpha);
        double tb = Math.tan(beta);
        double[] a = AXIS[f];
        double[] e = EAST[f];
        double[] n = NORTH[f];
        double px = a[0] + ta * e[0] + tb * n[0];
        double py = a[1] + ta * e[1] + tb * n[1];
        double pz = a[2] + ta * e[2] + tb * n[2];
        double norm = Math.sqrt(px * px + py * py + pz * pz);
        out[0] = px / norm;
        out[1] = py / norm;
        out[2] = pz / norm;
        return norm;
    }

    private static double clampAngle(double angle) {
        return Math.max(-MAX_ANGLE, Math.min(MAX_ANGLE, angle));
    }

    @Override
    public void toDirection(double x, double z, double[] out) {
        int f = faceOf(x, z);
        direction(f, clampAngle((x - centerX[f]) / radius), clampAngle((z - centerZ[f]) / radius), out);
    }

    /** Direção do ponto da face dada (zona fantasma incluída). */
    public void toDirectionOnFace(int face, double x, double z, double[] out) {
        direction(face, clampAngle((x - centerX[face]) / radius), clampAngle((z - centerZ[face]) / radius), out);
    }

    /** A face de uma direção: a de maior componente no eixo; empate: a de menor índice. */
    public static int faceOfDirection(double dx, double dy, double dz) {
        int best = 0;
        double bestDot = -2.0;
        for (int f = 0; f < 6; f++) {
            double[] a = AXIS[f];
            double dot = dx * a[0] + dy * a[1] + dz * a[2];
            // empate exato nas arestas e nos cantos: vale a de menor índice (não troca por ruído de 1 ulp)
            if (dot > bestDot + 1.0e-12) {
                bestDot = dot;
                best = f;
            }
        }
        return best;
    }

    @Override
    public void fromDirection(double dx, double dy, double dz, double[] out) {
        int f = faceOfDirection(dx, dy, dz);
        double[] a = AXIS[f];
        double[] e = EAST[f];
        double[] n = NORTH[f];
        double along = dx * a[0] + dy * a[1] + dz * a[2];
        out[0] = f;
        out[1] = centerX[f] + radius * Math.atan2(dx * e[0] + dy * e[1] + dz * e[2], along);
        out[2] = centerZ[f] + radius * Math.atan2(dx * n[0] + dy * n[1] + dz * n[2], along);
    }

    @Override
    public void projectOnFace(int face, double dx, double dy, double dz, double[] out) {
        double[] a = AXIS[face];
        double[] e = EAST[face];
        double[] n = NORTH[face];
        double along = dx * a[0] + dy * a[1] + dz * a[2];
        double u = dx * e[0] + dy * e[1] + dz * e[2];
        double v = dx * n[0] + dy * n[1] + dz * n[2];
        out[0] = centerX[face] + radius * Math.atan2(u, along);
        out[1] = centerZ[face] + radius * Math.atan2(v, along);
    }

    @Override
    public void jacobian(double x, double z, double[] out) {
        int f = faceOf(x, z);
        jacobianOnFace(f, x, z, out);
    }

    /** O Jacobiano da carta de uma face dada (inclusive na extensão além da aresta). */
    public void jacobianOnFace(int f, double x, double z, double[] out) {
        double alpha = clampAngle((x - centerX[f]) / radius);
        double beta = clampAngle((z - centerZ[f]) / radius);
        double[] p = new double[3];
        double norm = direction(f, alpha, beta, p);
        double secA = 1.0 / Math.cos(alpha);
        double secB = 1.0 / Math.cos(beta);
        double[] e = EAST[f];
        double[] n = NORTH[f];
        // dq/dα = sec²α · eU; dp = (dq − p (p·dq)) / |q|
        double sa = secA * secA;
        double sb = secB * secB;
        double dotA = sa * (p[0] * e[0] + p[1] * e[1] + p[2] * e[2]);
        double dotB = sb * (p[0] * n[0] + p[1] * n[1] + p[2] * n[2]);
        for (int i = 0; i < 3; i++) {
            out[i] = (sa * e[i] - p[i] * dotA) / (norm * radius);
            out[3 + i] = (sb * n[i] - p[i] * dotB) / (norm * radius);
        }
    }

    @Override
    public void frame(double x, double z, double[] out) {
        frameOnFace(faceOf(x, z), x, z, out);
    }

    /** O quadro local da carta de uma face dada (inclusive na extensão além da aresta). */
    public void frameOnFace(int f, double x, double z, double[] out) {
        double[] j = new double[6];
        jacobianOnFace(f, x, z, j);
        double[] p = new double[3];
        toDirectionOnFace(f, x, z, p);
        // M = JᵀJ (2x2 simétrica); Q = J · M^(−1/2) (fatoração polar)
        double m11 = j[0] * j[0] + j[1] * j[1] + j[2] * j[2];
        double m22 = j[3] * j[3] + j[4] * j[4] + j[5] * j[5];
        double m12 = j[0] * j[3] + j[1] * j[4] + j[2] * j[5];
        double s = Math.sqrt(m11 * m22 - m12 * m12);
        double t = Math.sqrt(m11 + m22 + 2.0 * s);
        // N = M^(1/2) = (M + s·I) / t e N⁻¹ = adj(N) / det(N)
        double n11 = (m11 + s) / t;
        double n22 = (m22 + s) / t;
        double n12 = m12 / t;
        double det = n11 * n22 - n12 * n12;
        double i11 = n22 / det;
        double i22 = n11 / det;
        double i12 = -n12 / det;
        for (int i = 0; i < 3; i++) {
            out[i] = j[i] * i11 + j[3 + i] * i12;
            out[3 + i] = p[i];
            out[6 + i] = j[i] * i12 + j[3 + i] * i22;
        }
    }

    @Override
    public void normalize(double x, double z, double[] out) {
        double[] dir = new double[3];
        toDirection(x, z, dir);
        double[] result = new double[3];
        fromDirection(dir[0], dir[1], dir[2], result);
        out[0] = result[1];
        out[1] = result[2];
    }

    @Override
    public double edgeDistance(double x, double z) {
        int f = faceOf(x, z);
        return half - Math.max(Math.abs(x - centerX[f]), Math.abs(z - centerZ[f]));
    }

    @Override
    public boolean isGhost(double x, double z) {
        return edgeDistance(x, z) < 0.0;
    }

    @Override
    public Crossing crossing(double x, double z) {
        int from = faceOf(x, z);
        if (Math.max(Math.abs(x - centerX[from]), Math.abs(z - centerZ[from])) <= half) {
            return null;
        }
        double[] dir = new double[3];
        toDirectionOnFace(from, x, z, dir);
        int to = faceOfDirection(dir[0], dir[1], dir[2]);
        if (to == from) {
            return null;
        }
        // histerese: pelo menos MIN_INSET para dentro, para o ponto não voltar pela mesma aresta no tick seguinte
        return transition(from, to, x, z, MIN_INSET);
    }

    /**
     * Passa um ponto da carta da face {@code from} (inclusive além da aresta) para a carta da face vizinha {@code to}, mantendo a
     * direção da esfera e girando o plano pelo quadro. Com {@code inset > 0} o destino é empurrado para ao menos essa distância
     * da aresta (a travessia do jogo); com 0 é a mudança de carta exata (usada nos testes de ida e volta).
     */
    public Crossing transition(int from, int to, double x, double z, double inset) {
        double[] dir = new double[3];
        toDirectionOnFace(from, x, z, dir);
        double[] plane = new double[2];
        projectOnFace(to, dir[0], dir[1], dir[2], plane);
        double u = plane[0] - centerX[to];
        double v = plane[1] - centerZ[to];
        if (inset > 0.0) {
            double limit = half - inset;
            u = Math.max(-limit, Math.min(limit, u));
            v = Math.max(-limit, Math.min(limit, v));
        }
        double nx = centerX[to] + u;
        double nz = centerZ[to] + v;
        double[] a = new double[9];
        double[] b = new double[9];
        frameOnFace(from, x, z, a);
        frameOnFace(to, nx, nz, b);
        // M = Q_Bᵀ Q_A restrita ao plano tangente: componentes de leste/norte de A nos eixos leste/norte de B
        double m00 = dot(b, 0, a, 0);
        double m01 = dot(b, 0, a, 6);
        double m10 = dot(b, 6, a, 0);
        double m11 = dot(b, 6, a, 6);
        return new Crossing(from, to, nx, nz, m00, m01, m10, m11);
    }

    private static double dot(double[] p, int i, double[] q, int j) {
        return p[i] * q[j] + p[i + 1] * q[j + 1] + p[i + 2] * q[j + 2];
    }

    /**
     * Destinos (no plano da face vizinha) das arestas a menos de {@code distance} blocos do ponto: onde o jogador cairá ao
     * atravessar cada uma. Serve à pré-carga de chunks. Perto de um canto entram os dois lados e o ponto do canto (que pode
     * cair numa terceira face). Os pontos de teste ficam 1 bloco além da aresta, ao longo do próprio lado.
     */
    public java.util.List<double[]> crossingTargets(double x, double z, double distance) {
        int f = faceOf(x, z);
        double u = x - centerX[f];
        double v = z - centerZ[f];
        java.util.List<double[]> targets = new java.util.ArrayList<>(3);
        boolean nearU = half - Math.abs(u) < distance;
        boolean nearV = half - Math.abs(v) < distance;
        double beyond = half + 1.0;
        double alongU = Math.max(-half, Math.min(half, u));
        double alongV = Math.max(-half, Math.min(half, v));
        if (nearU) {
            addTarget(targets, f, Math.copySign(beyond, u), alongV);
        }
        if (nearV) {
            addTarget(targets, f, alongU, Math.copySign(beyond, v));
        }
        if (nearU && nearV) {
            addTarget(targets, f, Math.copySign(beyond, u), Math.copySign(beyond, v));
        }
        return targets;
    }

    private void addTarget(java.util.List<double[]> targets, int f, double u, double v) {
        Crossing c = crossing(centerX[f] + u, centerZ[f] + v);
        if (c != null) {
            targets.add(new double[] {c.x(), c.z()});
        }
    }

    /** Eixo (corpo-fixo) que sai do centro da face. */
    public static double[] axisOf(int face) {
        return AXIS[face].clone();
    }
}
