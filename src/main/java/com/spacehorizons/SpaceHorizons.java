package com.spacehorizons;

import org.slf4j.Logger;

import com.mojang.logging.LogUtils;
import com.spacehorizons.content.Content;
import com.spacehorizons.dh.DhIntegration;
import com.spacehorizons.worldgen.WorldgenSetup;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;

@Mod(SpaceHorizons.MODID)
public class SpaceHorizons {
    public static final String MODID = "spacehorizons";
    public static final Logger LOGGER = LogUtils.getLogger();

    public SpaceHorizons(IEventBus modEventBus, ModContainer modContainer) {
        Content.init(modEventBus);
        WorldgenSetup.init(modEventBus);
        com.spacehorizons.story.StorySetup.init(modEventBus);
        com.spacehorizons.survival.oxygen.OxygenSetup.init(modEventBus);
        // depois do oxigênio: a fonte do traje se registra depois das fontes gratuitas (a ordem é a prioridade)
        // ar da cabine do foguete antes do traje: dentro do foguete os tanques não são gastos
        com.spacehorizons.survival.oxygen.OxygenSources.register(new com.spacehorizons.rocket.RocketCabinOxygen());
        com.spacehorizons.survival.suit.SuitSetup.init(modEventBus);
        com.spacehorizons.ship.eva.EvaSetup.init(modEventBus);
        // DH é opcional: sem ele o mod funciona, só sem LODs
        if (ModList.get().isLoaded("distanthorizons")) {
            DhIntegration.init();
        }
    }
}
