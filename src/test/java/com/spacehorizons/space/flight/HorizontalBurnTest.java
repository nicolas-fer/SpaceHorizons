package com.spacehorizons.space.flight;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.spacehorizons.space.SolarSystem;

class HorizontalBurnTest {
    private static final BodyPhysics EARTH = BodyPhysics.of(SolarSystem.EARTH);
    private static final V3 UP = new V3(1, 0, 0);
    private static final V3 EAST = new V3(0, 0, 1);

    /** Resultado de uma queima no apoastro: estado final, ticks, altitude mínima e o motivo da parada. */
    private record Burn(FlightState state, int ticks, double minAltitude, String reason) {
    }

    /**
     * Queima no apoastro de uma órbita de excentricidade {@code e}. Com {@code frozen} a parada e o acelerador saem de {@link CircularBurn}
     * (alvo congelado no começo); sem ele, o alvo é recalculado a cada tick com o apoastro corrente.
     */
    private static Burn burn(double e, double apoAltitude, RocketStats stats, boolean frozen) {
        double ra = EARTH.radius() + apoAltitude;
        double v0 = Math.sqrt(EARTH.mu() * (1.0 - e) / ra);
        FlightState s = new FlightState(SolarSystem.EARTH, UP.times(ra), EAST.times(v0), stats.fuelCapacityMb(), 0);
        Orbit first = Orbit.of(s, 0);
        CircularBurn law = CircularBurn.start(first.apoapsis(), first.periapsis());
        double minAltitude = Double.POSITIVE_INFINITY;
        int ticks = 0;
        String reason = "limite de ticks";
        while (ticks < 20_000 && s.fuelMb() > 0.0) {
            Orbit o = Orbit.of(s, 0);
            double r = s.r().length();
            double throttle;
            if (frozen) {
                if (law.done(o.e(), o.periapsis(), r)) {
                    reason = "lei";
                    break;
                }
                throttle = law.throttle(o.periapsis());
            } else {
                // alvo recalculado com o apoastro corrente (sem congelar): caminho de comparação
                double target = o.apoapsis() * (1.0 - CircularBurn.MARGIN_FRACTION);
                throttle = o.periapsis() >= target ? 0.0
                        : Math.max(CircularBurn.MIN_THROTTLE, Math.min(1.0, (target - o.periapsis()) / (target - first.periapsis())));
            }
            V3 dir = HorizontalBurn.direction(s.r(), s.v(), EARTH.gravityAt(r), stats.acceleration(s.fuelMb(), 1.0));
            s = FlightIntegrator.step(s, Control.thrust(throttle, dir), stats, ticks);
            minAltitude = Math.min(minAltitude, s.altitude());
            ticks++;
        }
        return new Burn(s, ticks, minAltitude, reason);
    }

    @Test
    void burnAtApoapsisClosesTheOrbitWithoutDroppingTheAltitude() {
        RocketStats stats = RocketStats.of(5, 21, 1, 0, 1, 30, 9.0);
        Burn b = burn(0.26, 6_000.0, stats, true);
        Orbit o = Orbit.of(b.state(), 0);
        assertTrue(o.e() < CircularBurn.ECCENTRICITY_DONE, "excentricidade " + o.e() + " em " + b.ticks() + " ticks (" + b.reason() + ")");
        assertTrue(b.minAltitude() > 6_000.0 * 0.98, "a altitude caiu para " + b.minAltitude() + " durante a queima");
    }

    @Test
    void frozenTargetStopsTheEngineWhenTheBurnPassesTheCircularOrbit() {
        // a queima passa do circular (caso do shipascent): a lei para pela excentricidade ou pelo periastro, e não queima sem fim
        RocketStats stats = RocketStats.of(5, 21, 1, 0, 1, 30, 9.0);
        Burn b = burn(0.26, 6_000.0, stats, true);
        assertTrue(b.ticks() < 20_000, "o motor não desligou");
        assertTrue(!"limite de ticks".equals(b.reason()), "a lei não parou a queima");
        Orbit o = Orbit.of(b.state(), 0);
        assertEquals(true, o.bound());
        assertTrue(o.e() < CircularBurn.ECCENTRICITY_DONE + CircularBurn.ECCENTRICITY_RISE, "excentricidade " + o.e());
    }
}
