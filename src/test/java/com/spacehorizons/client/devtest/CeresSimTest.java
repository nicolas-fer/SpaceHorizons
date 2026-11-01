package com.spacehorizons.client.devtest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.spacehorizons.space.SolarSystem;
import com.spacehorizons.space.flight.Planner;

/**
 * A decolagem de Ceres, a órbita e o pouso só no motor, rodados sem o jogo (F4): gravidade 0,029, sem ar. O toque tem de ficar abaixo de 1,0 b/t.
 */
class CeresSimTest {
    @Test
    void theRocketLaunchesFromCeresOrbitsAndLandsGently() {
        MissionSim sim = new MissionSim(MissionSim.ROCKET_M, MissionSim.BOX_M, 0.0, line -> System.out.println(line));
        sim.startOnBody(SolarSystem.CERES, sim.stats.fuelCapacityMb(), 0.0, Planner.landingOnly(SolarSystem.CERES), 400);
        sim.trace = (m, o) -> {
            if (m.tick % 100000 == 1 && m.snap.state() != null) {
                System.out.println("TR t=" + m.tick + " thr=" + o.throttle() + " v=" + m.snap.state().v().length() + " alt=" + m.snap.state().altitude() + " vv=" + m.snap.state().verticalSpeed() + " tPi=" + com.spacehorizons.space.flight.Orbit.of(m.snap.state(), m.clock).timeTo(Math.PI));
            }
        };
        sim.run(200_000);
        String why = sim.crashInfo + " " + sim.events + " fase=" + sim.pilot.phase() + " t=" + sim.tick + "\n"
                + String.join("\n", sim.log.subList(Math.max(0, sim.log.size() - 12), sim.log.size()));
        assertFalse(sim.crashed, why);
        assertEquals(MissionPilot.Phase.DONE, sim.pilot.phase(), why);
        MissionPilot.Landing l = sim.pilot.landing();
        System.out.println("toque: vertical " + l.vertical() + " horizontal " + l.horizontal());
        assertTrue(l.touched() && Math.hypot(l.vertical(), l.horizontal()) < 1.0, why);
    }
}
