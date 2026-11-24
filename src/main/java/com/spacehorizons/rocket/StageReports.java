package com.spacehorizons.rocket;

import java.util.ArrayList;
import java.util.List;

import com.spacehorizons.rocket.stage.StageGraph;
import com.spacehorizons.rocket.stage.StagePlan;
import com.spacehorizons.rocket.stage.StageStats;
import com.spacehorizons.space.flight.RocketStats;

/**
 * Do conjunto de blocos particionado em estágios ({@link StageGraph}) ao {@link StagePlan} da fase E0: cada estágio ganha o seu censo (as
 * estruturas multibloco são as que os blocos DELE formam) e passa pelo mesmo {@link RocketSpecs#statsFor} do foguete inteiro. Sem
 * desacoplador há um estágio só e o plano é o do foguete de hoje ({@link StagePlan#single}), com o mesmo Δv.
 */
public final class StageReports {
    private StageReports() {
    }

    /** O plano dos estágios de {@code cells}; {@code whole} é o censo do conjunto inteiro (usado quando há um estágio só). */
    public static StagePlan planOf(List<RocketAssembly.Cell> cells, StageGraph.Layout layout, RocketCensus whole) {
        if (!layout.multi()) {
            return StagePlan.single(RocketSpecs.statsFor(whole));
        }
        List<List<RocketAssembly.Cell>> perStage = new ArrayList<>();
        for (int s = 0; s < layout.count(); s++) {
            perStage.add(new ArrayList<>());
        }
        for (int i = 0; i < cells.size(); i++) {
            perStage.get(layout.stageOf(i)).add(cells.get(i));
        }
        List<StageStats> stages = new ArrayList<>(layout.count());
        for (List<RocketAssembly.Cell> stageCells : perStage) {
            RocketStats stats = RocketSpecs.statsFor(RocketAssembly.censusOf(stageCells));
            stages.add(StagePlan.single(stats).stages().get(0));
        }
        return new StagePlan(stages);
    }
}
