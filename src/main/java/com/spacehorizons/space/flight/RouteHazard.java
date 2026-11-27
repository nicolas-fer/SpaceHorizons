package com.spacehorizons.space.flight;

import com.spacehorizons.space.SolarSystem;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Detecta se uma trajetória interplanetária entra na esfera de influência (SOI) de outro corpo
 * (planeta ou lua) antes de chegar ao destino.
 */
public final class RouteHazard {
    private static final double STEP_TICKS = 500.0;

    public record Hazard(SolarSystem.Body body, double ticksToEntry) {
    }

    private RouteHazard() {
    }

    public static @Nullable Hazard firstHazard(Planner planner, FlightState s, double clock, double horizon) {
        Planner.Arrival dest = planner.arrival(s, clock, horizon);
        double limit = dest != null ? dest.ticksToEntry() : horizon;
        return firstHazard(planner, s, clock, limit, dest != null);
    }

    public static @Nullable Hazard firstHazard(Planner planner, FlightState s, double clock, double limitTicks, boolean hasDestination) {
        if (limitTicks <= 0.0 || Double.isNaN(limitTicks)) {
            return null;
        }
        SolarSystem.Body origin = SolarSystem.EARTH;
        SolarSystem.Body destination = planner.destination();
        double horizon = Math.min(limitTicks, planner.horizon());
        double sunMu = BodyPhysics.of(SolarSystem.SUN).mu();

        double bestTicks = Double.POSITIVE_INFINITY;
        SolarSystem.Body bestBody = null;

        if (s.body() == SolarSystem.SUN) {
            List<SolarSystem.Body> candidates = sunCandidates(origin, destination);
            for (double dt = STEP_TICKS; dt < horizon; dt += STEP_TICKS) {
                V3 pos = Kepler.propagate(sunMu, s.r(), s.v(), dt).r();
                for (SolarSystem.Body b : candidates) {
                    double enter = BodyPhysics.of(b).soiEnterRadius();
                    if (pos.minus(SoiTracker.position(b, clock + dt)).length() < enter) {
                        if (dt < bestTicks) {
                            bestTicks = dt;
                            bestBody = b;
                        }
                    }
                }
                if (bestBody != null) {
                    return new Hazard(bestBody, bestTicks);
                }
            }
            return null;
        }

        Planner.Arrival dest = hasDestination ? null : planner.arrival(s, clock, horizon);
        double effectiveLimit = dest != null ? Math.min(limitTicks, dest.ticksToEntry()) : limitTicks;

        BodyPhysics bp = BodyPhysics.of(s.body());
        Orbit o = Orbit.fromState(bp.mu(), s.r(), s.v(), new V3(0.0, 1.0, 0.0));
        if (o.bound() && o.apoapsis() < bp.soiExitRadius()) {
            return null;
        }

        double exitDt = 0.0;
        Kepler.State exitState = null;
        double exitR = bp.soiExitRadius();
        for (double dt = 100.0; dt <= Math.min(effectiveLimit, 20_000.0); dt += 100.0) {
            Kepler.State k = Kepler.propagate(bp.mu(), s.r(), s.v(), dt);
            if (k.r().length() >= exitR) {
                exitDt = dt;
                exitState = k;
                break;
            }
        }
        if (exitState == null) {
            return null;
        }

        V3 originPos = SoiTracker.position(s.body(), clock + exitDt);
        V3 originVel = SoiTracker.velocity(s.body(), clock + exitDt, 1.0);
        V3 sunR = originPos.plus(exitState.r());
        V3 sunV = originVel.plus(exitState.v());

        List<SolarSystem.Body> candidates = sunCandidates(s.body(), destination);
        for (double dt = STEP_TICKS; exitDt + dt < effectiveLimit; dt += STEP_TICKS) {
            V3 pos = Kepler.propagate(sunMu, sunR, sunV, dt).r();
            for (SolarSystem.Body b : candidates) {
                double enter = BodyPhysics.of(b).soiEnterRadius();
                if (pos.minus(SoiTracker.position(b, clock + exitDt + dt)).length() < enter) {
                    return new Hazard(b, exitDt + dt);
                }
            }
        }
        return null;
    }

    private static List<SolarSystem.Body> sunCandidates(SolarSystem.Body origin, SolarSystem.Body destination) {
        List<SolarSystem.Body> list = new ArrayList<>();
        for (SolarSystem.Body b : SolarSystem.childrenOf(SolarSystem.SUN)) {
            if (b == origin || b == destination) {
                continue;
            }
            list.add(b);
        }
        return list;
    }
}
