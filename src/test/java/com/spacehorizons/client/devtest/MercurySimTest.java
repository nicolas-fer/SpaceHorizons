package com.spacehorizons.client.devtest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.spacehorizons.space.SolarSystem;
import com.spacehorizons.space.flight.FlightState;
import com.spacehorizons.space.flight.Orbit;
import com.spacehorizons.space.flight.Planner;

/**
 * A viagem a Mercúrio rodada sem o jogo (F1, rodada 5): como o {@link VenusSimTest}, com a injeção só no fim do arco de queima (ψ de 46° a 54,5°),
 * onde o Δv de captura é o menor (~47 a 65 b/t; no começo do arco passa de 90). Sem pouso (é da F2) e sem atmosfera na física de voo.
 */
class MercurySimTest {
    @Test
    void theMissionRocketFliesToMercuryAndIsCapturedInOrbit() {
        flyFrom(0.0);
    }

    /**
     * Partida que falhava na F1 (a injeção acertava um encontro com Mercúrio uma volta adiante e a correção de meio de curso, sem o limite de
     * 1,6 vez o voo da tabela, não voltava ao encontro certo): com o limite na {@code Planner.correction} chega à órbita. A partida em 60.000
     * segue falhando por outro motivo (a queima finita da correção 1 erra o encontro e a correção 2 já não acha a esfera); pendência no STATUS.md.
     */
    @Test
    void departureClock20000ReachesMercury() {
        flyFrom(20_000.0);
    }

    private static void flyFrom(double clock0) {
        MissionSim sim = new MissionSim(MissionSim.ROCKET_M, MissionSim.BOX_M, clock0, line -> System.out.println(line));
        sim.toPlanet(Planner.EARTH_TO_MERCURY, Planner.CAPTURE_ALTITUDE, 400).burnPsiRange(46.0, 54.5).run(1_200_000);
        String why = sim.crashInfo + " " + sim.events + " fase=" + sim.pilot.phase() + " t=" + sim.tick + "\n"
                + String.join("\n", sim.log.subList(Math.max(0, sim.log.size() - 8), sim.log.size()));
        assertFalse(sim.crashed, why);
        assertEquals(MissionPilot.Phase.DONE, sim.pilot.phase(), why);
        FlightState st = sim.snap.state();
        assertTrue(st != null && st.body() == SolarSystem.MERCURY, why);
        Orbit o = Orbit.of(st, sim.clock);
        assertTrue(o.bound(), "a órbita de Mercúrio é ligada: " + why);
        MissionPilot.Report r = sim.pilot.report();
        assertTrue(r.captureSpentDv() > 0.0 && r.captureSpentDv() < 75.0, "captura no fim do arco custa menos que no começo: " + r.captureSpentDv());
    }
}
