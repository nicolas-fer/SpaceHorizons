package com.spacehorizons.space.flight;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.junit.jupiter.api.Test;

import com.spacehorizons.space.Heliocentric;
import com.spacehorizons.space.SolarSystem;

/**
 * A árvore de esferas com Vênus e Mercúrio (F1 dos planetas distantes): dominância por menor r/SOI onde a esfera da Terra e a de
 * Vênus se sobrepõem (D3), histerese entre irmãos e a Lua ainda sob a Terra.
 *
 * <p>A geometria usa a conjunção Terra-Vênus (relógio 67.556, onde a distância entre os centros é ~1.108.000): ao longo do segmento
 * entre os dois centros, a razão r/SOI da Terra cresce e a de Vênus cai.
 */
class SoiTrackerPlanetasTest {
    /**
     * Relógio da segunda conjunção Terra-Vênus (a distância entre os centros é ~1.108.000). Na primeira (67.556) a Lua está do
     * mesmo lado que Vênus e a esfera dela cobre o segmento; aqui a Lua fica fora do segmento.
     */
    private static final double CLOCK = 450_548.0;

    private static final double EARTH_SOI = BodyPhysics.of(SolarSystem.EARTH).soiRadius();
    private static final double VENUS_SOI = BodyPhysics.of(SolarSystem.VENUS).soiRadius();

    private static V3 center(SolarSystem.Body body) {
        double[] out = new double[3];
        body.heliocentricPositionAt(CLOCK, out);
        return V3.of(out);
    }

    /** Ponto em H a {@code d} blocos da Terra, na direção da Terra para Vênus. */
    private static V3 along(double d) {
        V3 earth = center(SolarSystem.EARTH);
        return earth.plus(center(SolarSystem.VENUS).minus(earth).unit().times(d));
    }

    /** Estado de {@code body} no ponto {@code p} (em H), no referencial dele: I para a Terra, H para o sol e os planetas. */
    private static FlightState at(SolarSystem.Body body, V3 p) {
        V3 r;
        if (body == SolarSystem.SUN) {
            r = p;
        } else if (body == SolarSystem.EARTH) {
            r = toI(p);
        } else {
            r = p.minus(center(body));
        }
        return new FlightState(body, r, new V3(0, 0, 0), 1_234, 0.4, 0.5);
    }

    /** Ponto em H para o referencial de I (o da Terra): o mesmo vetor de {@link SoiTracker#dominantAt}. */
    private static V3 toI(V3 p) {
        V3 rel = p.minus(center(SolarSystem.EARTH));
        double[] i = new double[3];
        Heliocentric.toEarthSystem(CLOCK, rel.x(), rel.y(), rel.z(), i);
        return V3.of(i);
    }

    /** Ponto em H de um estado (a posição absoluta, no referencial do sol). */
    private static V3 absolute(FlightState s) {
        if (s.body() == SolarSystem.SUN) {
            return s.r();
        }
        if (s.body() == SolarSystem.EARTH || s.body() == SolarSystem.MOON) {
            // a Lua é relativa à Terra, em I: soma o centro da Lua (em I) antes de ir para H
            V3 inI = s.body() == SolarSystem.MOON ? s.r().plus(SoiTracker.position(SolarSystem.MOON, CLOCK)) : s.r();
            double[] h = new double[3];
            Heliocentric.fromEarthSystem(CLOCK, inI.x(), inI.y(), inI.z(), h);
            return V3.of(h).plus(center(SolarSystem.EARTH));
        }
        return s.r().plus(center(s.body()));
    }

    /**
     * Um passo: o ponto {@code d} do caminho, no referencial do corpo atual, e uma passada do {@link SoiTracker}. Registra a troca
     * ("ORIGEM>DESTINO") e a distância {@code d} em que ela aconteceu. A troca tem de ser exata (a posição absoluta se conserva).
     */
    private static SolarSystem.Body step(SolarSystem.Body body, double d, List<String> log, List<Double> switchAt) {
        FlightState before = at(body, along(d));
        FlightState after = SoiTracker.update(before, CLOCK);
        if (after.body() != body) {
            log.add(name(body) + ">" + name(after.body()));
            switchAt.add(d);
            assertEquals(0.0, absolute(after).distanceTo(absolute(before)), 1e-6, "a troca é exata");
        }
        return after.body();
    }

    private static String name(SolarSystem.Body body) {
        return body.planet().id().getPath().toUpperCase(Locale.ROOT);
    }

    @Test
    void theTwoSpheresReallyOverlap() {
        double distance = center(SolarSystem.VENUS).minus(center(SolarSystem.EARTH)).length();
        assertEquals(1_108_000.0, distance, 1_000.0);
        assertTrue(EARTH_SOI + VENUS_SOI > distance, "as esferas se sobrepõem na conjunção");
    }

    @Test
    void theSunPicksTheSmallerRatioWhereTheSpheresOverlap() {
        // d = 720.000: razão da Terra ~0,86 e de Vênus ~0,70 (Vênus ganha); d = 600.000: ~0,72 e ~0,91 (a Terra ganha)
        assertSame(SolarSystem.VENUS, SoiTracker.update(at(SolarSystem.SUN, along(720_000)), CLOCK).body());
        assertSame(SolarSystem.EARTH, SoiTracker.update(at(SolarSystem.SUN, along(600_000)), CLOCK).body());
        assertSame(SolarSystem.VENUS, SoiTracker.dominantAt(toI(along(720_000)), CLOCK));
        assertSame(SolarSystem.EARTH, SoiTracker.dominantAt(toI(along(600_000)), CLOCK));
    }

    @Test
    void theEarthHandsOverToVenusWhenItsRatioIsAboveVenusByMoreThanFivePercent() {
        // d = 720.000: a razão da Terra (~0,86) passa de 0,95 vezes a de Vênus (~0,70): troca
        FlightState inEarth = at(SolarSystem.EARTH, along(720_000));
        FlightState moved = SoiTracker.update(inEarth, CLOCK);
        assertSame(SolarSystem.VENUS, moved.body());
        assertEquals(0.0, absolute(moved).distanceTo(along(720_000)), 1e-6, "a posição absoluta se conserva");
    }

    @Test
    void aRatioDifferenceBelowFivePercentDoesNotSwitch() {
        // d = 673.160: razão da Terra ~0,807 e de Vênus ~0,783 (só 3% de diferença: dentro da histerese)
        V3 p = along(673_160);
        assertSame(SolarSystem.EARTH, SoiTracker.update(at(SolarSystem.EARTH, p), CLOCK).body());
        assertSame(SolarSystem.VENUS, SoiTracker.update(at(SolarSystem.VENUS, p), CLOCK).body());
    }

    /**
     * Um estado que vai da Terra para dentro de Vênus e volta troca duas vezes no total: uma ida (Terra para Vênus, perto de
     * d = 678.600) e uma volta (Vênus para Terra, perto de d = 652.000). Entre as duas, a faixa de 5% segura cada um no seu corpo.
     */
    @Test
    void goingAndComingBackAcrossTheBoundaryChangesEachWayOnce() {
        List<String> log = new ArrayList<>();
        List<Double> switchAt = new ArrayList<>();
        SolarSystem.Body body = SolarSystem.EARTH;
        for (double d = 600_000; d <= 800_000; d += 1_000) {
            body = step(body, d, log, switchAt);
        }
        for (double d = 800_000; d >= 600_000; d -= 1_000) {
            body = step(body, d, log, switchAt);
        }
        assertEquals(List.of("EARTH>VENUS", "VENUS>EARTH"), log);
        assertTrue(switchAt.get(0) > 670_000 && switchAt.get(0) < 690_000, "ida perto de 678.600: " + switchAt.get(0));
        assertTrue(switchAt.get(1) > 645_000 && switchAt.get(1) < 660_000, "volta perto de 652.000: " + switchAt.get(1));
    }

    /**
     * Um estado da Terra que se propaga até a esfera de Vênus troca de corpo UMA vez (Terra para Vênus), sem o sol aparecer como
     * corpo observado, e a posição absoluta se conserva na troca.
     */
    @Test
    void aStateFromTheEarthToVenusChangesBodyOnce() {
        List<String> log = new ArrayList<>();
        List<Double> switchAt = new ArrayList<>();
        SolarSystem.Body body = SolarSystem.EARTH;
        for (double d = 600_000; d <= 1_100_000; d += 1_000) {
            body = step(body, d, log, switchAt);
            assertTrue(body != SolarSystem.SUN, "o sol não é observado no caminho");
        }
        assertEquals(List.of("EARTH>VENUS"), log);
        assertSame(SolarSystem.VENUS, body);
    }

    @Test
    void mercuryAndVenusHaveTheirOwnSpheresAroundTheSun() {
        assertSame(SolarSystem.MERCURY, SoiTracker.update(at(SolarSystem.SUN, center(SolarSystem.MERCURY)), CLOCK).body());
        assertSame(SolarSystem.VENUS, SoiTracker.update(at(SolarSystem.SUN, center(SolarSystem.VENUS)), CLOCK).body());
    }

    @Test
    void theMoonStaysUnderTheEarth() {
        // sol ⊃ Terra ⊃ Lua: a Lua continua filha da Terra, e a Terra continua filha do sol
        V3 moon = SoiTracker.position(SolarSystem.MOON, CLOCK);
        FlightState inMoon = new FlightState(SolarSystem.EARTH, moon.plus(new V3(0, 0, 1_000)), new V3(0, 0, 0), 0, 0, 0);
        assertSame(SolarSystem.MOON, SoiTracker.update(inMoon, CLOCK).body());
        assertSame(SolarSystem.SUN, SoiTracker.update(new FlightState(SolarSystem.EARTH, new V3(0, 0, 2_000_000),
                new V3(0, 0, 0), 0, 0, 0), CLOCK).body());
    }
}
