package com.spacehorizons.rocket.wreck;

import java.util.ArrayList;
import java.util.List;

/**
 * A regra da batida (D7 de docs/PLANO_NAVES.md, decidida em 26/11/2026), sem Minecraft: até {@link #LOOSE_LIMIT} pilhas os itens ficam
 * soltos no chão, como sempre; acima disso TODAS as pilhas vão para caixas de destroços de {@link #BOX_SLOTS} espaços. Cada pilha entra em um
 * lugar só (solta ou em uma caixa): nada se perde nem se duplica.
 *
 * <p>Por que 64: os blocos iguais já saem juntos em pilhas cheias, então um foguete comum gera poucas dezenas de pilhas e continua como antes;
 * 64 entidades de item não pesam no servidor. Passar disso pede milhares de blocos (64 pilhas cheias são 4.096) ou dezenas de tipos, que é a
 * nave grande.
 */
public final class WreckRule {
    /** Com até esta quantidade de pilhas nada muda: tudo cai solto. */
    public static final int LOOSE_LIMIT = 64;
    /** Espaços de uma caixa de destroços (o baú duplo do vanilla). */
    public static final int BOX_SLOTS = 54;

    private WreckRule() {
    }

    /** O destino de cada pilha: soltas ou o conteúdo de cada caixa, na ordem de entrada. */
    public record Plan<T>(List<T> loose, List<List<T>> boxes) {
    }

    public static <T> Plan<T> split(List<T> stacks) {
        if (stacks.size() <= LOOSE_LIMIT) {
            return new Plan<>(List.copyOf(stacks), List.of());
        }
        List<List<T>> boxes = new ArrayList<>();
        for (int from = 0; from < stacks.size(); from += BOX_SLOTS) {
            boxes.add(List.copyOf(stacks.subList(from, Math.min(stacks.size(), from + BOX_SLOTS))));
        }
        return new Plan<>(List.of(), List.copyOf(boxes));
    }
}
