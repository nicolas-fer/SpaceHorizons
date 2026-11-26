package com.spacehorizons.rocket;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;

import com.spacehorizons.rocket.wreck.WreckRule;
import com.spacehorizons.rocket.wreck.WreckSpots;

/** A regra das caixas de destroços (D7) e a escolha das posições, sem Minecraft. */
class WreckRuleTest {
    private static List<Integer> stacks(int count) {
        return IntStream.range(0, count).boxed().toList();
    }

    @Test
    void ateOLimiteTudoFicaSolto() {
        for (int count : new int[] {0, 1, WreckRule.LOOSE_LIMIT}) {
            WreckRule.Plan<Integer> plan = WreckRule.split(stacks(count));
            assertEquals(stacks(count), plan.loose());
            assertTrue(plan.boxes().isEmpty());
        }
    }

    @Test
    void acimaDoLimiteTudoVaiParaCaixasSemPerderNemDuplicar() {
        for (int count : new int[] {WreckRule.LOOSE_LIMIT + 1, 2 * WreckRule.BOX_SLOTS, 2 * WreckRule.BOX_SLOTS + 1, 500}) {
            WreckRule.Plan<Integer> plan = WreckRule.split(stacks(count));
            assertTrue(plan.loose().isEmpty());
            assertEquals((count + WreckRule.BOX_SLOTS - 1) / WreckRule.BOX_SLOTS, plan.boxes().size());
            assertTrue(plan.boxes().stream().allMatch(box -> !box.isEmpty() && box.size() <= WreckRule.BOX_SLOTS));
            assertEquals(stacks(count), plan.boxes().stream().flatMap(List::stream).toList());
        }
    }

    @Test
    void posicoesSaoDistintasPertoDoImpactoENoChao() {
        // chão em y < 10; o ponto da batida está 5 blocos acima
        List<WreckSpots.Spot> spots = WreckSpots.find(0, 15, 0, 20, 12, (x, y, z) -> y >= 10);
        assertEquals(12, spots.size());
        assertEquals(new WreckSpots.Spot(0, 10, 0), spots.getFirst());
        assertEquals(12, new HashSet<>(spots).size());
        assertTrue(spots.stream().allMatch(s -> s.y() >= 10 && Math.abs(s.x()) <= 2 && Math.abs(s.z()) <= 2));
    }

    @Test
    void semChaoNoAlcanceOCentroNaoDesce() {
        List<WreckSpots.Spot> spots = WreckSpots.find(0, 100, 0, 3, 1, (x, y, z) -> true);
        assertEquals(new WreckSpots.Spot(0, 100, 0), spots.getFirst());
    }

    @Test
    void soUsaPosicoesLivresEDevolveMenosQuandoNaoCabe() {
        List<WreckSpots.Spot> livres = List.of(new WreckSpots.Spot(1, 5, 0), new WreckSpots.Spot(0, 5, -2));
        List<WreckSpots.Spot> spots = WreckSpots.find(0, 5, 0, 10, 8, (x, y, z) -> livres.contains(new WreckSpots.Spot(x, y, z)));
        assertEquals(livres, spots);
        assertTrue(WreckSpots.find(0, 5, 0, 10, 3, (x, y, z) -> false).isEmpty());
    }
}
