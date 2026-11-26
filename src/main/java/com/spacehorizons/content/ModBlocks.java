package com.spacehorizons.content;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Function;
import java.util.function.UnaryOperator;

import com.spacehorizons.SpaceHorizons;
import com.spacehorizons.rocket.ChargedEngineBlock;
import com.spacehorizons.rocket.EngineType;
import com.spacehorizons.rocket.LaunchPadBlock;
import com.spacehorizons.rocket.RocketCockpitBlock;
import com.spacehorizons.rocket.RocketEngineBlock;
import com.spacehorizons.moonbase.machine.MachineKind;
import com.spacehorizons.moonbase.machine.MoonBlock;
import com.spacehorizons.rocket.RocketFuelTankBlock;
import com.spacehorizons.rocket.wreck.ShipWreckBlock;
import com.spacehorizons.ship.block.AntigravityGeneratorBlock;
import com.spacehorizons.ship.block.ShipAirlockBlock;
import com.spacehorizons.ship.block.ShipBridgeBlock;
import com.spacehorizons.ship.block.ShipImpulseEngineBlock;
import com.spacehorizons.ship.block.ShipSeatBlock;
import com.spacehorizons.ship.block.ShipWindowBlock;
import com.spacehorizons.space.flight.Propellant;
import com.spacehorizons.story.DataTerminalBlock;
import com.spacehorizons.survival.compressor.OxygenCompressorBlock;
import com.spacehorizons.survival.fuel.RefineryBlock;

import net.minecraft.util.ColorRGBA;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ColoredFallingBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Registro de todos os blocos do mod. Cada bloco registrado por {@link #registerWithItem} ganha o seu BlockItem.
 * As máquinas e peças do foguete com modelo próprio (elements, não cubo cheio) usam noOcclusion(): só tira o
 * culling das faces vizinhas (senão apareceriam buracos atrás das partes recuadas). A forma de colisão continua
 * o cubo cheio padrão.
 */
public final class ModBlocks {
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(SpaceHorizons.MODID);

    /** Bloco de aço: dureza de bloco de ferro; só dropa com picareta de ferro ou melhor (ver tags em data/minecraft/tags/block). */
    public static final DeferredBlock<Block> STEEL_BLOCK = registerWithItem(ContentIds.STEEL_BLOCK,
            props -> props.mapColor(MapColor.METAL).strength(5.0F, 6.0F).sound(SoundType.METAL).requiresCorrectToolForDrops());

    /** Refinaria: precisa de picareta; acende (luz 13) enquanto queima combustível de fornalha. */
    public static final DeferredBlock<RefineryBlock> REFINERY = registerBlockWithItem(ContentIds.REFINERY, RefineryBlock::new,
            props -> props.strength(3.5F).sound(SoundType.METAL).requiresCorrectToolForDrops().noOcclusion()
                    .lightLevel(state -> state.getValue(RefineryBlock.LIT) ? 13 : 0));

    /** Compressor de oxigênio: precisa de picareta; mesma dureza da refinaria. */
    public static final DeferredBlock<OxygenCompressorBlock> OXYGEN_COMPRESSOR = registerBlockWithItem(ContentIds.OXYGEN_COMPRESSOR,
            OxygenCompressorBlock::new, props -> props.strength(3.5F).sound(SoundType.METAL).requiresCorrectToolForDrops().noOcclusion());

    // --- Foguete de blocos (etapa 3a): todas as peças precisam de picareta; ver tags em data/spacehorizons/tags/block ---

    /** Plataforma de lançamento: o foguete se monta sobre ela e a deixa para trás. */
    public static final DeferredBlock<LaunchPadBlock> LAUNCH_PAD = registerBlockWithItem(ContentIds.LAUNCH_PAD, LaunchPadBlock::new,
            props -> props.mapColor(MapColor.COLOR_GRAY).strength(4.0F, 6.0F).sound(SoundType.METAL).requiresCorrectToolForDrops()
                    .noOcclusion());

    /** Cockpit: assento do piloto e ponto de partida da montagem. */
    public static final DeferredBlock<RocketCockpitBlock> ROCKET_COCKPIT = registerBlockWithItem(ContentIds.ROCKET_COCKPIT,
            RocketCockpitBlock::new, props -> props.mapColor(MapColor.METAL).strength(3.5F, 6.0F).sound(SoundType.METAL)
                    .requiresCorrectToolForDrops().noOcclusion());

    /** Motor: sozinho é o 1x1; em cubo 2x2x2 ou 3x3x3 forma um motor maior (o mestre desenha o conjunto, os outros ficam invisíveis). */
    public static final DeferredBlock<RocketEngineBlock> ROCKET_ENGINE = registerBlockWithItem(ContentIds.ROCKET_ENGINE, RocketEngineBlock::new,
            props -> props.mapColor(MapColor.METAL).strength(4.0F, 6.0F).sound(SoundType.METAL).requiresCorrectToolForDrops()
                    .noOcclusion());

    /** Tanque de combustível: block entity com os mB; o BlockItem próprio mostra a carga no tooltip. */
    public static final DeferredBlock<RocketFuelTankBlock> ROCKET_FUEL_TANK = BLOCKS.registerBlock(ContentIds.ROCKET_FUEL_TANK,
            RocketFuelTankBlock::new, props -> props.mapColor(MapColor.METAL).strength(3.0F, 6.0F).sound(SoundType.METAL)
                    .requiresCorrectToolForDrops().noOcclusion());

    public static final DeferredBlock<Block> ROCKET_PARACHUTE = registerWithItem(ContentIds.ROCKET_PARACHUTE,
            props -> props.mapColor(MapColor.COLOR_RED).strength(2.0F, 3.0F).sound(SoundType.WOOL).requiresCorrectToolForDrops()
                    .noOcclusion());

    public static final DeferredBlock<Block> ROCKET_LANDING_LEG = registerWithItem(ContentIds.ROCKET_LANDING_LEG,
            props -> props.mapColor(MapColor.METAL).strength(3.0F, 6.0F).sound(SoundType.METAL).requiresCorrectToolForDrops()
                    .noOcclusion());

    /** Casco de aço: a estrutura do foguete. */
    public static final DeferredBlock<Block> ROCKET_HULL = registerWithItem(ContentIds.ROCKET_HULL,
            props -> props.mapColor(MapColor.METAL).strength(3.0F, 6.0F).sound(SoundType.METAL).requiresCorrectToolForDrops());

    /** Desacoplador: junta de separação entre dois estágios (arte provisória: reaproveita texturas do casco e do tanque). */
    public static final DeferredBlock<Block> ROCKET_DECOUPLER = registerWithItem(ContentIds.ROCKET_DECOUPLER,
            props -> props.mapColor(MapColor.METAL).strength(3.0F, 6.0F).sound(SoundType.METAL).requiresCorrectToolForDrops());

    /** Caixa de destroços: contêiner da batida de nave grande, sem receita (arte provisória: o revestimento de máquina). */
    public static final DeferredBlock<ShipWreckBlock> SHIP_WRECK = registerBlockWithItem(ContentIds.SHIP_WRECK, ShipWreckBlock::new,
            props -> props.mapColor(MapColor.METAL).strength(2.0F, 6.0F).sound(SoundType.METAL).requiresCorrectToolForDrops());

    // --- Naves (fase 1b): blocos especiais da nave de blocos (ver com.spacehorizons.ship) ---

    /** Ponte de comando: o núcleo que define a nave (cubo cheio, frente com a tela). */
    public static final DeferredBlock<ShipBridgeBlock> SHIP_BRIDGE = registerBlockWithItem(ContentIds.SHIP_BRIDGE, ShipBridgeBlock::new,
            props -> props.mapColor(MapColor.METAL).strength(4.0F, 6.0F).sound(SoundType.METAL).requiresCorrectToolForDrops());

    /** Motor de impulso: modelo com partes recuadas (noOcclusion), como o motor do foguete. */
    public static final DeferredBlock<ShipImpulseEngineBlock> SHIP_IMPULSE_ENGINE = registerBlockWithItem(ContentIds.SHIP_IMPULSE_ENGINE,
            ShipImpulseEngineBlock::new, props -> props.mapColor(MapColor.METAL).strength(4.0F, 6.0F).sound(SoundType.METAL)
                    .requiresCorrectToolForDrops().noOcclusion());

    /** Janela: vidro translúcido que não sufoca nem conduz redstone (como o vidro do vanilla). */
    public static final DeferredBlock<ShipWindowBlock> SHIP_WINDOW = registerBlockWithItem(ContentIds.SHIP_WINDOW, ShipWindowBlock::new,
            props -> props.mapColor(MapColor.COLOR_LIGHT_BLUE).strength(1.5F, 3.0F).sound(SoundType.GLASS).noOcclusion()
                    .isValidSpawn((state, level, pos, type) -> false).isRedstoneConductor((state, level, pos) -> false)
                    .isSuffocating((state, level, pos) -> false));

    /** Assento: modelo baixo (a colisão é a do assento, não o cubo cheio). */
    public static final DeferredBlock<ShipSeatBlock> SHIP_SEAT = registerBlockWithItem(ContentIds.SHIP_SEAT, ShipSeatBlock::new,
            props -> props.mapColor(MapColor.METAL).strength(2.5F, 6.0F).sound(SoundType.METAL).requiresCorrectToolForDrops().noOcclusion());

    /** Eclusa: fechada é parede, aberta deixa passar. */
    public static final DeferredBlock<ShipAirlockBlock> SHIP_AIRLOCK = registerBlockWithItem(ContentIds.SHIP_AIRLOCK, ShipAirlockBlock::new,
            props -> props.mapColor(MapColor.METAL).strength(3.5F, 6.0F).sound(SoundType.METAL).requiresCorrectToolForDrops().noOcclusion());

    /** Gerador de antigravidade: cubo cheio com a carga no estado ({@code charged}); acende (luz 7) carregado. */
    public static final DeferredBlock<AntigravityGeneratorBlock> ANTIGRAVITY_GENERATOR = registerBlockWithItem(ContentIds.ANTIGRAVITY_GENERATOR,
            AntigravityGeneratorBlock::new, props -> props.mapColor(MapColor.COLOR_PURPLE).strength(4.0F, 6.0F).sound(SoundType.METAL)
                    .requiresCorrectToolForDrops().lightLevel(state -> state.getValue(AntigravityGeneratorBlock.CHARGED) ? 7 : 0));

    // --- Tier 2 (docs/TIER2_IDS.md; números em docs/PLANO_TIERS.md, "Tier 2: conteúdo"). Materiais de Marte sem worldgen (o planeta vem depois) ---

    /** Regolito marciano: solo solto (pá), como o cascalho; sem toque de seda dá às vezes pó de terras raras. */
    public static final DeferredBlock<Block> MARS_REGOLITH = registerWithItem(ContentIds.MARS_REGOLITH,
            props -> props.mapColor(MapColor.TERRACOTTA_ORANGE).strength(0.7F).sound(SoundType.GRAVEL));

    /** Minério de titânio: picareta de ferro ou melhor, como o minério de ferro do fundo. */
    public static final DeferredBlock<Block> MARS_TITANIUM_ORE = registerWithItem(ContentIds.MARS_TITANIUM_ORE,
            props -> props.mapColor(MapColor.TERRACOTTA_ORANGE).strength(3.5F, 3.0F).sound(SoundType.STONE).requiresCorrectToolForDrops());

    public static final DeferredBlock<Block> TITANIUM_BLOCK = registerWithItem(ContentIds.TITANIUM_BLOCK,
            props -> props.mapColor(MapColor.METAL).strength(6.0F, 7.0F).sound(SoundType.METAL).requiresCorrectToolForDrops());

    /** Tanques do Tier 2: o mesmo bloco do tanque químico (block entity, coluna, textura conectada), com outro combustível. */
    public static final DeferredBlock<RocketFuelTankBlock> HYDROGEN_TANK = BLOCKS.registerBlock(ContentIds.HYDROGEN_TANK,
            props -> new RocketFuelTankBlock(props, Propellant.HYDROGEN), props -> props.mapColor(MapColor.COLOR_LIGHT_BLUE).strength(3.0F, 6.0F)
                    .sound(SoundType.METAL).requiresCorrectToolForDrops().noOcclusion());
    public static final DeferredBlock<RocketFuelTankBlock> XENON_TANK = BLOCKS.registerBlock(ContentIds.XENON_TANK,
            props -> new RocketFuelTankBlock(props, Propellant.XENON), props -> props.mapColor(MapColor.COLOR_PURPLE).strength(3.0F, 6.0F)
                    .sound(SoundType.METAL).requiresCorrectToolForDrops().noOcclusion());

    /** Gerador radioisotópico: cada um alimenta um motor iônico 1x1 (o 2x2x2 pede 6, o 3x3x3 pede 16); brilha de leve. */
    public static final DeferredBlock<Block> RTG_GENERATOR = registerWithItem(ContentIds.RTG_GENERATOR,
            props -> props.mapColor(MapColor.METAL).strength(4.0F, 6.0F).sound(SoundType.METAL).requiresCorrectToolForDrops().noOcclusion()
                    .lightLevel(state -> 4));

    /** Motores do Tier 2: formam 2x2x2 e 3x3x3 como o químico; o nuclear e o de fusão guardam carga (núcleo, hélio-3). */
    public static final DeferredBlock<ChargedEngineBlock> NUCLEAR_ENGINE = registerBlockWithItem(ContentIds.NUCLEAR_ENGINE,
            props -> new ChargedEngineBlock(props, EngineType.NUCLEAR), props -> props.mapColor(MapColor.METAL).strength(5.0F, 8.0F)
                    .sound(SoundType.METAL).requiresCorrectToolForDrops().noOcclusion());
    public static final DeferredBlock<RocketEngineBlock> ION_ENGINE = registerBlockWithItem(ContentIds.ION_ENGINE, RocketEngineBlock::new,
            props -> props.mapColor(MapColor.METAL).strength(4.0F, 6.0F).sound(SoundType.METAL).requiresCorrectToolForDrops().noOcclusion()
                    .lightLevel(state -> 6));
    public static final DeferredBlock<ChargedEngineBlock> FUSION_ENGINE = registerBlockWithItem(ContentIds.FUSION_ENGINE,
            props -> new ChargedEngineBlock(props, EngineType.FUSION), props -> props.mapColor(MapColor.METAL).strength(5.0F, 8.0F)
                    .sound(SoundType.METAL).requiresCorrectToolForDrops().noOcclusion().lightLevel(state -> 8));

    // --- Base lunar (etapa 4 da sobrevivência; docs/PLANO_SOBREVIVENCIA.md, "Etapa 4: o que foi feito/decidido") ---

    /** Minério de gelo lunar: picareta de pedra ou melhor; sem toque de seda dá gelo lunar (item). */
    public static final DeferredBlock<Block> LUNAR_ICE_ORE = registerWithItem(ContentIds.LUNAR_ICE_ORE,
            props -> props.mapColor(MapColor.ICE).strength(3.0F, 3.0F).sound(SoundType.GLASS).requiresCorrectToolForDrops());

    public static final DeferredBlock<MoonBlock> SOLAR_PANEL = registerBlockWithItem(ContentIds.SOLAR_PANEL,
            props -> new MoonBlock(props, MachineKind.SOLAR_PANEL), props -> props.mapColor(MapColor.COLOR_BLUE).strength(2.5F, 3.0F)
                    .sound(SoundType.METAL).requiresCorrectToolForDrops().noOcclusion());
    public static final DeferredBlock<MoonBlock> BATTERY = registerBlockWithItem(ContentIds.BATTERY,
            props -> new MoonBlock(props, MachineKind.BATTERY), props -> props.mapColor(MapColor.METAL).strength(3.0F, 4.0F)
                    .sound(SoundType.METAL).requiresCorrectToolForDrops().noOcclusion());
    public static final DeferredBlock<MoonBlock> POWER_CABLE = registerBlockWithItem(ContentIds.POWER_CABLE,
            props -> new MoonBlock(props, MachineKind.POWER_CABLE), props -> props.mapColor(MapColor.COLOR_ORANGE).strength(1.5F, 3.0F)
                    .sound(SoundType.METAL).requiresCorrectToolForDrops().noOcclusion());
    public static final DeferredBlock<MoonBlock> OXYGEN_GENERATOR = registerBlockWithItem(ContentIds.OXYGEN_GENERATOR,
            props -> new MoonBlock(props, MachineKind.OXYGEN_GENERATOR), props -> props.mapColor(MapColor.METAL).strength(3.5F)
                    .sound(SoundType.METAL).requiresCorrectToolForDrops().noOcclusion().lightLevel(state -> state.getValue(MoonBlock.LIT) ? 8 : 0));
    public static final DeferredBlock<MoonBlock> HELIUM3_EXTRACTOR = registerBlockWithItem(ContentIds.HELIUM3_EXTRACTOR,
            props -> new MoonBlock(props, MachineKind.HELIUM3_EXTRACTOR), props -> props.mapColor(MapColor.METAL).strength(3.5F)
                    .sound(SoundType.METAL).requiresCorrectToolForDrops().noOcclusion().lightLevel(state -> state.getValue(MoonBlock.LIT) ? 10 : 0));
    /** D12 da F5: coletor de hélio-3 da órbita de Júpiter (vai na nave; a regra está em {@code HeliumCollection}). */
    public static final DeferredBlock<MoonBlock> HELIUM3_COLLECTOR = registerBlockWithItem(ContentIds.HELIUM3_COLLECTOR,
            props -> new MoonBlock(props, MachineKind.HELIUM3_COLLECTOR), props -> props.mapColor(MapColor.METAL).strength(3.5F)
                    .sound(SoundType.METAL).requiresCorrectToolForDrops().noOcclusion().lightLevel(state -> state.getValue(MoonBlock.LIT) ? 10 : 0));
    public static final DeferredBlock<MoonBlock> ELECTROLYZER = registerBlockWithItem(ContentIds.ELECTROLYZER,
            props -> new MoonBlock(props, MachineKind.ELECTROLYZER), props -> props.mapColor(MapColor.METAL).strength(3.5F)
                    .sound(SoundType.METAL).requiresCorrectToolForDrops().noOcclusion().lightLevel(state -> state.getValue(MoonBlock.LIT) ? 10 : 0));
    public static final DeferredBlock<MoonBlock> LUNAR_REFINERY = registerBlockWithItem(ContentIds.LUNAR_REFINERY,
            props -> new MoonBlock(props, MachineKind.LUNAR_REFINERY), props -> props.mapColor(MapColor.METAL).strength(3.5F)
                    .sound(SoundType.METAL).requiresCorrectToolForDrops().noOcclusion().lightLevel(state -> state.getValue(MoonBlock.LIT) ? 13 : 0));

    // --- F5 dos planetas distantes (docs/F5_IDS.md): minérios dos corpos externos e o gerador geotérmico ---

    /** Minério de enxofre (Io e Vênus): picareta de pedra ou melhor; sem toque de seda dá enxofre. */
    public static final DeferredBlock<Block> SULFUR_ORE = registerWithItem(ContentIds.SULFUR_ORE,
            props -> props.mapColor(MapColor.COLOR_YELLOW).strength(3.0F, 3.0F).sound(SoundType.STONE).requiresCorrectToolForDrops());
    /** Minério de nióbio (tesserae de Vênus): picareta de ferro ou melhor. */
    public static final DeferredBlock<Block> NIOBIUM_ORE = registerWithItem(ContentIds.NIOBIUM_ORE,
            props -> props.mapColor(MapColor.TERRACOTTA_YELLOW).strength(3.5F, 3.0F).sound(SoundType.STONE).requiresCorrectToolForDrops());
    /** Minério de tório de Mercúrio: picareta de ferro ou melhor. */
    public static final DeferredBlock<Block> MERCURY_THORIUM_ORE = registerWithItem(ContentIds.MERCURY_THORIUM_ORE,
            props -> props.mapColor(MapColor.COLOR_GRAY).strength(3.5F, 3.0F).sound(SoundType.STONE).requiresCorrectToolForDrops());
    /** Depósito de gelo de água (Europa, Ganimedes, Calisto, Ceres): picareta de pedra ou melhor; sem toque de seda dá gelo de água. */
    public static final DeferredBlock<Block> ICE_DEPOSIT = registerWithItem(ContentIds.ICE_DEPOSIT,
            props -> props.mapColor(MapColor.ICE).strength(2.5F, 3.0F).sound(SoundType.GLASS).requiresCorrectToolForDrops());
    /** Depósitos de gelo de água nas rochas de Calisto e de Ceres: o mesmo bloco do gelo, com o fundo da rocha do corpo. */
    public static final DeferredBlock<Block> DARK_GRAY_ROCK_ICE_DEPOSIT = registerWithItem(ContentIds.DARK_GRAY_ROCK_ICE_DEPOSIT,
            props -> props.mapColor(MapColor.DEEPSLATE).strength(3.0F, 3.0F).sound(SoundType.STONE).requiresCorrectToolForDrops());
    public static final DeferredBlock<Block> CARBON_ROCK_ICE_DEPOSIT = registerWithItem(ContentIds.CARBON_ROCK_ICE_DEPOSIT,
            props -> props.mapColor(MapColor.TERRACOTTA_GRAY).strength(3.0F, 3.0F).sound(SoundType.STONE).requiresCorrectToolForDrops());
    /** Gelo de amônia (Ganimedes): sem toque de seda dá amônia. */
    public static final DeferredBlock<Block> AMMONIA_ICE_ORE = registerWithItem(ContentIds.AMMONIA_ICE_ORE,
            props -> props.mapColor(MapColor.COLOR_LIGHT_BLUE).strength(2.5F, 3.0F).sound(SoundType.GLASS).requiresCorrectToolForDrops());
    /** Depósito de sais (Ceres): sem toque de seda dá cristais de sal. */
    public static final DeferredBlock<Block> SALT_DEPOSIT = registerWithItem(ContentIds.SALT_DEPOSIT,
            props -> props.mapColor(MapColor.QUARTZ).strength(2.0F, 3.0F).sound(SoundType.STONE).requiresCorrectToolForDrops());
    /** Gerador geotérmico: produtor de energia como o painel solar (a adjacência leva a energia), mas do calor de dentro. */
    public static final DeferredBlock<MoonBlock> GEOTHERMAL_GENERATOR = registerBlockWithItem(ContentIds.GEOTHERMAL_GENERATOR,
            props -> new MoonBlock(props, MachineKind.GEOTHERMAL_GENERATOR), props -> props.mapColor(MapColor.METAL).strength(3.5F, 4.0F)
                    .sound(SoundType.METAL).requiresCorrectToolForDrops().noOcclusion().lightLevel(state -> state.getValue(MoonBlock.LIT) ? 9 : 0));

    // --- Paleta de rochas e areias dos planetas (docs/PALETA_ROCHAS.md) ---

    /** Rochas por cor ({@code <cor>_rock}): dureza e ferramenta da pedra, dropam a si mesmas. */
    public static final Map<String, DeferredBlock<Block>> PLANET_ROCKS = new LinkedHashMap<>();
    /** Areias por cor ({@code <cor>_sand}): caem com gravidade, como a areia; a poeira da queda tem a cor do bloco. */
    public static final Map<String, DeferredBlock<ColoredFallingBlock>> PLANET_SANDS = new LinkedHashMap<>();

    static {
        for (String color : ContentIds.PLANET_COLORS) {
            PlanetStone stone = PlanetStone.of(color);
            PLANET_ROCKS.put(color, registerWithItem(ContentIds.rock(color),
                    props -> props.mapColor(stone.mapColor()).strength(1.5F, 6.0F).sound(SoundType.STONE).requiresCorrectToolForDrops()));
            PLANET_SANDS.put(color, registerBlockWithItem(ContentIds.sand(color), props -> new ColoredFallingBlock(new ColorRGBA(stone.dust()), props),
                    props -> props.mapColor(stone.mapColor()).strength(0.5F).sound(SoundType.SAND)));
        }
    }

    // --- História (docs/PLANO_SOBREVIVENCIA.md, "Etapa 5: a trama") ---

    /** Terminal de dados da trama: entrega a recompensa uma vez por jogador; picareta e a dureza das máquinas, e o registro volta no item (copy_state). */
    public static final DeferredBlock<DataTerminalBlock> DATA_TERMINAL = registerBlockWithItem(ContentIds.DATA_TERMINAL, DataTerminalBlock::new,
            props -> props.mapColor(MapColor.METAL).strength(3.5F, 6.0F).sound(SoundType.METAL).requiresCorrectToolForDrops().noOcclusion()
                    .lightLevel(state -> 5));

    private ModBlocks() {
    }

    /** Como {@link #registerWithItem}, para blocos com classe própria. */
    private static <B extends Block> DeferredBlock<B> registerBlockWithItem(String name,
            Function<BlockBehaviour.Properties, ? extends B> factory, UnaryOperator<BlockBehaviour.Properties> properties) {
        DeferredBlock<B> block = BLOCKS.registerBlock(name, factory, properties);
        ModItems.ITEMS.registerSimpleBlockItem(block);
        return block;
    }

    /** Registra um bloco simples e o BlockItem de mesmo id (que entra em {@link ModItems}). */
    private static DeferredBlock<Block> registerWithItem(String name, UnaryOperator<BlockBehaviour.Properties> properties) {
        DeferredBlock<Block> block = BLOCKS.registerSimpleBlock(name, properties);
        ModItems.ITEMS.registerSimpleBlockItem(block);
        return block;
    }
}
