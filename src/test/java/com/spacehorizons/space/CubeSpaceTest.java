package com.spacehorizons.space;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

import com.spacehorizons.planet.PlanetDefinition;
import com.spacehorizons.planet.Planets;
import com.spacehorizons.planet.TerrainStyle;
import com.spacehorizons.planet.geometry.Crossing;
import com.spacehorizons.planet.geometry.CubeGeometry;
import com.spacehorizons.planet.geometry.PlanetGeometries;
import com.spacehorizons.space.flight.BodyPhysics;
import com.spacehorizons.space.flight.FlightIntegrator;
import com.spacehorizons.space.flight.FlightState;
import com.spacehorizons.space.flight.FrameBridge;
import com.spacehorizons.space.flight.Orbit;
import com.spacehorizons.space.flight.RocketStats;
import com.spacehorizons.space.flight.V3;
import com.spacehorizons.space.travel.BodyTransfer;

import net.minecraft.resources.Identifier;

/**
 * F3 do cubo-esfera: o espaço e o voo pela {@code PlanetGeometry}. Corpo de teste: {@link SolarSystem#CUBETEST} (S = 4.096, R ≈ 2.608);
 * o gêmeo em cilindro é um planeta de mesma circunferência, gravidade e raio no cilindro de hoje.
 */
class CubeSpaceTest {
    private static final SolarSystem.Body CUBE_BODY = SolarSystem.CUBETEST;
    private static final PlanetDefinition PLANET = Planets.CUBETEST;
    private static final CubeGeometry CUBE = PlanetGeometries.cubeOf(PLANET);
    private static final double HALF = CUBE.faceSize() / 2.0;
    /** Uma cápsula sem motor: só a gravidade age. */
    private static final RocketStats DEAD = RocketStats.of(0, 0, 0, 0, 1, 0, 1.0);

    private static final PlanetDefinition TWIN_PLANET = new PlanetDefinition(Identifier.fromNamespaceAndPath("spacehorizons", "cylindertwin"), 1L,
            PLANET.circumferenceBlocks(), PLANET.seaLevel(), 75.0, PLANET.terrainAmplitude(), TerrainStyle.PARAMETRIC, PLANET.surfaceGravity());
    private static final SolarSystem.Body TWIN = SolarSystem.detached(TWIN_PLANET, 24_000.0);

    /** Pontos de teste: centros e pontos a 1, 50% e 99,9% da meia-face de cada face, e os 8 cantos (na face de menor índice). */
    private static List<double[]> samplePoints() {
        List<double[]> out = new ArrayList<>();
        for (int face = 0; face < 6; face++) {
            for (double fu : new double[] {-0.999, -0.5, 0.0, 0.5, 0.999}) {
                for (double fv : new double[] {-0.999, -0.5, 0.0, 0.5, 0.999}) {
                    out.add(new double[] {CUBE.centerX(face) + fu * HALF, CUBE.centerZ(face) + fv * HALF});
                }
            }
        }
        double[] dir = new double[3];
        double[] plane = new double[3];
        for (int sx = -1; sx <= 1; sx += 2) {
            for (int sy = -1; sy <= 1; sy += 2) {
                for (int sz = -1; sz <= 1; sz += 2) {
                    double n = Math.sqrt(3.0);
                    dir[0] = sx / n;
                    dir[1] = sy / n;
                    dir[2] = sz / n;
                    CUBE.fromDirection(dir[0], dir[1], dir[2], plane);
                    out.add(new double[] {plane[1], plane[2]});
                }
            }
        }
        return out;
    }

    // ------------------------------------------------------------------ SpaceFrame

    @Test
    void bodyFixedRoundTripOnAllFacesAndCorners() {
        double worst = 0;
        for (double[] p : samplePoints()) {
            for (double y : new double[] {-20, 63, 500, 5_000}) {
                double[] fixed = new double[3];
                SpaceFrame.toBodyFixed(CUBE_BODY, p[0], y, p[1], fixed);
                double[] back = new double[3];
                SpaceFrame.fromBodyFixed(CUBE_BODY, fixed[0], fixed[1], fixed[2], back);
                worst = Math.max(worst, Math.abs(back[0] - p[0]) + Math.abs(back[1] - y) + Math.abs(back[2] - p[1]));
            }
        }
        assertTrue(worst < 1e-6, "pior erro de ida e volta = " + worst);
    }

    @Test
    void ghostZonePointsComeBackOnTheCanonicalFace() {
        // um ponto na zona fantasma da face 0 (além da aresta leste) volta como o ponto da face 1, na mesma posição da esfera
        double x = CUBE.centerX(0) + HALF + 300.0;
        double z = CUBE.centerZ(0) + 120.0;
        double[] fixed = new double[3];
        SpaceFrame.toBodyFixed(CUBE_BODY, x, 63.0, z, fixed);
        double[] back = new double[3];
        SpaceFrame.fromBodyFixed(CUBE_BODY, fixed[0], fixed[1], fixed[2], back);
        assertEquals(1, CUBE.faceOf(back[0], back[2]), "o ponto canônico fica na face 1");
        assertTrue(!CUBE.isGhost(back[0], back[2]));
        double[] again = new double[3];
        SpaceFrame.toBodyFixed(CUBE_BODY, back[0], back[1], back[2], again);
        assertEquals(0.0, Math.sqrt(sq(again[0] - fixed[0]) + sq(again[1] - fixed[1]) + sq(again[2] - fixed[2])), 1e-6);
    }

    @Test
    void localBasisIsOrthonormalAndUpIsTheRadialDirection() {
        double worst = 0;
        double[] b = new double[9];
        double[] fixed = new double[3];
        for (double[] p : samplePoints()) {
            SpaceFrame.localBasis(CUBE_BODY, p[0], p[1], b);
            SpaceFrame.toBodyFixed(CUBE_BODY, p[0], PLANET.seaLevel() + 100.0, p[1], fixed);
            double r = Math.sqrt(sq(fixed[0]) + sq(fixed[1]) + sq(fixed[2]));
            worst = Math.max(worst, Math.abs(b[3] - fixed[0] / r) + Math.abs(b[4] - fixed[1] / r) + Math.abs(b[5] - fixed[2] / r));
            worst = Math.max(worst, Math.abs(dot(b, 0, b, 0) - 1) + Math.abs(dot(b, 3, b, 3) - 1) + Math.abs(dot(b, 6, b, 6) - 1));
            worst = Math.max(worst, Math.abs(dot(b, 0, b, 3)) + Math.abs(dot(b, 0, b, 6)) + Math.abs(dot(b, 3, b, 6)));
        }
        assertTrue(worst < 1e-9, "pior desvio = " + worst);
    }

    @Test
    void cylinderBodiesKeepTheirOldMapping() {
        // o cilindro não muda: Terra e Lua dão a mesma conta de antes (lon = x/R, lat = z/R)
        double[] fixed = new double[3];
        SpaceFrame.toBodyFixed(SolarSystem.MOON, 1_234.0, 100.0, -2_345.0, fixed);
        double radius = Planets.MOON.radius();
        double r = radius + (100.0 - Planets.MOON.seaLevel());
        double lon = 1_234.0 / radius;
        double lat = -2_345.0 / radius;
        assertEquals(r * Math.cos(lat) * Math.cos(lon), fixed[0], 0.0);
        assertEquals(r * Math.sin(lat), fixed[1], 0.0);
        assertEquals(r * Math.cos(lat) * Math.sin(lon), fixed[2], 0.0);
    }

    // ------------------------------------------------------------------ sol e luz

    /**
     * "A luz do chão salta ao cruzar a aresta" (pendência da F1): o sol local sai da direção real na esfera. Dos dois lados de cada uma
     * das 12 arestas o componente "cima" é o mesmo, e leste e norte só diferem pelo giro do cruzamento.
     */
    @Test
    void sunDirectionIsContinuousAcrossEveryEdge() {
        double worstUp = 0;
        double worstTangent = 0;
        double worstEffective = 0;
        int crossings = 0;
        double[] a = new double[3];
        double[] b = new double[3];
        for (int face = 0; face < 6; face++) {
            for (int side = 0; side < 4; side++) {
                for (double t : new double[] {-0.95, -0.5, 0.0, 0.5, 0.95}) {
                    double u = side == 0 ? HALF + 2.0 : side == 1 ? -HALF - 2.0 : t * HALF;
                    double v = side == 2 ? HALF + 2.0 : side == 3 ? -HALF - 2.0 : t * HALF;
                    if (side < 2) {
                        v = t * HALF;
                    }
                    double x = CUBE.centerX(face) + u;
                    double z = CUBE.centerZ(face) + v;
                    Crossing c = CUBE.crossing(x, z);
                    if (c == null) {
                        continue;
                    }
                    crossings++;
                    for (double clock = 0; clock < 48_000; clock += 2_111) {
                        // antes do salto: o ponto ainda na zona fantasma da face de origem (a base é a da face de origem); depois: o destino
                        SunModel.localDirection(CUBE_BODY, x, z, clock, a);
                        SunModel.localDirection(CUBE_BODY, c.x(), c.z(), clock, b);
                        worstUp = Math.max(worstUp, Math.abs(a[1] - b[1]));
                        double e0 = SunModel.effectiveClock(CUBE_BODY, x, z, clock);
                        double e1 = SunModel.effectiveClock(CUBE_BODY, c.x(), c.z(), clock);
                        worstEffective = Math.max(worstEffective, Math.abs(e1 - e0));
                        double[] r = new double[2];
                        c.rotate(a[0], a[2], r);
                        worstTangent = Math.max(worstTangent, Math.hypot(r[0] - b[0], r[1] - b[2]));
                    }
                }
            }
        }
        assertTrue(crossings > 40, "cruzamentos testados = " + crossings);
        // o destino fica no máximo MIN_INSET dentro da aresta (0,5 bloco: 0,011° no corpo de teste): o sol local muda no máximo isso
        double tolerance = 2.0 * CubeGeometry.MIN_INSET / PLANET.radius() + 1e-9;
        assertTrue(worstUp < tolerance, "salto do componente cima = " + worstUp + " (limite " + tolerance + ")");
        assertTrue(worstEffective < 10.0, "salto do relógio efetivo da luz = " + worstEffective + " ticks");
        assertTrue(worstTangent < tolerance, "salto dos componentes leste/norte após o giro = " + worstTangent);
    }

    @Test
    void sunDirectionStaysContinuousWalkingAcrossAnEdgeInSmallSteps() {
        // andando 1 bloco por passo através da aresta face 0 → 1, o sol local (sem girar nada) muda só pelo giro da base: sem degrau no "cima"
        double[] prev = new double[3];
        double[] now = new double[3];
        double clock = 6_000;
        double x0 = CUBE.centerX(0) + HALF - 20.0;
        SunModel.localDirection(CUBE_BODY, x0, CUBE.centerZ(0) + 700.0, clock, prev);
        double worstUp = 0;
        double x = x0;
        double z = CUBE.centerZ(0) + 700.0;
        for (int step = 1; step <= 40; step++) {
            x += 1.0;
            Crossing c = CUBE.crossing(x, z);
            if (c != null) {
                x = c.x();
                z = c.z();
            }
            SunModel.localDirection(CUBE_BODY, x, z, clock, now);
            worstUp = Math.max(worstUp, Math.abs(now[1] - prev[1]));
            prev = now.clone();
        }
        assertTrue(worstUp < 2.0 / PLANET.radius(), "maior degrau no componente cima = " + worstUp);
    }

    // ------------------------------------------------------------------ BodyTransfer: chão <-> espaço

    @Test
    void groundToSpaceAndBackOnAllFacesAndCorners() {
        Random rng = new Random(11);
        double worstPosition = 0;
        double worstVelocity = 0;
        double worstLook = 0;
        int n = 0;
        for (double[] p : samplePoints()) {
            for (double clock : new double[] {0.0, 7_777.0, 123_456.0}) {
                double y = 63.0 + 100.0 + rng.nextDouble() * 400.0;
                double vx = rng.nextGaussian() * 3;
                double vy = rng.nextGaussian() * 3;
                double vz = rng.nextGaussian() * 3;
                float yaw = (float) (rng.nextDouble() * 360 - 180);
                float pitch = (float) (rng.nextDouble() * 120 - 60);
                BodyTransfer toSpace = BodyTransfer.toSpace(CUBE_BODY, clock, p[0], y, p[1], vx, vy, vz, yaw, pitch);
                BodyTransfer back = BodyTransfer.fromSpace(CUBE_BODY, clock, toSpace.x(), toSpace.y(), toSpace.z(), toSpace.vx(), toSpace.vy(),
                        toSpace.vz(), toSpace.yRot(), toSpace.xRot());
                worstPosition = Math.max(worstPosition, Math.abs(back.x() - p[0]) + Math.abs(back.y() - y) + Math.abs(back.z() - p[1]));
                worstVelocity = Math.max(worstVelocity, Math.abs(back.vx() - vx) + Math.abs(back.vy() - vy) + Math.abs(back.vz() - vz));
                double dYaw = Math.abs(((back.yRot() - yaw) % 360 + 540) % 360 - 180);
                worstLook = Math.max(worstLook, dYaw + Math.abs(back.xRot() - pitch));
                n++;
            }
        }
        assertTrue(n >= 3 * 158, "casos = " + n);
        assertTrue(worstPosition < 0.01, "posição: pior erro = " + worstPosition);
        assertTrue(worstVelocity < 1e-6, "velocidade: pior erro = " + worstVelocity);
        assertTrue(worstLook < 1e-2, "olhar: pior erro = " + worstLook + " graus");
    }

    // ------------------------------------------------------------------ FrameBridge e o voo

    @Test
    void dimensionRoundTripIsExactOnTheCube() {
        Random rng = new Random(3);
        double worst = 0;
        for (double[] p : samplePoints()) {
            for (int i = 0; i < 6; i++) {
                double clock = rng.nextDouble() * 200_000;
                double rate = new double[] {1.0, 0.0, 2.5}[i % 3];
                FrameBridge.Local l0 = new FrameBridge.Local(p[0], PLANET.seaLevel() + 50 + rng.nextDouble() * 4_000, p[1], rng.nextGaussian() * 2,
                        rng.nextGaussian() * 2, rng.nextGaussian() * 2);
                FlightState state = FrameBridge.fromDimension(CUBE_BODY, clock, rate, l0, 100);
                FrameBridge.Local l1 = FrameBridge.toDimension(CUBE_BODY, clock, rate, state.r(), state.v());
                worst = Math.max(worst, Math.abs(l0.x() - l1.x()) + Math.abs(l0.y() - l1.y()) + Math.abs(l0.z() - l1.z())
                        + Math.abs(l0.vx() - l1.vx()) + Math.abs(l0.vy() - l1.vy()) + Math.abs(l0.vz() - l1.vz()));
            }
        }
        assertTrue(worst < 1e-7, "pior erro = " + worst);
    }

    @Test
    void coordinateVelocityIsTheDerivativeOfThePosition() {
        // com o relógio parado o chão não gira: andar v·dt em I muda (x, z) pelo que coordinateVelocity diz
        Random rng = new Random(5);
        double worst = 0;
        double dt = 1.0e-3;
        for (double[] p : samplePoints()) {
            double altitude = 200 + rng.nextDouble() * 800;
            FrameBridge.Local l0 = new FrameBridge.Local(p[0], PLANET.seaLevel() + altitude, p[1], rng.nextGaussian() * 2,
                    rng.nextGaussian() * 0.5, rng.nextGaussian() * 2);
            FlightState s0 = FrameBridge.fromDimension(CUBE_BODY, 0.0, 0.0, l0, 0);
            FlightState s1 = s0.withRV(s0.r().plus(s0.v().times(dt)), s0.v());
            FrameBridge.Local l1 = FrameBridge.toDimension(CUBE_BODY, 0.0, 0.0, s1.r(), s1.v());
            V3 cv = l0.coordinateVelocity(CUBE_BODY);
            double dx = (l1.x() - l0.x()) / dt;
            double dz = (l1.z() - l0.z()) / dt;
            // perto da aresta o ponto pode ter trocado de face (dt minúsculo, mas o ponto de partida pode estar na aresta)
            if (CUBE.faceOf(l0.x(), l0.z()) != CUBE.faceOf(l1.x(), l1.z())) {
                continue;
            }
            double speed = Math.hypot(l0.vx(), l0.vz()) + 1e-3;
            worst = Math.max(worst, Math.hypot(dx - cv.x(), dz - cv.z()) / speed);
        }
        assertTrue(worst < 5e-3, "pior erro relativo da velocidade das coordenadas = " + worst);
    }

    @Test
    void coordinateVelocityHasNoSingularityAtThePoles() {
        // o polo norte do cubo é o centro da face 4: a velocidade das coordenadas é finita e do tamanho certo (no cilindro, 1/cos φ explode)
        FrameBridge.Local atPole = new FrameBridge.Local(CUBE.centerX(4), PLANET.seaLevel() + 300, CUBE.centerZ(4), 5.0, 0.0, 0.0);
        V3 cv = atPole.coordinateVelocity(CUBE_BODY);
        double r = PLANET.radius() + 300 - PLANET.seaLevel() + PLANET.seaLevel() - PLANET.seaLevel();
        double expected = 5.0 * PLANET.radius() / (PLANET.radius() + 300);
        assertTrue(Double.isFinite(cv.x()) && Double.isFinite(cv.z()));
        assertEquals(expected, Math.hypot(cv.x(), cv.z()), expected * 1e-3, "r=" + r);
    }

    /**
     * "Os elementos orbitais batem com os do cilindro (±0,5%)": o mesmo estado físico (ponto da esfera e velocidade local, a mesma
     * em eixos do corpo) levado ao estado de voo pela ponte do cubo (perto de uma aresta) e pela do cilindro gêmeo dá os mesmos elementos.
     */
    @Test
    void orbitalElementsMatchTheCylinderTwinNearAnEdge() {
        double worst = 0;
        // pontos a 5, 100 e 800 blocos da aresta 0/1, em três alturas da aresta
        for (double fromEdge : new double[] {5.0, 100.0, 800.0}) {
            for (double fv : new double[] {0.0, 0.5, 0.95}) {
                double x = CUBE.centerX(0) + HALF - fromEdge;
                double z = CUBE.centerZ(0) + fv * HALF;
                double altitude = 400.0;
                double[] fixed = new double[3];
                SpaceFrame.toBodyFixed(CUBE_BODY, x, PLANET.seaLevel() + altitude, z, fixed);
                // velocidade orbital circular para o leste do ponto (em eixos do corpo)
                BodyPhysics bp = BodyPhysics.of(CUBE_BODY);
                double speed = bp.circularSpeed(PLANET.radius() + altitude) * 1.02;
                double[] basis = new double[9];
                SpaceFrame.localBasis(CUBE_BODY, x, z, basis);
                double[] vBody = {basis[0] * speed + basis[3] * 0.3, basis[1] * speed + basis[4] * 0.3, basis[2] * speed + basis[5] * 0.3};
                Orbit cube = orbitOf(CUBE_BODY, x, PLANET.seaLevel() + altitude, z, vBody);
                // o mesmo ponto e a mesma velocidade no cilindro gêmeo
                double[] twinPlane = new double[3];
                double norm = Math.sqrt(sq(fixed[0]) + sq(fixed[1]) + sq(fixed[2]));
                PlanetGeometries.of(TWIN_PLANET).fromDirection(fixed[0] / norm, fixed[1] / norm, fixed[2] / norm, twinPlane);
                Orbit twin = orbitOf(TWIN, twinPlane[1], PLANET.seaLevel() + altitude, twinPlane[2], vBody);
                worst = Math.max(worst, Math.abs(cube.a() / twin.a() - 1) + Math.abs(cube.e() - twin.e()) + Math.abs(cube.periapsis() / twin.periapsis() - 1)
                        + Math.abs(cube.apoapsis() / twin.apoapsis() - 1));
                // a inclinação não entra: o polo de referência de cada corpo está em outro referencial (H no cubo, E no gêmeo)
            }
        }
        assertTrue(worst < 5e-3, "pior diferença relativa dos elementos = " + worst);
    }

    private static Orbit orbitOf(SolarSystem.Body body, double x, double y, double z, double[] vBodyFixed) {
        // converte o vetor do corpo-fixo ao quadro local da geometria do corpo e volta ao estado de voo pela ponte (o caminho do voo)
        double[] local = new double[3];
        SpaceFrame.bodyToLocal(body, x, z, vBodyFixed[0], vBodyFixed[1], vBodyFixed[2], local);
        double clock = 12_345.0;
        FlightState s = FrameBridge.fromDimension(body, clock, 0.0, new FrameBridge.Local(x, y, z, local[0], local[1], local[2]), 0);
        BodyPhysics bp = BodyPhysics.of(body);
        return Orbit.fromState(bp.mu(), s.r(), s.v(), bp.pole(clock));
    }

    /** Órbita polar (inclinação de 90°) sem erro: passa pelo polo e o ciclo (voo, dimensão, voo) não perde nada. */
    @Test
    void polarOrbitHasNoErrorAtTheCube() {
        BodyPhysics bp = BodyPhysics.of(CUBE_BODY);
        double clock = 4_000.0;
        double altitude = 400.0;
        double r0 = PLANET.radius() + altitude;
        double speed = bp.circularSpeed(r0);
        // sobre o polo norte (centro da face 4), indo para a face 0 (rumo +z do plano da face 4 vira a direção do eixo X do corpo)
        double x = CUBE.centerX(4);
        double z = CUBE.centerZ(4);
        double[] localV = {0.0, 0.0, speed};
        FlightState state = FrameBridge.fromDimension(CUBE_BODY, clock, 0.0, new FrameBridge.Local(x, PLANET.seaLevel() + altitude, z, localV[0], localV[1], localV[2]), 0);
        Orbit start = Orbit.fromState(bp.mu(), state.r(), state.v(), bp.pole(clock));
        assertEquals(Math.PI / 2, start.inclination(), Math.toRadians(0.5), "a inclinação inicial é de 90°");
        assertTrue(start.e() < 1e-6, "órbita circular: e = " + start.e());
        // um período inteiro; a cada passo a ponte tem de fechar (dimensão → estado → dimensão) e a altitude ficar na circular
        RocketStats none = DEAD;
        double period = start.period();
        int steps = (int) Math.round(period);
        double worstRound = 0;
        double worstAltitude = 0;
        double worstInclination = 0;
        int faceChanges = 0;
        int lastFace = -1;
        for (int k = 0; k < steps; k++) {
            state = FlightIntegrator.step(state, com.spacehorizons.space.flight.Control.IDLE, none, clock + k);
            FrameBridge.Local l = FrameBridge.toDimension(CUBE_BODY, 0.0, 0.0, state.r(), state.v());
            FlightState again = FrameBridge.fromDimension(CUBE_BODY, 0.0, 0.0, l, 0);
            worstRound = Math.max(worstRound, again.r().distanceTo(state.r()) + again.v().distanceTo(state.v()));
            worstAltitude = Math.max(worstAltitude, Math.abs(state.r().length() - r0));
            int face = CUBE.faceOf(l.x(), l.z());
            if (lastFace >= 0 && face != lastFace) {
                faceChanges++;
            }
            lastFace = face;
            if (k % 50 == 0) {
                Orbit o = Orbit.fromState(bp.mu(), state.r(), state.v(), bp.pole(clock));
                worstInclination = Math.max(worstInclination, Math.abs(o.inclination() - Math.PI / 2));
            }
        }
        assertTrue(faceChanges >= 4, "a órbita polar atravessa as faces: trocas = " + faceChanges);
        assertTrue(worstRound < 1e-6, "pior erro da ponte (estado → dimensão → estado) = " + worstRound);
        assertTrue(worstAltitude < r0 * 1e-4, "a altitude da circular varia no máximo " + worstAltitude);
        assertTrue(worstInclination < Math.toRadians(0.5), "inclinação final: desvio " + Math.toDegrees(worstInclination) + "°");
    }

    /**
     * Descida cruzando uma aresta: sem salto de posição no espaço. O estado de voo é inercial e contínuo; a posição na dimensão salta de
     * face, mas o ponto do espaço que ela representa é o mesmo (menos de 1 tick de velocidade de diferença) em todo o percurso.
     */
    @Test
    void descentAcrossAnEdgeHasNoPositionJumpInSpace() {
        BodyPhysics bp = BodyPhysics.of(CUBE_BODY);
        double clock = 1_000.0;
        double r0 = PLANET.radius() + 2_000.0;
        // uma queda: parte de 2.000 de altitude sobre a face 0 com velocidade horizontal para o leste (a aresta com a face 1)
        double x = CUBE.centerX(0) + HALF - 900.0;
        double z = CUBE.centerZ(0) + 0.5 * HALF;
        FlightState state = FrameBridge.fromDimension(CUBE_BODY, clock, 1.0, new FrameBridge.Local(x, PLANET.seaLevel() + 2_000.0, z, 4.0, 0.0, 0.0), 0);
        double worstJump = 0;
        double maxSpeed = 0;
        int crossings = 0;
        int lastFace = -1;
        double[] fixed = new double[3];
        double[] space = new double[3];
        for (int k = 0; k < 4_000 && state.r().length() > PLANET.radius() + 100.0; k++) {
            double c = clock + k;
            state = FlightIntegrator.step(state, com.spacehorizons.space.flight.Control.IDLE, DEAD, c);
            FrameBridge.Local l = FrameBridge.toDimension(CUBE_BODY, c + 1.0, 1.0, state.r(), state.v());
            int face = CUBE.faceOf(l.x(), l.z());
            if (lastFace >= 0 && face != lastFace) {
                crossings++;
            }
            lastFace = face;
            // o ponto do espaço (E) que a posição da dimensão representa, contra o do estado de voo (I levado a E pela mesma pose)
            SpaceFrame.toBodyFixed(CUBE_BODY, l.x(), l.y(), l.z(), fixed);
            SolarSystem.Pose pose = CUBE_BODY.inertialPoseAt(c + 1.0);
            pose.unrotate(state.r().x(), state.r().y(), state.r().z(), space);
            worstJump = Math.max(worstJump, Math.sqrt(sq(space[0] - fixed[0]) + sq(space[1] - fixed[1]) + sq(space[2] - fixed[2])));
            maxSpeed = Math.max(maxSpeed, state.v().length());
        }
        assertTrue(crossings >= 1, "a queda cruza a aresta: travessias = " + crossings);
        assertTrue(worstJump < 1e-6, "diferença entre a posição da dimensão e a do estado = " + worstJump + " (1 tick de velocidade = " + maxSpeed + ")");
        assertNotNull(bp);
        assertTrue(r0 > 0);
    }

    private static double sq(double v) {
        return v * v;
    }

    private static double dot(double[] a, int i, double[] b, int j) {
        return a[i] * b[j] + a[i + 1] * b[j + 1] + a[i + 2] * b[j + 2];
    }
}
