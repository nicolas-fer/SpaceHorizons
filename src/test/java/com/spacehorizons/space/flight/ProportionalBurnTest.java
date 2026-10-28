package com.spacehorizons.space.flight;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ProportionalBurnTest {
    private static final double K = ProportionalBurn.FOLGA_TICKS;
    private static final double STOP = ProportionalBurn.STOP_DV;

    /** Roda a queima tick a tick (o acelerador cheio dá {@code accel}; o Δv tirado num tick é o do acelerador). Devolve os ticks gastos. */
    private static int simulate(double dv0, double accel, double[] lastDv) {
        double dv = dv0;
        int ticks = 0;
        while (dv > STOP && ticks < 100_000) {
            double t = ProportionalBurn.throttle(dv, accel, K);
            double applied = ProportionalBurn.appliedDv(accel, t);
            assertTrue(applied <= dv + 1e-12, "passou do alvo: tirou " + applied + " de " + dv);
            dv -= applied;
            ticks++;
        }
        lastDv[0] = dv;
        return ticks;
    }

    @Test
    void throttleIsZeroWithoutDeltaVOrWithoutThrust() {
        assertEquals(0.0, ProportionalBurn.throttle(0.0, 0.1, K), 0.0);
        assertEquals(0.0, ProportionalBurn.throttle(-3.0, 0.1, K), 0.0);
        assertEquals(0.0, ProportionalBurn.throttle(5.0, 0.0, K), 0.0);
        assertEquals(0.0, ProportionalBurn.throttle(5.0, Double.NaN, K), 0.0);
    }

    @Test
    void throttleIsFullWhileDeltaVDoesNotFitTheFolgaAndFallsLinearlyAfter() {
        double accel = 0.2;
        assertEquals(1.0, ProportionalBurn.throttle(10.0, accel, K), 0.0);
        assertEquals(1.0, ProportionalBurn.throttle(50.0, accel, K), 0.0);
        // Δv que cabe em metade da folga: acelerador 0,5
        assertEquals(0.5, ProportionalBurn.throttle(accel * K / 2.0, accel, K), 1e-12);
    }

    @Test
    void burnNeverTakesMoreDeltaVThanIsLeft() {
        double[] left = new double[1];
        for (double dv0 : new double[] {0.5, 3.0, 14.9, 31.0, 80.0}) {
            for (double accel : new double[] {0.01, 0.1, 0.5, 2.0}) {
                simulate(dv0, accel, left);
                assertTrue(left[0] <= STOP, "não convergiu: dv0 " + dv0 + ", a " + accel + ", sobrou " + left[0]);
            }
        }
    }

    @Test
    void remainingDeltaVShrinksByTheFractionOneOverFolgaOnceTheThrottleIsProportional() {
        double accel = 0.2;
        double dv = 1.0; // cabe na folga (cheia 2,0): a partir daqui o acelerador cai
        for (int i = 0; i < 40; i++) {
            double before = dv;
            double t = ProportionalBurn.throttle(dv, accel, K);
            dv -= ProportionalBurn.appliedDv(accel, t);
            assertEquals(before * (1.0 - 1.0 / K), dv, 1e-12);
        }
    }

    @Test
    void estimateMatchesTheTickBySimulation() {
        double[] left = new double[1];
        for (double dv0 : new double[] {2.0, 14.9, 31.0}) {
            for (double accel : new double[] {0.05, 0.2}) {
                int ticks = simulate(dv0, accel, left);
                double estimate = ProportionalBurn.ticksEstimate(dv0, accel, K, STOP);
                assertEquals(ticks, estimate, 1.5, "dv0 " + dv0 + ", a " + accel);
            }
        }
        assertEquals(0.0, ProportionalBurn.ticksEstimate(STOP / 2.0, 0.2, K, STOP), 0.0);
        assertEquals(Double.POSITIVE_INFINITY, ProportionalBurn.ticksEstimate(5.0, 0.0, K, STOP), 0.0);
    }

    @Test
    void stillConvergesWhenThrustFallsAsTheTankEmpties() {
        // a aceleração cai 30% no meio da queima (a massa de combustível sai): o corte continua sem passar do alvo
        double dv = 20.0;
        double accel = 0.2;
        int ticks = 0;
        while (dv > STOP && ticks < 10_000) {
            if (ticks == 50) {
                accel *= 0.7;
            }
            double t = ProportionalBurn.throttle(dv, accel, K);
            double applied = ProportionalBurn.appliedDv(accel, t);
            assertTrue(applied <= dv + 1e-12);
            dv -= applied;
            ticks++;
        }
        assertTrue(dv <= STOP);
        assertTrue(ticks < 400, "demorou " + ticks + " ticks");
    }
}
