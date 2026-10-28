package com.spacehorizons.space.flight;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import org.junit.jupiter.api.Test;

import com.spacehorizons.space.Heliocentric;
import com.spacehorizons.space.SolarSystem;

/**
 * Hipótese da rodada 2 do plano (F1 dos planetas distantes): a troca Terra ↔ Sol converte a velocidade entre I e H só
 * com a rotação {@code Ry(±θ_T)} e a velocidade da Terra, sem o termo {@code ω × r} da rotação de I. O teste compara a
 * velocidade convertida com a velocidade HELIOCÊNTRICA REAL de um ponto que se move em linha reta em I, obtida por diferença
 * finita das posições em H (central, em t − dt e t + dt).
 */
class SoiTrackerFrameTest {
    /** Relógio de teste (ticks): longe de zero, para que a fase da Terra não seja a trivial. */
    private static final double CLOCK = 100_000.0;
    /** Passo da diferença finita (ticks de relógio). */
    private static final double DT = 0.01;
    /** Tolerância (blocos/tick): o erro da diferença finita é ~1e-7; a hipótese errada dá ~23. */
    private static final double TOL = 1e-3;

    /** Ponto em H de um ponto que está em {@code r0} (I) no relógio {@code t}, e anda {@code v0} por tick em I. */
    private static V3 pointInH(double t, V3 r0, V3 v0) {
        double[] earth = new double[3];
        Heliocentric.earthPosition(t, earth);
        V3 rI = r0.plus(v0.times(t - CLOCK));
        double[] h = new double[3];
        Heliocentric.fromEarthSystem(t, rI.x(), rI.y(), rI.z(), h);
        return V3.of(h).plus(V3.of(earth));
    }

    /** Velocidade heliocêntrica real (diferença central) do ponto no relógio CLOCK. */
    private static V3 realVelocityH(V3 r0, V3 v0) {
        return pointInH(CLOCK + DT, r0, v0).minus(pointInH(CLOCK - DT, r0, v0)).times(1.0 / (2.0 * DT));
    }

    @Test
    void earthToSunVelocityMatchesFiniteDifferenceOnTheEarthBoundary() {
        V3 r0 = new V3(0.0, 0.0, 0.0).plus(new V3(BodyPhysics.of(SolarSystem.EARTH).soiExitRadius() * 1.001, 0.0, 0.0));
        V3 v0 = new V3(30.0, 5.0, -20.0);
        FlightState s = new FlightState(SolarSystem.EARTH, r0, v0, 0.0, 0.0, 0.0);

        FlightState out = SoiTracker.update(s, CLOCK, 1.0);

        assertSame(SolarSystem.SUN, out.body());
        V3 expectedV = realVelocityH(r0, v0);
        V3 expectedR = pointInH(CLOCK, r0, v0);
        assertEquals(expectedR.x(), out.r().x(), 1e-3);
        assertEquals(expectedR.y(), out.r().y(), 1e-3);
        assertEquals(expectedR.z(), out.r().z(), 1e-3);
        assertEquals(expectedV.x(), out.v().x(), TOL, "vx de H");
        assertEquals(expectedV.y(), out.v().y(), TOL, "vy de H");
        assertEquals(expectedV.z(), out.v().z(), TOL, "vz de H");
    }

    @Test
    void sunToEarthVelocityMatchesFiniteDifferenceOnTheEarthEntry() {
        // ponto em H dentro da esfera de entrada da Terra (80%), com a velocidade heliocêntrica real de um ponto
        // que anda (30, 5, −20) em I
        V3 r0 = new V3(BodyPhysics.of(SolarSystem.EARTH).soiRadius() * 0.8, 0.0, 0.0);
        V3 v0 = new V3(30.0, 5.0, -20.0);
        V3 pH = pointInH(CLOCK, r0, v0);
        V3 vH = realVelocityH(r0, v0);
        FlightState s = new FlightState(SolarSystem.SUN, pH, vH, 0.0, 0.0, 0.0);

        FlightState out = SoiTracker.update(s, CLOCK, 1.0);

        assertSame(SolarSystem.EARTH, out.body());
        assertEquals(r0.x(), out.r().x(), 1e-3);
        assertEquals(r0.y(), out.r().y(), 1e-3);
        assertEquals(r0.z(), out.r().z(), 1e-3);
        assertEquals(v0.x(), out.v().x(), TOL, "vx em I");
        assertEquals(v0.y(), out.v().y(), TOL, "vy em I");
        assertEquals(v0.z(), out.v().z(), TOL, "vz em I");
    }
}
