package com.spacehorizons.rocket.stage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.spacehorizons.space.flight.RocketStats;
import java.util.List;
import org.junit.jupiter.api.Test;

class StagePlanTest {
    private static final double EPS = 1e-9;

    @Test
    void singleStageEqualsRocketStats() {
        RocketStats s = RocketStats.of(1, 1, 0, 0, 1, 3, 1.0);
        StagePlan p = StagePlan.single(s);
        assertEquals(1, p.count());
        assertEquals(s.deltaV(s.fuelCapacityMb()), p.deltaV(0), EPS);
        assertEquals(s.deltaV(s.fullLoad()), p.totalDeltaV(), EPS);
        assertEquals(128 * Math.log(5.1 / 1.9), p.totalDeltaV(), EPS);
        assertEquals(s.wetMass(4_000), p.initialMassT(0), EPS);
        assertEquals(s.dryMassT(), p.finalMassT(0), EPS);
        assertEquals(s.twr(4_000, 0.08), p.twr(0, 0.08), EPS);
    }

    @Test
    void singleStageOfALargerRocketEqualsRocketStats() {
        RocketStats s = RocketStats.of(5, 21, 0, 0, 1, 30, 9.0);
        assertEquals(s.deltaV(s.fuelCapacityMb()), StagePlan.single(s).totalDeltaV(), EPS);
    }

    @Test
    void twoStagesChainTsiolkovsky() {
        // E0 (base): 2 t seco + 6 t combustível, empuxo 4, ve 100; E1 (cockpit): 1 t seco + 2 t combustível, empuxo 1, ve 120
        StagePlan p = new StagePlan(List.of(new StageStats(2, 6, 4, 100), new StageStats(1, 2, 1, 120)));
        assertEquals(11.0, p.initialMassT(0), EPS);
        assertEquals(5.0, p.finalMassT(0), EPS);
        assertEquals(3.0, p.initialMassT(1), EPS);
        assertEquals(1.0, p.finalMassT(1), EPS);
        double dv0 = 100 * Math.log(11.0 / 5.0);
        double dv1 = 120 * Math.log(3.0 / 1.0);
        assertEquals(dv0, p.deltaV(0), EPS);
        assertEquals(dv1, p.deltaV(1), EPS);
        assertEquals(dv0 + dv1, p.totalDeltaV(), EPS);
    }

    @Test
    void threeStagesChainTsiolkovsky() {
        StagePlan p = new StagePlan(List.of(new StageStats(3, 9, 6, 90), new StageStats(2, 4, 3, 110), new StageStats(1, 1, 0.5, 130)));
        // massas iniciais: 12+6+2 = 20 (E0), 6+2 = 8 (E1), 2 (E2)
        assertEquals(20.0, p.initialMassT(0), EPS);
        assertEquals(11.0, p.finalMassT(0), EPS);
        assertEquals(8.0, p.initialMassT(1), EPS);
        assertEquals(4.0, p.finalMassT(1), EPS);
        assertEquals(2.0, p.initialMassT(2), EPS);
        assertEquals(1.0, p.finalMassT(2), EPS);
        double expected = 90 * Math.log(20.0 / 11.0) + 110 * Math.log(8.0 / 4.0) + 130 * Math.log(2.0 / 1.0);
        assertEquals(expected, p.totalDeltaV(), EPS);
    }

    @Test
    void twrUsesTheInitialMassOfEachStage() {
        StagePlan p = new StagePlan(List.of(new StageStats(2, 6, 4, 100), new StageStats(1, 2, 1, 120)));
        assertEquals(4.0 / (11.0 * 0.08), p.twr(0, 0.08), EPS);
        assertEquals(1.0 / (3.0 * 0.08), p.twr(1, 0.08), EPS);
        assertEquals(Double.POSITIVE_INFINITY, p.twr(0, 0));
    }

    @Test
    void stageWithoutEngineInTheMiddleHasZeroDeltaVAndNoNaN() {
        StagePlan p = new StagePlan(List.of(new StageStats(2, 6, 4, 100), new StageStats(1, 3, 0, 0), new StageStats(1, 2, 1, 120)));
        assertEquals(0.0, p.deltaV(1), 0.0);
        assertEquals(0.0, p.twr(1, 0.08), 0.0);
        assertEquals(100 * Math.log(15.0 / 9.0), p.deltaV(0), EPS);
        assertEquals(120 * Math.log(3.0), p.deltaV(2), EPS);
        assertFalse(Double.isNaN(p.totalDeltaV()));
        assertEquals(p.deltaV(0) + p.deltaV(2), p.totalDeltaV(), EPS);
    }

    @Test
    void stageWithoutFuelOrWithoutMassHasNoNaN() {
        StagePlan p = new StagePlan(List.of(new StageStats(1, 0, 4, 100), new StageStats(0, 0, 0, 0)));
        assertEquals(0.0, p.deltaV(0), 0.0);
        assertEquals(0.0, p.deltaV(1), 0.0);
        assertEquals(0.0, p.twr(1, 0.08), 0.0);
        assertEquals(0.0, p.totalDeltaV(), 0.0);
    }

    @Test
    void invalidInputsAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> new StagePlan(List.of()));
        assertThrows(IllegalArgumentException.class, () -> new StageStats(-1, 0, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> new StageStats(1, Double.NaN, 0, 0));
        assertThrows(IndexOutOfBoundsException.class, () -> StagePlan.single(RocketStats.of(1, 1, 0, 0, 1, 3, 1.0)).deltaV(1));
    }
}
