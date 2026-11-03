package com.spacehorizons.client.devtest;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import com.spacehorizons.SpaceHorizons;
import com.spacehorizons.content.ModBlocks;
import com.spacehorizons.content.ModItems;
import com.spacehorizons.moonbase.machine.MoonBlockEntity;
import com.spacehorizons.planet.Planets;
import com.spacehorizons.survival.suit.RadiationField;
import com.spacehorizons.survival.suit.SuitHeat;
import com.spacehorizons.survival.suit.SuitSetup;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.BlastingRecipe;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.item.crafting.SmeltingRecipe;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Só em dev: as conferências do autoteste {@code -PshOnly=planetcontent} (o roteiro fica no AutoTest): F5 dos planetas distantes, parte B.
 * Receitas e itens novos (no servidor, pelo gerenciador de receitas de verdade), conquistas de primeiro pouso em cada corpo novo, temperatura e
 * radiação por corpo, o dano de radiação (com o traje espacial, com o traje de radiação, e na órbita de Júpiter), o gerador geotérmico e o
 * rendimento do painel solar longe do sol. A contagem de golpes é do {@link SuitHeatDevtest} (servidor, tick a tick).
 */
final class PlanetContentDevtest {
    private static final String TAG = "[AUTOTEST] PLANETCONTENT ";
    private static int passed;
    private static int failed;
    /** Onde {@link #placeGenerator} pôs o gerador (a bateria fica a +X dele). */
    private static volatile BlockPos placed = BlockPos.ZERO;

    private PlanetContentDevtest() {
    }

    static void check(String name, boolean ok, String detail) {
        if (ok) {
            passed++;
        } else {
            failed++;
        }
        SpaceHorizons.LOGGER.info(TAG + "CHECK {} {}: {}", ok ? "PASSOU" : "FALHOU", name, detail);
    }

    static void summary() {
        SpaceHorizons.LOGGER.info(TAG + "RESUMO: {} verificações passaram, {} falharam", passed, failed);
    }

    private static String f(double v) {
        return String.format(Locale.ROOT, "%.2f", v);
    }

    // ------------------------------------------------------------------ itens e blocos registrados

    /** Todo item e bloco novo está nos registros do jogo, com o nome traduzido no idioma do teste. */
    static void checkRegistry() {
        List<String> items = List.of("sulfur", "raw_niobium", "niobium_ingot", "raw_thorium", "water_ice", "ammonia", "salt_crystals", "radiation_plate",
                "radiation_helmet", "radiation_chestplate", "radiation_leggings", "radiation_boots");
        List<String> blocks = List.of("sulfur_ore", "niobium_ore", "mercury_thorium_ore", "ice_deposit", "dark_gray_rock_ice_deposit", "carbon_rock_ice_deposit", "ammonia_ice_ore", "salt_deposit",
                "geothermal_generator");
        List<String> missing = new ArrayList<>();
        for (String id : items) {
            if (!BuiltInRegistries.ITEM.containsKey(Identifier.fromNamespaceAndPath(SpaceHorizons.MODID, id))) {
                missing.add("item " + id);
            }
        }
        for (String id : blocks) {
            Identifier key = Identifier.fromNamespaceAndPath(SpaceHorizons.MODID, id);
            if (!BuiltInRegistries.BLOCK.containsKey(key) || !BuiltInRegistries.ITEM.containsKey(key)) {
                missing.add("bloco " + id);
            }
        }
        check("itens_e_blocos_registrados", missing.isEmpty(), items.size() + " itens e " + blocks.size() + " blocos; faltando " + missing);
    }

    // ------------------------------------------------------------------ receitas

    private static void craft(ServerLevel level, String name, int width, int height, Item expected, int count, ItemStack... grid) {
        CraftingInput input = CraftingInput.of(width, height, new ArrayList<>(Arrays.asList(grid)));
        var holder = level.getServer().getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level);
        if (holder.isEmpty()) {
            check("receita_" + name, false, "nenhuma receita para a grade");
            return;
        }
        ItemStack result = holder.get().value().assemble(input);
        check("receita_" + name, result.is(expected) && result.getCount() == count,
                result.getCount() + "x " + result.getItem() + " (receita " + holder.get().id().identifier() + "), esperado " + count + "x " + expected);
    }

    private static ItemStack s(Item item) {
        return new ItemStack(item);
    }

    /** As receitas do que a F5 acrescenta, simuladas no servidor com o gerenciador de receitas de verdade. */
    static void checkRecipes(Minecraft mc) {
        MinecraftServer server = mc.getSingleplayerServer();
        if (server == null) {
            return;
        }
        server.submit(() -> {
            ServerLevel level = server.overworld();
            ItemStack e = ItemStack.EMPTY;
            craft(level, "placa_de_radiacao", 2, 2, ModItems.RADIATION_PLATE.get(), 2, s(ModItems.TITANIUM_PLATE.get()), s(ModItems.NIOBIUM_INGOT.get()),
                    s(ModItems.WATER_ICE.get()), e);
            craft(level, "placa_de_radiacao_com_gelo_lunar", 2, 2, ModItems.RADIATION_PLATE.get(), 2, s(ModItems.TITANIUM_PLATE.get()),
                    s(ModItems.NIOBIUM_INGOT.get()), s(ModItems.LUNAR_ICE.get()), e);
            ItemStack plate = s(ModItems.RADIATION_PLATE.get());
            craft(level, "capacete_de_radiacao", 3, 1, ModItems.RADIATION_HELMET.get(), 1, s(ModItems.SPACE_HELMET.get()), plate, plate);
            craft(level, "peitoral_de_radiacao", 3, 2, ModItems.RADIATION_CHESTPLATE.get(), 1, s(ModItems.SPACE_CHESTPLATE.get()), plate, plate, plate, plate, e);
            craft(level, "calcas_de_radiacao", 2, 2, ModItems.RADIATION_LEGGINGS.get(), 1, s(ModItems.SPACE_LEGGINGS.get()), plate, plate, plate);
            craft(level, "botas_de_radiacao", 3, 1, ModItems.RADIATION_BOOTS.get(), 1, s(ModItems.SPACE_BOOTS.get()), plate, plate);
            // o traje térmico segue como estava (provisório): 1 peça do traje + 2 placas de titânio, sem forma
            ItemStack titanium = s(ModItems.TITANIUM_PLATE.get());
            craft(level, "capacete_termico_inalterado", 3, 1, ModItems.THERMAL_HELMET.get(), 1, s(ModItems.SPACE_HELMET.get()), titanium, titanium);
            craft(level, "bobina_com_niobio", 3, 3, ModItems.SUPERCONDUCTOR_COIL.get(), 2, s(ModItems.NIOBIUM_INGOT.get()), s(ModItems.RARE_EARTH_DUST.get()),
                    s(ModItems.NIOBIUM_INGOT.get()), s(ModItems.RARE_EARTH_DUST.get()), titanium, s(ModItems.RARE_EARTH_DUST.get()),
                    s(ModItems.NIOBIUM_INGOT.get()), s(ModItems.RARE_EARTH_DUST.get()), s(ModItems.NIOBIUM_INGOT.get()));
            ItemStack rare = s(ModItems.RARE_EARTH_DUST.get());
            ItemStack thorium = s(ModItems.RAW_THORIUM.get());
            craft(level, "barra_nuclear_com_torio", 3, 3, ModItems.NUCLEAR_FUEL_ROD.get(), 1, rare, titanium, rare, thorium, thorium, thorium, rare, titanium, rare);
            ItemStack p = titanium;
            ItemStack nb = s(ModItems.NIOBIUM_INGOT.get());
            ItemStack st = s(ModItems.STEEL_PLATE.get());
            craft(level, "gerador_geotermico", 3, 3, ModBlocks.GEOTHERMAL_GENERATOR.get().asItem(), 1, p, nb, p, st, s(ModItems.BASIC_CIRCUIT.get()), st, p, st, p);
            craft(level, "polvora_de_enxofre_e_sal", 3, 1, Items.GUNPOWDER, 3, s(ModItems.SULFUR.get()), s(ModItems.SALT_CRYSTALS.get()), s(Items.CHARCOAL));
            craft(level, "farinha_de_osso_de_amonia", 1, 1, Items.BONE_MEAL, 3, s(ModItems.AMMONIA.get()));
            // fundição: nióbio bruto e minério de nióbio, no forno e no alto-forno
            var recipes = server.getRecipeManager();
            for (Item source : new Item[] {ModItems.RAW_NIOBIUM.get(), ModBlocks.NIOBIUM_ORE.get().asItem()}) {
                var furnace = recipes.getRecipeFor(RecipeType.SMELTING, new SingleRecipeInput(s(source)), level);
                var blast = recipes.getRecipeFor(RecipeType.BLASTING, new SingleRecipeInput(s(source)), level);
                String name = BuiltInRegistries.ITEM.getKey(source).getPath();
                check("fundicao_forno_" + name, furnace.isPresent()
                        && ((SmeltingRecipe) furnace.get().value()).assemble(new SingleRecipeInput(s(source))).is(ModItems.NIOBIUM_INGOT.get()), furnace.isPresent() ? "ok" : "sem receita");
                check("fundicao_alto_forno_" + name, blast.isPresent()
                        && ((BlastingRecipe) blast.get().value()).assemble(new SingleRecipeInput(s(source))).is(ModItems.NIOBIUM_INGOT.get()), blast.isPresent() ? "ok" : "sem receita");
            }
        }).join();
    }

    // ------------------------------------------------------------------ o corpo onde o jogador está

    private static ServerPlayer player(Minecraft mc) {
        MinecraftServer server = mc.getSingleplayerServer();
        return server == null || mc.player == null ? null : server.getPlayerList().getPlayer(mc.player.getUUID());
    }

    /** Temperatura do ambiente e nível de radiação onde o jogador está, contra a tabela 3.9 do plano; e a conquista de primeiro pouso. */
    static void checkBody(Minecraft mc, String body, double expectedCelsius, double expectedLevel) {
        ServerPlayer player = player(mc);
        if (player == null) {
            return;
        }
        MinecraftServer server = mc.getSingleplayerServer();
        Object[] seen = server.submit(() -> {
            double celsius = SuitSetup.ambientCelsius(player.level(), player.getX(), player.getZ());
            double level = RadiationField.levelAt(player);
            String planet = Planets.forLevel(player.level()).map(pl -> pl.id().getPath()).orElse("?");
            var holder = server.getAdvancements().get(Identifier.fromNamespaceAndPath(SpaceHorizons.MODID, "landing_" + body));
            boolean done = holder != null && player.getAdvancements().getOrStartProgress(holder).isDone();
            return new Object[] {celsius, level, planet, holder != null, done};
        }).join();
        check(body + "_dimensao", body.equals(seen[2]), "planeta " + seen[2]);
        check(body + "_temperatura", Math.abs((double) seen[0] - expectedCelsius) <= 1.0, f((double) seen[0]) + " °C (esperado " + f(expectedCelsius) + ")");
        check(body + "_radiacao", Math.abs((double) seen[1] - expectedLevel) <= 1.0e-9, "nível " + f((double) seen[1]) + " (esperado " + f(expectedLevel) + ")");
        check(body + "_conquista_de_primeiro_pouso_existe", (boolean) seen[3], "landing_" + body);
        check(body + "_conquista_de_primeiro_pouso_concedida", (boolean) seen[4], "landing_" + body + " concluída: " + seen[4]);
    }

    /** A radiação que sobra ao jogador agora (nível menos blindagem do traje e do abrigo), contra o esperado. */
    static void checkEffective(Minecraft mc, String name, double expected) {
        ServerPlayer player = player(mc);
        if (player == null) {
            return;
        }
        double effective = mc.getSingleplayerServer().submit(() -> SuitSetup.radiationEffective(player)).join();
        check(name + "_radiacao_que_sobra", Math.abs(effective - expected) <= 1.0e-9, f(effective) + " (esperado " + f(expected) + ")");
    }

    /** O dano observado desde o {@code start} do {@link SuitHeatDevtest}: tipo radiação e golpes perto de {@code ticks / interval}. */
    static void checkRadiationHurt(String name, int interval) {
        long ticks = SuitHeatDevtest.ticks();
        int hits = SuitHeatDevtest.hits();
        double expected = (double) ticks / interval;
        check(name + "_dano_de_radiacao", hits > 0 && "spacehorizons_radiation".equals(SuitHeatDevtest.lastType()) && Math.abs(hits - expected) <= 2.0,
                SuitHeatDevtest.report() + "; esperado ~" + f(expected) + " golpes (um a cada " + interval + " ticks)");
    }

    /** Nenhum dano em toda a observação (o traje de radiação blinda), e ela durou ao menos {@code minTicks} ticks do servidor. */
    static void checkNoHurt(String name, long minTicks) {
        check(name + "_nenhum_dano_com_o_traje_de_radiacao", SuitHeatDevtest.hits() == 0 && SuitHeatDevtest.ticks() >= minTicks,
                SuitHeatDevtest.report() + " (mínimo de " + minTicks + " ticks)");
    }

    // ------------------------------------------------------------------ geradores e painéis

    /** Dois blocos no chão ao lado do jogador: o gerador {@code first} e uma bateria encostada nele. Devolve nada; o resultado vem de {@link #checkGenerator}. */
    static void placeGenerator(Minecraft mc, Block generator) {
        ServerPlayer player = player(mc);
        if (player == null) {
            return;
        }
        player.level().getServer().submit(() -> {
            ServerLevel level = player.level();
            int x = player.blockPosition().getX() + 3;
            int z = player.blockPosition().getZ();
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            level.setBlockAndUpdate(new BlockPos(x, y, z), generator.defaultBlockState());
            level.setBlockAndUpdate(new BlockPos(x + 1, y, z), ModBlocks.BATTERY.get().defaultBlockState());
            placed = new BlockPos(x, y, z);
            return null;
        }).join();
    }

    /** O gerador colocado por {@link #placeGenerator} gera {@code expected} FE por tick e a bateria encostada recebeu a energia. */
    static void checkGenerator(Minecraft mc, String name, int expectedPerTick, int minBattery, int maxBattery) {
        ServerPlayer player = player(mc);
        if (player == null) {
            return;
        }
        int[] seen = player.level().getServer().submit(() -> {
            ServerLevel level = player.level();
            MoonBlockEntity gen = level.getBlockEntity(placed) instanceof MoonBlockEntity be ? be : null;
            MoonBlockEntity bat = level.getBlockEntity(placed.east()) instanceof MoonBlockEntity be ? be : null;
            return new int[] {gen == null ? -1 : gen.generation(), bat == null ? -1 : bat.energy()};
        }).join();
        check(name + "_geracao_por_tick", seen[0] == expectedPerTick, "gerou " + seen[0] + " FE/t (esperado " + expectedPerTick + ")");
        // um vizinho de outro mod enxerga o gerador e a bateria pela capability de energia FE: o gerador só extrai, a bateria recebe e extrai
        boolean[] cap = player.level().getServer().submit(() -> {
            ServerLevel level = player.level();
            var gen = level.getCapability(net.neoforged.neoforge.capabilities.Capabilities.Energy.BLOCK, placed, net.minecraft.core.Direction.WEST);
            var bat = level.getCapability(net.neoforged.neoforge.capabilities.Capabilities.Energy.BLOCK, placed.east(), net.minecraft.core.Direction.WEST);
            boolean genOk = false;
            boolean batOk = false;
            try (var tx = net.neoforged.neoforge.transfer.transaction.Transaction.openRoot()) {
                genOk = gen != null && gen.insert(1, tx) == 0;
                batOk = bat != null && bat.insert(1, tx) == 1 && bat.extract(1, tx) == 1;
            }
            return new boolean[] {genOk, batOk};
        }).join();
        check(name + "_capability_fe_gerador_so_extrai", cap[0], "gerador sem capability ou aceitou insert");
        check(name + "_capability_fe_bateria", cap[1], "bateria sem capability de FE ou sem extrair/inserir");
        check(name + "_energia_na_bateria", seen[1] >= minBattery && seen[1] <= maxBattery,
                "bateria com " + seen[1] + " FE (esperado de " + minBattery + " a " + maxBattery + ")");
    }

    /**
     * O painel solar longe do sol: a energia guardada na bateria encostada, depois de {@code ticks} ticks do servidor ao meio-dia, fica entre a
     * fração {@code lowFraction} e {@code highFraction} do que o mesmo painel daria na Terra ({@code 8 * ticks}).
     */
    static void checkSolarFarFromSun(Minecraft mc, String name, long ticks, double lowFraction, double highFraction) {
        ServerPlayer player = player(mc);
        if (player == null) {
            return;
        }
        int battery = player.level().getServer().submit(() -> {
            ServerLevel level = player.level();
            return level.getBlockEntity(placed.east()) instanceof MoonBlockEntity be ? be.energy() : -1;
        }).join();
        double earth = 8.0 * ticks;
        check(name + "_painel_solar_longe_do_sol", battery > 0 && battery >= lowFraction * earth && battery <= highFraction * earth,
                "bateria com " + battery + " FE em ~" + ticks + " ticks (na Terra daria até " + f(earth) + "; esperado de " + f(lowFraction * earth) + " a "
                        + f(highFraction * earth) + ")");
    }

    /** Sem uso fora do teste: mantém o corte do calor à vista no relatório. */
    static String heatCut() {
        return f(SuitHeat.DANGER_CELSIUS);
    }
}
