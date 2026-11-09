package com.spacehorizons.client.planetmesh;

import com.spacehorizons.planet.PlanetDefinition;
import com.spacehorizons.planet.Planets;
import com.spacehorizons.planet.geometry.CubeGeometry;
import com.spacehorizons.planet.geometry.PlanetGeometries;
import com.spacehorizons.planet.geometry.PlanetGeometry;

/**
 * Qual ponto do mundo aparece em cada direção da malha orbital (Java puro, sem Minecraft).
 *
 * <h2>O problema: "continentes nadando"</h2>
 * Chunks e a faixa de LOD usam a projeção azimutal equidistante centrada na câmera (CurvatureMath): o terreno em
 * (camX + dx, camZ + dz) aparece a θ = |d| / R do ponto sob a câmera, na direção atan2(dz, dx). Isso é
 * exato perto da câmera, mas o centro da projeção anda junto com ela. Quem olha o planeta inteiro de longe vê o
 * mesmo mapa ser "arrastado" no plano em vez de a esfera girar: o terreno desliza em relação à esfera.
 *
 * Erro medido (script numérico sobre a calota visível, R = 104.304 (655.360 / 2π); deslocamento lateral D da câmera,
 * pior ponto, que fica perto do limbo e perpendicular ao movimento): erro = distância geodésica entre onde o ponto
 * aparece com a câmera em c2 e onde apareceria se a esfera apenas girasse D/R desde c1.
 * <pre>
 *   altitude   raio da calota   D = 500        D = 3.000
 *      600        11.160 bl      1,7 bl (0,02%) 10,5 bl (0,09%)
 *    2.000        20.270 bl      5,7 bl (0,03%) 34 bl (0,17%)
 *    5.000        31.670 bl      14 bl (0,04%)  83 bl (0,26%)
 *   15.000        52.870 bl      38 bl (0,07%)  227 bl (0,43%)
 *   40.000        79.580 bl      83 bl (0,10%)  498 bl (0,63%)
 * </pre>
 * (percentuais do raio da calota). Com a Terra 10x
 * maior o deslizamento a uma mesma altitude caiu uma ordem de grandeza (a distorção azimutal cresce com o quadrado do
 * ângulo da calota, e ele é menor), por isso as altitudes abaixo ficam absolutas (3.000 e 12.000) em vez de crescer
 * com o raio da Terra.
 *
 * <h2>Mitigação</h2>
 * O planeta é definido em lat/lon (equirretangular: lon = x / R, lat = z / R; ver PlanetMath.unitSphere), que é
 * uma esfera FIXA: nela mover a câmera só gira a esfera, nada desliza. Então a malha é uma grade polar na esfera
 * (θ, φ em torno do nadir, o que cobre exatamente a calota visível, sem buracos) e a coordenada do terreno
 * amostrada em cada direção é uma mistura de duas cartas:
 * <ul>
 *   <li>azimutal (mesma dos chunks e da faixa de LOD): x = camX + R·θ·cos φ, z = camZ + R·θ·sin φ;</li>
 *   <li>lat/lon fixa: a direção é girada do referencial da câmera para o do mundo e convertida em (lon, lat).</li>
 * </ul>
 * O peso da carta fixa é {@link #weight}: zero abaixo de {@link #ALTITUDE_START} e perto do nadir (até o alcance
 * da faixa de LOD), então onde há chunks ou faixa a malha é idêntica a eles e perto do chão nada muda; sobe suavemente até 1
 * em {@link #ALTITUDE_FULL} e além do alcance da faixa de LOD + {@link #RAMP_FRACTION}·R.
 *
 * <h2>Trade-off</h2>
 * A carta lat/lon só coincide com a azimutal, em primeira ordem, no equador: em latitude lat0 ela comprime as
 * formas leste-oeste por cos(lat0) em relação ao plano local dos chunks (um bloco de x vale cos(lat) bloco de
 * arco). Fora do alcance da faixa de LOD, em órbita, o mundo aparece como a esfera lat/lon "de verdade" (polos
 * convergindo, continentes fixos), mas perto do nadir o plano local é preservado; a faixa de transição estica
 * de forma contínua (sem dobras) de uma carta para a outra. Abaixo de {@link #ALTITUDE_START} o deslizamento
 * medido na tabela é pequeno e a prioridade é a coerência com a faixa de LOD e os chunks.
 *
 * <h2>No cubo-esfera (F5 do plano do cubo)</h2>
 * A carta fixa deixa de ser lat/lon: é a esfera mesma. A direção do vértice no referencial da câmera (x = +x do plano, y = cima,
 * z = +z do plano) é levada ao corpo-fixo pelo quadro ortonormal Q do nadir ({@link CubeGeometry#frameOnFace}: leste, cima, norte
 * mais perto da grade) e convertida em (face, x, z) por {@link CubeGeometry#fromDirection}. A carta azimutal continua sendo a de
 * chunks e da faixa de LOD, o ponto (camX + arc·cos φ, camZ + arc·sin φ) do PLANO, cujo conteúdo é o que o mundo tem ali (a face da câmera
 * estendida pela zona fantasma e, além dela, a face vizinha). Na faixa de transição as duas cartas se misturam em DIREÇÃO
 * (não em coordenadas do plano, que não existem para a esfera toda numa carta só). O shader recebe o quadro do nadir como
 * três vetores ({@link Chart#shaderFrame}) em vez de seno/cosseno de lat/lon.
 */
public final class PlanetMeshProjection {
    /** Abaixo desta altitude (blocos sobre o nível do mar) a malha é a carta azimutal pura, igual à faixa de LOD e aos chunks. */
    public static final double ALTITUDE_START = 3_000.0;
    /** A partir desta altitude a carta fixa (lat/lon) vale por inteiro fora do alcance da faixa de LOD. */
    public static final double ALTITUDE_FULL = 12_000.0;
    /**
     * Raio de referência das altitudes acima (o planeta de teste). Em outros planetas as altitudes escalam com o
     * raio: o deslizamento relativo depende de altitude/raio, não da altitude absoluta.
     */
    public static final double REFERENCE_RADIUS = Planets.EARTH.radius();
    /** Largura da rampa espacial, em frações do raio do planeta, depois do alcance da faixa de LOD. */
    public static final double RAMP_FRACTION = 0.30;

    private PlanetMeshProjection() {
    }

    /** {@link #ALTITUDE_START} para um planeta de raio {@code radius}. */
    public static double altitudeStart(double radius) {
        return ALTITUDE_START * (radius / REFERENCE_RADIUS);
    }

    /** {@link #ALTITUDE_FULL} para um planeta de raio {@code radius}. */
    public static double altitudeFull(double radius) {
        return ALTITUDE_FULL * (radius / REFERENCE_RADIUS);
    }

    /**
     * Peso (0..1) da carta lat/lon fixa para um vértice a {@code arc} blocos de arco do nadir, com a câmera a
     * {@code altitude} blocos do nível do mar e chunks e faixa de LOD cobrindo até {@code nearRadius} blocos.
     */
    public static double weight(double radius, double altitude, double arc, double nearRadius) {
        double byAltitude = smoothstep(altitudeStart(radius), altitudeFull(radius), altitude);
        if (byAltitude <= 0.0) {
            return 0.0;
        }
        double bySpace = smoothstep(nearRadius, nearRadius + RAMP_FRACTION * radius, arc);
        return byAltitude * bySpace;
    }

    /** Direção unitária no referencial da câmera (x leste, y para cima, z = +Z do mundo) para (θ, φ) em torno do nadir. */
    public static void direction(double theta, double phi, double[] out) {
        double s = Math.sin(theta);
        out[0] = s * Math.cos(phi);
        out[1] = Math.cos(theta);
        out[2] = s * Math.sin(phi);
    }

    /**
     * Ponto do mundo (x, z em blocos, x ainda não normalizado pelo wrap) que a direção (θ, φ) mostra, misturando
     * as duas cartas com o peso {@code w}. Com w = 0 é exatamente a carta azimutal usada por chunks e LODs.
     * Atalho para {@link Chart#of(PlanetDefinition, double, double)}: quem gera uma malha inteira constrói o {@link Chart} uma vez.
     */
    public static void terrainPoint(PlanetDefinition planet, double camX, double camZ,
            double theta, double phi, double w, double[] outXZ) {
        Chart.of(planet, camX, camZ).terrainPoint(theta, phi, w, outXZ);
    }

    /**
     * As cartas de uma malha construída com a câmera em (camX, camZ): o quadro do nadir e as duas projeções (azimutal e fixa).
     * Imutável e thread-safe (os anéis da malha são calculados em paralelo).
     */
    public static final class Chart {
        private final PlanetDefinition planet;
        private final double radius;
        private final double camX;
        private final double camZ;
        private final PlanetGeometry geometry;
        private final CubeGeometry cube;
        /** Face da câmera: a carta azimutal é a dela, estendida além da aresta (zona fantasma e adiante). */
        private final int camFace;
        // cubo: quadro ortonormal do nadir no corpo-fixo (leste, cima, norte)
        private final double[] frame = new double[9];
        // cilindro: latitude do nadir
        private final double sinLat0;
        private final double cosLat0;

        private Chart(PlanetDefinition planet, double camX, double camZ) {
            this.planet = planet;
            this.radius = planet.radius();
            this.camX = camX;
            this.camZ = camZ;
            this.geometry = PlanetGeometries.of(planet);
            this.cube = geometry instanceof CubeGeometry c ? c : null;
            this.camFace = cube != null ? cube.faceOf(camX, camZ) : 0;
            double lat0 = camZ / radius;
            this.sinLat0 = Math.sin(lat0);
            this.cosLat0 = Math.cos(lat0);
            if (cube != null) {
                cube.frameOnFace(camFace, camX, camZ, frame);
            }
        }

        public static Chart of(PlanetDefinition planet, double camX, double camZ) {
            return new Chart(planet, camX, camZ);
        }

        /** A malha é a de um cubo-esfera? */
        public boolean isCube() {
            return cube != null;
        }

        /** Ponto do mundo que a direção (θ, φ) em torno do nadir mostra, com o peso {@code w} da carta fixa. */
        public void terrainPoint(double theta, double phi, double w, double[] outXZ) {
            double arc = radius * theta;
            double ax = camX + arc * Math.cos(phi);
            double az = camZ + arc * Math.sin(phi);
            if (w <= 0.0) {
                outXZ[0] = ax;
                outXZ[1] = az;
                return;
            }
            if (cube != null) {
                cubePoint(theta, phi, w, ax, az, outXZ);
                return;
            }

            double s = Math.sin(theta);
            double dx = s * Math.cos(phi);
            double dy = Math.cos(theta);
            double dz = s * Math.sin(phi);
            // referencial da câmera -> mundo (inversa da rotação que leva o ponto sob a câmera para o topo)
            double ux = dx;
            double uy = dy * sinLat0 + dz * cosLat0;
            double uz = dy * cosLat0 - dz * sinLat0;
            double lat = Math.asin(Math.max(-1.0, Math.min(1.0, uy)));
            double lonRel = Math.atan2(ux, uz);
            double sx = camX + lonRel * radius;
            double sz = lat * radius;
            if (w >= 1.0) {
                outXZ[0] = sx;
                outXZ[1] = sz;
                return;
            }
            // mistura só faz sentido no mesmo "ramo" de longitude: escolhe a cópia de sx (módulo a circunferência) mais perto de ax
            double circumference = planet.circumferenceBlocks();
            sx += circumference * Math.rint((ax - sx) / circumference);
            outXZ[0] = ax + (sx - ax) * w;
            outXZ[1] = az + (sz - az) * w;
        }

        private void cubePoint(double theta, double phi, double w, double ax, double az, double[] outXZ) {
            double[] fixed = new double[3];
            fixedDirection(theta, phi, fixed);
            double[] mixed = fixed;
            if (w < 1.0) {
                double[] azimuthal = new double[3];
                // a carta da face da câmera estendida (contínua além da aresta): não o "vizinho mais próximo" do plano, que além da zona
                // fantasma volta para trás; fora do alcance de chunks e faixa de LOD não há nada com que concordar
                cube.toDirectionOnFace(camFace, ax, az, azimuthal);
                mixed = new double[3];
                for (int i = 0; i < 3; i++) {
                    mixed[i] = azimuthal[i] + (fixed[i] - azimuthal[i]) * w;
                }
                double norm = Math.sqrt(mixed[0] * mixed[0] + mixed[1] * mixed[1] + mixed[2] * mixed[2]);
                if (norm < 1.0e-6) {
                    mixed = fixed;
                } else {
                    mixed[0] /= norm;
                    mixed[1] /= norm;
                    mixed[2] /= norm;
                }
            }
            double[] point = new double[3];
            cube.fromDirection(mixed[0], mixed[1], mixed[2], point);
            outXZ[0] = point[1];
            outXZ[1] = point[2];
        }

        /** Direção no corpo-fixo da carta FIXA (a esfera) para (θ, φ) em torno do nadir. */
        public void fixedDirection(double theta, double phi, double[] out) {
            if (cube != null) {
                double s = Math.sin(theta);
                double dx = s * Math.cos(phi);
                double dy = Math.cos(theta);
                double dz = s * Math.sin(phi);
                for (int i = 0; i < 3; i++) {
                    out[i] = frame[i] * dx + frame[3 + i] * dy + frame[6 + i] * dz;
                }
                return;
            }
            double[] xz = new double[2];
            terrainPoint(theta, phi, 1.0, xz);
            geometry.toDirection(xz[0], xz[1], out);
        }

        /** Direção no corpo-fixo da carta AZIMUTAL (a de chunks e da faixa de LOD) para (θ, φ) em torno do nadir. */
        public void azimuthalDirection(double theta, double phi, double[] out) {
            double arc = radius * theta;
            double ax = camX + arc * Math.cos(phi);
            double az = camZ + arc * Math.sin(phi);
            if (cube != null) {
                cube.toDirectionOnFace(camFace, ax, az, out);
            } else {
                geometry.toDirection(ax, az, out);
            }
        }

        /**
         * Deslizamento (blocos de arco) do vértice (θ, φ): a distância na esfera entre onde a carta azimutal e a fixa põem o
         * terreno dele. É quanto o terreno "nada" quando a malha passa de uma carta à outra.
         */
        public double slip(double theta, double phi) {
            double[] a = new double[3];
            double[] f = new double[3];
            azimuthalDirection(theta, phi, a);
            fixedDirection(theta, phi, f);
            double dot = a[0] * f[0] + a[1] * f[1] + a[2] * f[2];
            double cross = Math.sqrt(Math.max(0.0, 1.0 - dot * dot));
            return radius * Math.atan2(cross, dot);
        }

        /**
         * Quadro do nadir para o shader, três vetores (colunas A, B, C): o shader leva a direção do vértice no referencial da
         * câmera {@code (dx, dy, dz)} à posição FIXA no corpo, {@code R · (dx·A + dy·B + dz·C)}, na ordem (z, y, x) do corpo-fixo
         * que o shader dos corpos usa. out[0..2] = A, out[3..5] = B, out[6..8] = C.
         */
        public void shaderFrame(float[] out) {
            if (cube != null) {
                // leste, cima e norte do Q, na ordem (z, y, x) do corpo-fixo
                for (int k = 0; k < 3; k++) {
                    out[k * 3] = (float) frame[k * 3 + 2];
                    out[k * 3 + 1] = (float) frame[k * 3 + 1];
                    out[k * 3 + 2] = (float) frame[k * 3];
                }
                return;
            }
            double lon0 = camX / radius;
            double sinLon0 = Math.sin(lon0);
            double cosLon0 = Math.cos(lon0);
            // o mesmo que o shader fazia com sen/cos de lat e lon do nadir
            out[0] = (float) cosLon0;
            out[1] = 0.0F;
            out[2] = (float) -sinLon0;
            out[3] = (float) (cosLat0 * sinLon0);
            out[4] = (float) sinLat0;
            out[5] = (float) (cosLat0 * cosLon0);
            out[6] = (float) (-sinLat0 * sinLon0);
            out[7] = (float) cosLat0;
            out[8] = (float) (-sinLat0 * cosLon0);
        }
    }

    private static double smoothstep(double edge0, double edge1, double x) {
        double t = Math.max(0.0, Math.min(1.0, (x - edge0) / (edge1 - edge0)));
        return t * t * (3.0 - 2.0 * t);
    }
}
