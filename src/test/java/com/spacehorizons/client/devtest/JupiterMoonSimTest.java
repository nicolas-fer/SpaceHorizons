package com.spacehorizons.client.devtest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Locale;

import org.junit.jupiter.api.Test;

import com.spacehorizons.space.SolarSystem;
import com.spacehorizons.space.flight.BodyPhysics;
import com.spacehorizons.space.flight.FlightState;
import com.spacehorizons.space.flight.Orbit;
import com.spacehorizons.space.flight.Planner;

/**
 * O cruzeiro Júpiter → lua rodado sem o jogo (F3, parte 2): a nave sai de uma órbita circular de 5.000 de altitude de Júpiter, espera a janela do
 * {@link Planner#moonLeg}, injeta, corrige o meio do curso e é capturada na lua. O Δv de saída bate com o plano (Io 32,2; Europa 37,6; Ganimedes
 * 41,4; Calisto 44,4 b/t, ±3). O piloto é o do autoteste {@code jupitermoon} ({@link MissionPilot#toMoon}).
 */
class JupiterMoonSimTest {
    private static final double[] PLAN_DV = {32.2, 37.6, 41.4, 44.4};

    private static void fly(SolarSystem.Body moon, double planDv, double clock0) {
        MissionSim sim = new MissionSim(MissionSim.ROCKET_M, MissionSim.BOX_M, clock0, line -> System.out.println(line));
        sim.toMoonFromJupiterOrbit(Planner.moonLeg(moon), 5_000.0, 3_400.0, 400, clock0);
        sim.run(700_000);
        String why = sim.crashInfo + " " + sim.events + " fase=" + sim.pilot.phase() + " t=" + sim.tick + "\n"
                + String.join("\n", sim.log.subList(Math.max(0, sim.log.size() - 10), sim.log.size()));
        assertFalse(sim.crashed, why);
        assertEquals(MissionPilot.Phase.DONE, sim.pilot.phase(), why);
        FlightState st = sim.snap.state();
        assertTrue(st != null && st.body() == moon, why);
        assertTrue(Orbit.of(st, sim.clock).bound(), "a órbita da lua é ligada: " + why);
        MissionPilot.Report r = sim.pilot.report();
        System.out.println(String.format(Locale.ROOT, "%s: Δv de saída %.3f (plano %.1f), captura %.3f, voo %d ticks, periastro de chegada %.0f, órbita final Ap %.0f Pe %.0f",
                moon.planet().id().getPath(), r.injectionSpentDv(), planDv, r.captureSpentDv(), r.captureTick() - r.injectionTick(), r.entryPeriapsis(),
                r.orbitApoapsis(), r.orbitPeriapsis()));
        assertTrue(Math.abs(r.injectionSpentDv() - planDv) <= 3.0, "Δv de saída " + r.injectionSpentDv() + " contra o plano " + planDv);
        assertTrue(BodyPhysics.of(moon).radius() > 0.0);
    }

    @Test
    void ioFromClock0() {
        fly(SolarSystem.IO, PLAN_DV[0], 0.0);
    }

    @Test
    void europaFromClock0() {
        fly(SolarSystem.EUROPA, PLAN_DV[1], 0.0);
    }

    @Test
    void ganymedeFromClock0() {
        fly(SolarSystem.GANYMEDE, PLAN_DV[2], 0.0);
    }

    @Test
    void callistoFromClock0() {
        fly(SolarSystem.CALLISTO, PLAN_DV[3], 0.0);
    }
}
