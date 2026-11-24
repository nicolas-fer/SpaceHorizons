package com.spacehorizons.rocket.stage;

import com.spacehorizons.space.flight.RocketStats;
import com.spacehorizons.space.flight.Tsiolkovsky;
import java.util.List;

/**
 * Os estágios do foguete em ordem de queima: o índice 0 queima primeiro (a base, descartada primeiro) e o último, {@code N-1}, é o do
 * cockpit. Física pura (docs/PLANO_ESTAGIOS.md, seção 2.2): ao queimar o estágio {@code i}, ainda carregam-se todos os de cima.
 *
 * <ul>
 *   <li>massa inicial de {@code i}: soma (seca + combustível) dos estágios {@code i..N-1};</li>
 *   <li>massa final de {@code i}: a inicial menos o combustível de {@code i} (antes de descartá-lo);</li>
 *   <li>Δv de {@code i}: {@code ve · ln(m_inicial / m_final)}, 0 se o estágio não pode queimar (sem motor, sem combustível), nunca NaN;</li>
 *   <li>TWR de {@code i}: {@code empuxo / (m_inicial · g)}.</li>
 * </ul>
 */
public record StagePlan(List<StageStats> stages) {

    public StagePlan {
        stages = List.copyOf(stages);
        if (stages.isEmpty()) {
            throw new IllegalArgumentException("o foguete precisa de ao menos um estágio");
        }
    }

    /**
     * Foguete de 1 estágio, igual ao de hoje: o Δv de {@link #deltaV(int)} é o de {@link RocketStats#deltaV(com.spacehorizons.space.flight.FuelLoad)}
     * com os tanques cheios. A velocidade de exaustão guardada é a efetiva (para combustíveis misturados, que queimam em fases, ela
     * reproduz o Δv por fases com a mesma fórmula de Tsiolkovsky).
     */
    public static StagePlan single(RocketStats stats) {
        double fuelT = stats.fullLoad().massT();
        double ve = stats.exhaustVelocity();
        if (stats.thrust() > 0.0 && fuelT > 0.0) {
            double dv = stats.deltaV(stats.fullLoad());
            double ln = Math.log(stats.dryMassT() + fuelT) - Math.log(stats.dryMassT());
            if (dv > 0.0 && ln > 0.0) {
                ve = dv / ln;
            }
        }
        return new StagePlan(List.of(new StageStats(stats.dryMassT(), fuelT, stats.thrust(), ve)));
    }

    /** Quantidade de estágios. */
    public int count() {
        return stages.size();
    }

    /** Massa inicial (t) na queima do estágio {@code i}: ele e todos os de cima, cheios. */
    public double initialMassT(int i) {
        check(i);
        double m = 0.0;
        for (int k = i; k < stages.size(); k++) {
            m += stages.get(k).wetMassT();
        }
        return m;
    }

    /** Massa final (t) da queima do estágio {@code i}: a inicial menos o combustível dele, antes do descarte. */
    public double finalMassT(int i) {
        return initialMassT(i) - stages.get(i).fuelMassT();
    }

    /** Δv (blocos/tick) do estágio {@code i}; 0 se ele não pode queimar. */
    public double deltaV(int i) {
        StageStats s = stages.get(checked(i));
        if (!s.canBurn()) {
            return 0.0;
        }
        double dv = Tsiolkovsky.deltaV(s.exhaustVelocity(), initialMassT(i), finalMassT(i));
        return Double.isFinite(dv) && dv > 0.0 ? dv : 0.0;
    }

    /** Relação empuxo/peso a 100% no início da queima do estágio {@code i}, numa gravidade {@code g} (blocos/tick²); infinita se {@code g <= 0}. */
    public double twr(int i, double g) {
        StageStats s = stages.get(checked(i));
        if (!(g > 0.0)) {
            return Double.POSITIVE_INFINITY;
        }
        double m = initialMassT(i);
        return m > 0.0 ? s.thrust() / (m * g) : 0.0;
    }

    /** Δv total (blocos/tick): a soma dos Δv de todos os estágios. */
    public double totalDeltaV() {
        double sum = 0.0;
        for (int i = 0; i < stages.size(); i++) {
            sum += deltaV(i);
        }
        return sum;
    }

    private int checked(int i) {
        check(i);
        return i;
    }

    private void check(int i) {
        if (i < 0 || i >= stages.size()) {
            throw new IndexOutOfBoundsException("estágio " + i + " fora de 0.." + (stages.size() - 1));
        }
    }
}
