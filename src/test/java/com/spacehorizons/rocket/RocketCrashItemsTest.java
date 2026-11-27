package com.spacehorizons.rocket;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.spacehorizons.rocket.wreck.WreckRule;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;

class RocketCrashItemsTest {
    @Test
    void nbtNuloOuVazioDevolveListaVazia() {
        assertTrue(RocketCrash.readContainerItems(null, null).isEmpty());
        assertTrue(RocketCrash.readContainerItems(new CompoundTag(), null).isEmpty());
    }

    @Test
    void nbtEstranhoIgnoradoSemDerrubar() {
        CompoundTag weird = new CompoundTag();
        weird.put("Items", IntTag.valueOf(12345));

        assertTrue(RocketCrash.readContainerItems(weird, null).isEmpty());
    }

    @Test
    void itensDeConteinerContamParaOLimiteDeCaixas() {
        List<String> stacks = new ArrayList<>();
        for (int i = 0; i < WreckRule.LOOSE_LIMIT; i++) {
            stacks.add("bloco-" + i);
        }
        assertTrue(WreckRule.split(stacks).boxes().isEmpty());

        stacks.add("item-do-bau");
        WreckRule.Plan<String> plan = WreckRule.split(stacks);
        assertTrue(plan.loose().isEmpty());
        assertEquals(2, plan.boxes().size());
        assertEquals(WreckRule.LOOSE_LIMIT + 1, plan.boxes().stream().mapToInt(List::size).sum());
    }
}
