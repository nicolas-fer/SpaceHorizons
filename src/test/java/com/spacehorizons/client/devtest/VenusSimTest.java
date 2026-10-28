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
 * A viagem a Vênus rodada sem o jogo (F1, rodada 4): Terra, órbita baixa, janela e injeção, voo interplanetário com correções, esfera de Vênus,
 * captura em órbita. A mesma {@code FlightMachine} e o piloto do autoteste {@code venustrip} ({@link MissionPilot#toPlanet}); sem pouso
 * (é da F2) e sem atmosfera na física de voo.
 */
class VenusSimTest {
    @Test
    void theMissionRocketFliesToVenusAndIsCapturedInOrbit() {
        MissionSim sim = new MissionSim(MissionSim.ROCKET_M, MissionSim.BOX_M, 0.0, line -> System.out.println(line));
        sim.toPlanet(Planner.EARTH_TO_VENUS, Planner.CAPTURE_ALTITUDE, 400).run(900_000);
        String why = sim.crashInfo + " " + sim.events + " fase=" + sim.pilot.phase() + " t=" + sim.tick + "\n"
                + String.join("\n", sim.log.subList(Math.max(0, sim.log.size() - 8), sim.log.size()));
        assertFalse(sim.crashed, why);
        assertEquals(MissionPilot.Phase.DONE, sim.pilot.phase(), why);
        FlightState st = sim.snap.state();
        assertTrue(st != null && st.body() == SolarSystem.VENUS, why);
        Orbit o = Orbit.of(st, sim.clock);
        assertTrue(o.bound(), "a órbita de Vênus é ligada: " + why);
    }
}
