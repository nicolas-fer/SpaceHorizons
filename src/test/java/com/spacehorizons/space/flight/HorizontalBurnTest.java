package com.spacehorizons.space.flight;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.spacehorizons.space.SolarSystem;

class HorizontalBurnTest {
    private static final BodyPhysics EARTH = BodyPhysics.of(SolarSystem.EARTH);
    private static final V3 UP = new V3(1, 0, 0);
    private static final V3 EAST = new V3(0, 0, 1);

    /** Queima no apoastro de uma órbita de excentricidade {@code e}: a direção da lei e o periastro puxado até o apoastro. */
    private static FlightState burn(double e, double apoAltitude, RocketStats stats, double fuelMb, double[] minAltitude, int[] ticksOut) {
        double ra = EARTH.radius() + apoAltitude;
        double v0 = Math.sqrt(EARTH.mu() * (1.0 - e) / ra);
        FlightState s = new FlightState(SolarSystem.EARTH, UP.times(ra), EAST.times(v0), fuelMb, 0);
        minAltitude[0] = Double.POSITIVE_INFINITY;
        int ticks = 0;
        while (ticks < 20_000 && s.fuelMb() > 0.0) {
            Orbit o = Orbit.of(s, 0);
            if (o.e() < ProportionalBurn.ECCENTRICITY_DONE) {
                break;
            }
            double accel = stats.acceleration(s.fuelMb(), 1.0);
            V3 dir = HorizontalBurn.direction(s.r(), s.v(), EARTH.gravityAt(s.r().length()), accel);
            double throttle = ProportionalBurn.periapsisThrottle(o.apoapsis() - o.periapsis(), ProportionalBurn.PERI_SCALE_EARTH);
            s = FlightIntegrator.step(s, Control.thrust(throttle, dir), stats, ticks);
            minAltitude[0] = Math.min(minAltitude[0], s.altitude());
            ticks++;
        }
        ticksOut[0] = ticks;
        return s;
    }

    @Test
    void burnAtApoapsisClosesTheOrbitWithoutDroppingTheAltitude() {
        RocketStats stats = RocketStats.of(5, 21, 1, 0, 1, 30, 9.0);
        double[] minAlt = new double[1];
        int[] ticks = new int[1];
        double apo = 6_000.0;
        FlightState s = burn(0.26, apo, stats, stats.fuelCapacityMb(), minAlt, ticks);
        Orbit o = Orbit.of(s, 0);
        assertTrue(o.e() < ProportionalBurn.ECCENTRICITY_DONE, "excentricidade " + o.e() + " em " + ticks[0] + " ticks");
        assertTrue(minAlt[0] > apo * 0.98, "a altitude caiu para " + minAlt[0] + " durante a queima");
    }
}
