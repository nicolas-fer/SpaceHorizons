package com.spacehorizons.rocket;

import java.util.List;

import com.spacehorizons.rocket.stage.StageGraph;
import com.spacehorizons.rocket.stage.StagePlan;
import com.spacehorizons.rocket.stage.StageStats;
import com.spacehorizons.space.flight.FuelLoad;
import com.spacehorizons.space.flight.Propellant;
import com.spacehorizons.space.flight.RocketStats;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StageSeparationTest {
    @Test
    void fuelClampAfterStageSeparationKeepsOnlyActiveStageFuel() {
        RocketStats activeStage = new RocketStats(5.0, 200.0, 100.0, 4000.0, 0.0, 0.0, 1, 1, 0, 0);
        double activeCap = activeStage.capacity().get(Propellant.CHEMICAL);

        FuelLoad overActive = FuelLoad.chemical(activeCap + 1500.0);
        FuelLoad clamped = overActive.clampTo(activeStage.capacity());
        assertEquals(activeCap, clamped.get(Propellant.CHEMICAL), 1.0e-6);

        FuelLoad underActive = FuelLoad.chemical(activeCap * 0.5);
        assertEquals(activeCap * 0.5, underActive.clampTo(activeStage.capacity()).get(Propellant.CHEMICAL), 1.0e-6);
    }

    @Test
    void stagePlanTotalDeltaVMatchesRemainingStagesAfterCut() {
        StageStats bottom = new StageStats(4.0, 6.0, 200.0, 100.0);
        StageStats top = new StageStats(2.0, 3.0, 100.0, 100.0);
        StagePlan twoStage = new StagePlan(List.of(bottom, top));
        StagePlan afterCut = new StagePlan(List.of(top));

        assertTrue(twoStage.totalDeltaV() > afterCut.totalDeltaV());
    }

    @Test
    void stageGraphPartitionsTwoStagesAndRelabelsAfterCut() {
        List<RocketAssembly.Cell> twoStage = List.of(
                new RocketAssembly.Cell(0, 0, 0, RocketBlockKind.ENGINE),
                new RocketAssembly.Cell(0, 1, 0, RocketBlockKind.FUEL_TANK),
                new RocketAssembly.Cell(0, 2, 0, RocketBlockKind.DECOUPLER),
                new RocketAssembly.Cell(0, 3, 0, RocketBlockKind.ENGINE),
                new RocketAssembly.Cell(0, 4, 0, RocketBlockKind.FUEL_TANK),
                new RocketAssembly.Cell(0, 5, 0, RocketBlockKind.COCKPIT));

        StageGraph.Outcome before = StageGraph.partition(twoStage);
        assertTrue(before.ok());
        assertEquals(2, before.layout().count());

        List<RocketAssembly.Cell> remaining = twoStage.subList(3, 6);
        StageGraph.Outcome after = StageGraph.partition(remaining);
        assertTrue(after.ok());
        assertEquals(1, after.layout().count());
    }

    @Test
    void singleReservoirWithCutMatchesStagePlanDeltaVForTwoAndThreeStages() {
        StageStats s0 = new StageStats(4.0, 8.0, 250.0, 40.0);
        StageStats s1 = new StageStats(2.5, 5.0, 150.0, 45.0);
        StageStats s2 = new StageStats(1.2, 2.0, 80.0, 50.0);

        assertReservoirMatchesPlan(new StagePlan(List.of(s0, s1)));
        assertReservoirMatchesPlan(new StagePlan(List.of(s0, s1, s2)));
    }

    private static void assertReservoirMatchesPlan(StagePlan plan) {
        double simulatedDv = 0.0;
        List<StageStats> stages = plan.stages();
        for (int i = 0; i < stages.size(); i++) {
            double dryRemaining = 0.0;
            double fuelRemaining = 0.0;
            for (int k = i; k < stages.size(); k++) {
                dryRemaining += stages.get(k).dryMassT();
                fuelRemaining += stages.get(k).fuelMassT();
            }
            double initialMass = dryRemaining + fuelRemaining;
            double finalMass = initialMass - stages.get(i).fuelMassT();
            simulatedDv += com.spacehorizons.space.flight.Tsiolkovsky.deltaV(
                    stages.get(i).exhaustVelocity(), initialMass, finalMass);
        }
        assertEquals(plan.totalDeltaV(), simulatedDv, 0.5);
    }
}
