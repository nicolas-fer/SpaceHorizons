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
}
