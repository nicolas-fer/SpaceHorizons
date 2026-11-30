package com.spacehorizons.client.devtest;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

import com.spacehorizons.SpaceHorizons;
import com.spacehorizons.content.ModBlocks;
import com.spacehorizons.rocket.RocketCrash;
import com.spacehorizons.rocket.RocketEntity;
import com.spacehorizons.rocket.RocketPortrait;
import com.spacehorizons.rocket.wreck.ShipWreckBlockEntity;
import com.spacehorizons.rocket.wreck.WreckRule;
import com.spacehorizons.ship.ShipTestRocket;
import com.spacehorizons.space.SolarSystem;
import com.spacehorizons.space.SpaceClock;
import com.spacehorizons.space.flight.FrameBridge;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Autoteste {@code shipwreck} (D7 de docs/PLANO_NAVES.md): duas batidas pelo voo de verdade do foguete (queda até o evento de batida).
 * A grande (acima de {@link WreckRule#LOOSE_LIMIT} pilhas) tem de deixar caixas de destroços sem apagar bloco do mundo; a pequena
 * continua soltando itens. As caixas são abertas e quebradas, e o maior tick da batida grande é medido.
 */
final class ShipWreckDevtest {
    private static final String TAG = "[AUTOTEST] SHIPWRECK ";
    /** Meia largura da plataforma e da região fotografada antes da batida. */
    private static final int HALF = 24;
    private static final int HEIGHT = 56;
    private static final int FALL_GAP = 8;
    private static final double FALL_SPEED = 3.0;
    private static final int TIMEOUT = 600;

    private static boolean registered;
    private static volatile boolean done;
    private static int passed;
    private static int failed;

    private static Crash big;
    private static Crash small;
    private static Crash current;
    private static long tickStart;

    private ShipWreckDevtest() {
    }

    /** Uma batida: o lugar, o veículo e o que foi visto. */
    private static final class Crash {
        final String name;
        final int x;
        final int z;
        final int blocks;
        int floor;
        RocketEntity rocket;
        RocketPortrait portrait;
        BlockState[] before;
        final Map<String, Integer> expected = new TreeMap<>();
        final List<BlockPos> boxes = new ArrayList<>();
        int expectedStacks;
        int ticks;
        int after;
        double baselineMs;
        double worstFallMs;
        double crashMs;
        double worstAfterMs;

        Crash(String name, int x, int z, int blocks) {
            this.name = name;
            this.x = x;
            this.z = z;
            this.blocks = blocks;
        }
    }

    static boolean done() {
        return done;
    }

    static void check(String name, boolean ok, String detail) {
        if (ok) {
            passed++;
            SpaceHorizons.LOGGER.info("{}CHECK PASSOU {}: {}", TAG, name, detail);
        } else {
            failed++;
            SpaceHorizons.LOGGER.error("{}CHECK FALHOU {}: {}", TAG, name, detail);
        }
    }

    static void summary() {
        SpaceHorizons.LOGGER.info("{}RESUMO: {} verificações passaram, {} falharam", TAG, passed, failed);
    }

    /** Roda no servidor e liga {@link #done()} quando {@code task} acaba (quem espera a batida usa {@code arm}). */
    private static void onServer(Minecraft mc, java.util.function.Consumer<MinecraftServer> task) {
        MinecraftServer server = mc.getSingleplayerServer();
        done = false;
        if (server == null) {
            check("servidor integrado ativo", false, "null");
            done = true;
            return;
        }
        server.execute(() -> {
            if (!registered) {
                registered = true;
                NeoForge.EVENT_BUS.addListener((ServerTickEvent.Pre event) -> tickStart = System.nanoTime());
                NeoForge.EVENT_BUS.addListener(ShipWreckDevtest::onServerTick);
            }
            try {
                task.accept(server);
            } catch (RuntimeException e) {
                SpaceHorizons.LOGGER.error(TAG + "erro no servidor", e);
                check("sem erro no servidor", false, e.toString());
                current = null;
                done = true;
            }
        });
    }

    private static ServerPlayer player(MinecraftServer server) {
        return server.getPlayerList().getPlayers().get(0);
    }

    // ---------------------------------------------------------------- preparo

    /** Leva o jogador (voando) a um ponto de observação do local, para os chunks carregarem e ficarem simulando. */
    static void watch(Minecraft mc, boolean bigSite) {
        onServer(mc, server -> {
            if (big == null) {
                passed = 0;
                failed = 0;
                big = new Crash("grande", 40, 40, 8000);
                small = new Crash("pequena", -48, 40, 500);
            }
            Crash c = bigSite ? big : small;
            ServerLevel level = server.overworld();
            ServerPlayer player = player(server);
            player.gameMode.changeGameModeForPlayer(GameType.CREATIVE);
            level.getChunk(c.x >> 4, c.z >> 4);
            int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING, c.x, c.z);
            player.teleportTo(level, c.x + 0.5, Math.max(top, 80) + 30, c.z - 30.5, java.util.Set.of(), 0.0F, 35.0F, false);
            player.getAbilities().flying = true;
            player.onUpdateAbilities();
            done = true;
        });
    }

    /** Monta a plataforma com obstáculos, fotografa a região e solta o veículo em queda. */
    static void drop(Minecraft mc, boolean bigSite) {
        onServer(mc, server -> {
            Crash c = bigSite ? big : small;
            ServerLevel level = server.overworld();
            int top = level.getMinY();
            for (int x = c.x - HALF; x <= c.x + HALF; x++) {
                for (int z = c.z - HALF; z <= c.z + HALF; z++) {
                    level.getChunk(x >> 4, z >> 4);
                    top = Math.max(top, level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z));
                }
            }
            c.floor = top + 1;
            for (int x = c.x - HALF; x <= c.x + HALF; x++) {
                for (int z = c.z - HALF; z <= c.z + HALF; z++) {
                    level.setBlock(new BlockPos(x, c.floor, z), Blocks.GRASS_BLOCK.defaultBlockState(), 2);
                }
            }
            // obstáculos em volta do ponto do impacto, onde as caixas procuram lugar: nenhum pode sumir
            for (int dx = -3; dx <= 3; dx++) {
                for (int dz = -3; dz <= 3; dz++) {
                    BlockPos at = new BlockPos(c.x + dx, c.floor + 1, c.z + dz);
                    int kind = Math.floorMod(dx * 3 + dz, 5);
                    if (kind == 0) {
                        level.setBlock(at, Blocks.COBBLESTONE.defaultBlockState(), 2);
                    } else if (kind == 1) {
                        level.setBlock(at, Blocks.GLASS.defaultBlockState(), 2);
                    } else if (kind == 2) {
                        level.setBlock(at, Blocks.TORCH.defaultBlockState(), 2);
                    } else if (kind == 3) {
                        level.setBlock(at, Blocks.SHORT_GRASS.defaultBlockState(), 2);
                    }
                }
            }
            discardItems(level, c);

            ShipTestRocket.Built built = ShipTestRocket.build(level.registryAccess(), ShipTestRocket.preset(c.blocks));
            c.portrait = built.portrait();
            if (c == small) {
                boolean keptOne = false;
                for (CompoundTag nbt : c.portrait.blockEntities().values()) {
                    if (nbt != null && nbt.contains("Items")) {
                        if (!keptOne) {
                            NonNullList<ItemStack> few = NonNullList.withSize(27, ItemStack.EMPTY);
                            few.set(0, new ItemStack(Items.DIAMOND, 3));
                            net.minecraft.world.level.storage.TagValueOutput out =
                                    net.minecraft.world.level.storage.TagValueOutput.createWithContext(ProblemReporter.DISCARDING,
                                            level.registryAccess());
                            ContainerHelper.saveAllItems(out, few);
                            nbt.put("Items", out.buildResult().get("Items"));
                            keptOne = true;
                        } else {
                            nbt.remove("Items");
                        }
                    }
                }
            }
            countExpected(level, c);
            c.before = snapshot(level, c);
            double y = c.floor + 1 + c.portrait.sizeY / 2.0 + FALL_GAP;
            c.rocket = ShipTestRocket.spawn(level, new Vec3(c.x + 0.5, y, c.z + 0.5), built);
            // +1: o estado é montado entre ticks e o voo o lê no tick seguinte; com o relógio atrasado, a rotação do planeta desloca a queda
            c.rocket.flight().devtestSetBodyState(SolarSystem.EARTH,
                    new FrameBridge.Local(c.x + 0.5, y, c.z + 0.5, 0.0, -FALL_SPEED, 0.0), SpaceClock.ticks(level) + 1.0, 1.0);
            c.baselineMs = server.getAverageTickTimeNanos() / 1.0e6;
            SpaceHorizons.LOGGER.info("{}{}: veículo {}x{}x{}, {} pilhas esperadas, plataforma em y={}, tick médio antes {} ms", TAG, c.name,
                    c.portrait.sizeX, c.portrait.sizeY, c.portrait.sizeZ, c.expectedStacks, c.floor, ms(c.baselineMs));
            current = c;
        });
    }

    private static void countExpected(ServerLevel level, Crash c) {
        Map<Item, Integer> items = new java.util.LinkedHashMap<>();
        for (int y = 0; y < c.portrait.sizeY; y++) {
            for (int z = 0; z < c.portrait.sizeZ; z++) {
                for (int x = 0; x < c.portrait.sizeX; x++) {
                    BlockState state = c.portrait.get(x, y, z);
                    Item item = state.getBlock().asItem();
                    if (!state.isAir() && item != Items.AIR) {
                        items.merge(item, 1, Integer::sum);
                    }
                }
            }
        }
        c.expectedStacks = 0;
        items.forEach((item, count) -> {
            c.expected.put(BuiltInRegistries.ITEM.getKey(item).toString(), count);
            int max = new ItemStack(item).getMaxStackSize();
            c.expectedStacks += (count + max - 1) / max;
        });
        for (CompoundTag nbt : c.portrait.blockEntities().values()) {
            if (nbt == null || nbt.isEmpty()) {
                continue;
            }
            NonNullList<ItemStack> container = NonNullList.withSize(256, ItemStack.EMPTY);
            ContainerHelper.loadAllItems(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), nbt), container);
            for (ItemStack stack : container) {
                if (!stack.isEmpty()) {
                    sum(c.expected, stack);
                    c.expectedStacks++;
                }
            }
        }
    }

    private static BlockState[] snapshot(ServerLevel level, Crash c) {
        int side = 2 * HALF + 1;
        BlockState[] out = new BlockState[side * side * HEIGHT];
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int i = 0;
        for (int y = 0; y < HEIGHT; y++) {
            for (int z = -HALF; z <= HALF; z++) {
                for (int x = -HALF; x <= HALF; x++) {
                    out[i++] = level.getBlockState(pos.set(c.x + x, c.floor + y, c.z + z));
                }
            }
        }
        return out;
    }

    private static AABB region(Crash c) {
        return new AABB(c.x - HALF, c.floor - 4, c.z - HALF, c.x + HALF + 1, c.floor + HEIGHT, c.z + HALF + 1);
    }

    private static void discardItems(ServerLevel level, Crash c) {
        level.getEntitiesOfClass(ItemEntity.class, region(c).inflate(8.0)).forEach(ItemEntity::discard);
    }

    private static void sum(Map<String, Integer> into, ItemStack stack) {
        if (!stack.isEmpty()) {
            into.merge(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(), stack.getCount(), Integer::sum);
        }
    }

    private static int total(Map<String, Integer> items) {
        return items.values().stream().mapToInt(Integer::intValue).sum();
    }

    private static String ms(double value) {
        return String.format(Locale.ROOT, "%.1f", value);
    }

    // ---------------------------------------------------------------- batida

    private static void onServerTick(ServerTickEvent.Post event) {
        Crash c = current;
        if (c == null) {
            return;
        }
        double tickMs = (System.nanoTime() - tickStart) / 1.0e6;
        ServerLevel level = event.getServer().overworld();
        c.ticks++;
        if (c.after == 0) {
            if (!c.rocket.isRemoved()) {
                c.worstFallMs = Math.max(c.worstFallMs, tickMs);
                if (c.ticks > TIMEOUT) {
                    check(c.name + ": o veículo bateu a tempo", false, "pos=" + c.rocket.position() + " modo=" + c.rocket.flightMode());
                    c.rocket.discard();
                    current = null;
                    done = true;
                }
                return;
            }
            c.crashMs = tickMs;
            c.after = 1;
            verify(level, c);
            return;
        }
        c.worstAfterMs = Math.max(c.worstAfterMs, tickMs);
        if (++c.after > 60) {
            SpaceHorizons.LOGGER.info("{}TICK {}: batida={} ms, maior nos 60 seguintes={} ms, maior na queda={} ms, média antes={} ms", TAG, c.name,
                    ms(c.crashMs), ms(c.worstAfterMs), ms(c.worstFallMs), ms(c.baselineMs));
            current = null;
            done = true;
        }
    }

    /** No mesmo tick da batida, antes de qualquer item se juntar ou cair e de a grama mudar sozinha. */
    private static void verify(ServerLevel level, Crash c) {
        BlockState[] now = snapshot(level, c);
        int side = 2 * HALF + 1;
        List<String> erased = new ArrayList<>();
        int replacedPlants = 0;
        Vec3 impact = c.rocket.position();
        check(c.name + ": bateu na plataforma", Math.abs(impact.x - c.x - 0.5) <= 3.0 && Math.abs(impact.z - c.z - 0.5) <= 3.0,
                "impacto=" + impact + " alvo=(" + c.x + ", " + c.z + ")");
        c.boxes.clear();
        for (int i = 0; i < now.length; i++) {
            if (now[i] == c.before[i]) {
                continue;
            }
            BlockPos pos = new BlockPos(c.x - HALF + i % side, c.floor + i / (side * side), c.z - HALF + (i / side) % side);
            if (now[i].is(ModBlocks.SHIP_WRECK.get()) && c.before[i].canBeReplaced()) {
                c.boxes.add(pos);
                if (!c.before[i].isAir()) {
                    replacedPlants++;
                }
            } else {
                erased.add(pos.toShortString() + " " + c.before[i] + " -> " + now[i]);
            }
        }
        Map<String, Integer> loose = new TreeMap<>();
        List<ItemEntity> entities = level.getEntitiesOfClass(ItemEntity.class, region(c).inflate(8.0));
        entities.forEach(e -> sum(loose, e.getItem()));
        Map<String, Integer> boxed = new TreeMap<>();
        int boxedStacks = 0;
        int withoutContainer = 0;
        for (BlockPos pos : c.boxes) {
            if (level.getBlockEntity(pos) instanceof ShipWreckBlockEntity wreck) {
                for (int slot = 0; slot < wreck.getContainerSize(); slot++) {
                    if (!wreck.getItem(slot).isEmpty()) {
                        boxedStacks++;
                        sum(boxed, wreck.getItem(slot));
                    }
                }
            } else {
                withoutContainer++;
            }
        }
        SpaceHorizons.LOGGER.info("{}{}: {} caixas em {}, {} pilhas nas caixas, {} entidades de item, esperado {}", TAG, c.name, c.boxes.size(),
                c.boxes, boxedStacks, entities.size(), c.expected);
        check(c.name + ": nenhum bloco do mundo apagado", erased.isEmpty(),
                "mudanças indevidas=" + erased.size() + (erased.isEmpty() ? "" : " ex. " + erased.subList(0, Math.min(5, erased.size())))
                        + ", plantas substituíveis trocadas por caixa=" + replacedPlants);
        if (c == big) {
            check("grande: veículo acima do limite", c.expectedStacks > WreckRule.LOOSE_LIMIT,
                    c.expectedStacks + " pilhas, limite " + WreckRule.LOOSE_LIMIT);
            check("grande: entidades de item abaixo do limite", entities.size() <= WreckRule.LOOSE_LIMIT, "entidades=" + entities.size());
            int wanted = (c.expectedStacks + WreckRule.BOX_SLOTS - 1) / WreckRule.BOX_SLOTS;
            check("grande: caixas colocadas", c.boxes.size() == wanted && withoutContainer == 0,
                    "caixas=" + c.boxes.size() + " esperado=" + wanted + " sem contêiner=" + withoutContainer);
            check("grande: soma das caixas igual à dos blocos do veículo", boxed.equals(c.expected),
                    "caixas=" + total(boxed) + " " + boxed + " veículo=" + total(c.expected));
            check("grande: nada solto além das caixas", entities.isEmpty(), "soltos=" + loose);
        } else {
            check("pequena: veículo abaixo do limite", c.expectedStacks <= WreckRule.LOOSE_LIMIT,
                    c.expectedStacks + " pilhas, limite " + WreckRule.LOOSE_LIMIT);
            check("pequena: nenhuma caixa criada", c.boxes.isEmpty(), "caixas=" + c.boxes);
            check("pequena: itens soltos iguais aos blocos do veículo", !entities.isEmpty() && loose.equals(c.expected),
                    "entidades=" + entities.size() + " soltos=" + total(loose) + " veículo=" + total(c.expected));
        }
    }

    /** O ponto do print: o jogador voa perto das caixas da batida grande, olhando para elas. */
    static void viewBoxes(Minecraft mc) {
        onServer(mc, server -> {
            if (!big.boxes.isEmpty()) {
                double x = big.boxes.stream().mapToInt(BlockPos::getX).average().orElse(big.x) + 0.5;
                double z = big.boxes.stream().mapToInt(BlockPos::getZ).average().orElse(big.z) + 0.5;
                ServerPlayer player = player(server);
                player.teleportTo(server.overworld(), x, big.floor + 5.0, z - 6.0, java.util.Set.of(), 0.0F, 38.0F, false);
                player.getAbilities().flying = true;
                player.onUpdateAbilities();
            }
            done = true;
        });
    }

    // ---------------------------------------------------------------- abrir e quebrar

    /** Abre a primeira caixa pelo uso do bloco; o menu fica aberto para o print. */
    static void open(Minecraft mc) {
        onServer(mc, server -> {
            if (big.boxes.isEmpty()) {
                check("abrir: há caixa para abrir", false, "nenhuma");
                done = true;
                return;
            }
            ServerLevel level = server.overworld();
            ServerPlayer player = player(server);
            BlockPos pos = big.boxes.get(0);
            player.closeContainer();
            level.getBlockState(pos).useWithoutItem(level, player,
                    new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false));
            boolean ok = false;
            int stacks = 0;
            String detail = "menu=" + player.containerMenu.getClass().getSimpleName();
            if (player.containerMenu instanceof ChestMenu menu && level.getBlockEntity(pos) instanceof ShipWreckBlockEntity wreck) {
                ok = menu.getRowCount() == 6 && menu.getContainer() == wreck;
                for (int slot = 0; slot < wreck.getContainerSize(); slot++) {
                    ItemStack shown = menu.getSlot(slot).getItem();
                    ok &= ItemStack.matches(shown, wreck.getItem(slot));
                    stacks += shown.isEmpty() ? 0 : 1;
                }
                ok &= stacks > 0;
                detail += " fileiras=" + menu.getRowCount() + " pilhas visíveis=" + stacks;
            }
            check("abrir: menu de baú duplo com o conteúdo da caixa", ok, detail);
            done = true;
        });
    }

    /** Em sobrevivência e com picareta, quebra a segunda caixa: o conteúdo inteiro e a própria caixa caem. */
    static void breakBox(Minecraft mc) {
        onServer(mc, server -> {
            ServerPlayer player = player(server);
            player.closeContainer();
            if (big.boxes.size() < 2) {
                check("quebrar: há uma segunda caixa", false, "caixas=" + big.boxes.size());
                done = true;
                return;
            }
            ServerLevel level = server.overworld();
            BlockPos pos = big.boxes.get(1);
            Map<String, Integer> wanted = new TreeMap<>();
            if (level.getBlockEntity(pos) instanceof ShipWreckBlockEntity wreck) {
                for (int slot = 0; slot < wreck.getContainerSize(); slot++) {
                    sum(wanted, wreck.getItem(slot));
                }
            }
            int content = total(wanted);
            sum(wanted, new ItemStack(ModBlocks.SHIP_WRECK.get()));
            discardItems(level, big);
            ItemStack held = player.getMainHandItem().copy();
            player.gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
            player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_PICKAXE));
            boolean broke = player.gameMode.destroyBlock(pos);
            Map<String, Integer> got = new TreeMap<>();
            level.getEntitiesOfClass(ItemEntity.class, region(big).inflate(8.0)).forEach(e -> sum(got, e.getItem()));
            player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, held);
            player.gameMode.changeGameModeForPlayer(GameType.CREATIVE);
            player.getAbilities().flying = true;
            player.onUpdateAbilities();
            check("quebrar: o conteúdo sai inteiro, mais a própria caixa", broke && content > 0 && got.equals(wanted),
                    "quebrou=" + broke + " conteúdo=" + content + " caiu=" + total(got) + " " + got + " esperado=" + wanted);
            discardItems(level, big);
            runEdgeCases(server);
            done = true;
        });
    }

    // ---------------------------------------------------------------- casos difíceis

    private static void runEdgeCases(MinecraftServer server) {
        ServerLevel level = server.overworld();
        testLiquidCrash(level, "água", Blocks.WATER.defaultBlockState(), 140, 40);
        testLiquidCrash(level, "lava", Blocks.LAVA.defaultBlockState(), 180, 40);
        testSlopeCrash(level, 220, 40);
        testVoidCrash(level, 260, 40);
        testCrampedCrash(level, 300, 40);
        testSaveReload(server, level);
    }

    private static Map<String, Integer> expectedItems(ServerLevel level, RocketPortrait portrait) {
        Map<String, Integer> expected = new TreeMap<>();
        Map<Item, Integer> items = new java.util.LinkedHashMap<>();
        for (int y = 0; y < portrait.sizeY; y++) {
            for (int z = 0; z < portrait.sizeZ; z++) {
                for (int x = 0; x < portrait.sizeX; x++) {
                    BlockState state = portrait.get(x, y, z);
                    Item item = state.getBlock().asItem();
                    if (!state.isAir() && item != Items.AIR) {
                        items.merge(item, 1, Integer::sum);
                    }
                }
            }
        }
        items.forEach((item, count) -> expected.put(BuiltInRegistries.ITEM.getKey(item).toString(), count));
        for (CompoundTag nbt : portrait.blockEntities().values()) {
            if (nbt == null || nbt.isEmpty()) {
                continue;
            }
            NonNullList<ItemStack> container = NonNullList.withSize(256, ItemStack.EMPTY);
            ContainerHelper.loadAllItems(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), nbt), container);
            for (ItemStack stack : container) {
                if (!stack.isEmpty()) {
                    sum(expected, stack);
                }
            }
        }
        return expected;
    }

    private static List<BlockPos> findWrecks(ServerLevel level, int cx, int cy, int cz, int r) {
        List<BlockPos> out = new ArrayList<>();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int y = cy - r; y <= cy + r; y++) {
            for (int z = cz - r; z <= cz + r; z++) {
                for (int x = cx - r; x <= cx + r; x++) {
                    if (level.getBlockState(pos.set(x, y, z)).is(ModBlocks.SHIP_WRECK.get())) {
                        out.add(pos.immutable());
                    }
                }
            }
        }
        return out;
    }

    private static Map<String, Integer> collectAll(ServerLevel level, List<BlockPos> boxes, AABB area) {
        Map<String, Integer> got = new TreeMap<>();
        for (BlockPos pos : boxes) {
            if (level.getBlockEntity(pos) instanceof ShipWreckBlockEntity wreck) {
                for (int slot = 0; slot < wreck.getContainerSize(); slot++) {
                    sum(got, wreck.getItem(slot));
                }
            }
        }
        for (ItemEntity e : level.getEntitiesOfClass(ItemEntity.class, area)) {
            sum(got, e.getItem());
        }
        return got;
    }

    private static void clearArea(ServerLevel level, int cx, int baseY, int cz, int r, int minY, int maxY) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int y = minY; y <= maxY; y++) {
            for (int z = cz - r; z <= cz + r; z++) {
                for (int x = cx - r; x <= cx + r; x++) {
                    level.setBlock(pos.set(x, y, z), Blocks.AIR.defaultBlockState(), 2);
                }
            }
        }
        level.getEntitiesOfClass(ItemEntity.class, new AABB(cx - r - 8, minY, cz - r - 8, cx + r + 9, maxY + 1, cz + r + 9))
                .forEach(ItemEntity::discard);
    }

    private static boolean hasSolidSupport(ServerLevel level, BlockPos pos) {
        BlockState below = level.getBlockState(pos.below());
        return !below.isAir() && below.getFluidState().isEmpty();
    }

    private static void testLiquidCrash(ServerLevel level, String label, BlockState liquid, int cx, int cz) {
        int baseY = 90;
        clearArea(level, cx, baseY, cz, 12, baseY - 6, baseY + 20);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int z = cz - 8; z <= cz + 8; z++) {
            for (int x = cx - 8; x <= cx + 8; x++) {
                level.setBlock(pos.set(x, baseY - 3, z), Blocks.STONE.defaultBlockState(), 2);
                for (int y = baseY - 2; y <= baseY; y++) {
                    level.setBlock(pos.set(x, y, z), liquid, 2);
                }
            }
        }
        ShipTestRocket.Built built = ShipTestRocket.build(level.registryAccess(), ShipTestRocket.preset(8000));
        Map<String, Integer> expected = expectedItems(level, built.portrait());
        RocketCrash.crashPortrait(level, built.portrait(), new Vec3(cx + 0.5, baseY + 1.0, cz + 0.5), 3.0, null);

        List<BlockPos> boxes = findWrecks(level, cx, baseY, cz, 12);
        boolean allFirm = !boxes.isEmpty();
        boolean noneInLiquid = true;
        for (BlockPos b : boxes) {
            if (!hasSolidSupport(level, b)) {
                allFirm = false;
            }
            if (!level.getFluidState(b).isEmpty() || level.getBlockState(b.above()).is(liquid.getBlock())) {
                noneInLiquid = false;
            }
        }
        AABB area = new AABB(cx - 16, baseY - 10, cz - 16, cx + 17, baseY + 20, cz + 17);
        Map<String, Integer> got = collectAll(level, boxes, area);
        SpaceHorizons.LOGGER.info("{}caso {}: caixas={} em {}, firme={}, foraLiquido={}, itens={}/{}", TAG, label, boxes.size(), boxes,
                allFirm, noneInLiquid, total(got), total(expected));
        boolean okLiquid = !liquid.is(Blocks.LAVA) || noneInLiquid;
        check(label + ": caixas colocadas, apoiadas, fora da lava e nenhum item sumiu",
                !boxes.isEmpty() && allFirm && okLiquid && got.equals(expected),
                "caixas=" + boxes.size() + " firme=" + allFirm + " foraLiquido=" + noneInLiquid
                        + " obtido=" + total(got) + " esperado=" + total(expected));
    }

    private static void testSlopeCrash(ServerLevel level, int cx, int cz) {
        int baseY = 90;
        clearArea(level, cx, baseY, cz, 12, baseY - 4, baseY + 20);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int z = cz - 8; z <= cz + 8; z++) {
            for (int x = cx - 8; x <= cx + 8; x++) {
                int h = baseY + Math.max(0, x - (cx - 4));
                for (int y = baseY - 2; y <= h; y++) {
                    level.setBlock(pos.set(x, y, z), Blocks.STONE.defaultBlockState(), 2);
                }
            }
        }
        ShipTestRocket.Built built = ShipTestRocket.build(level.registryAccess(), ShipTestRocket.preset(8000));
        Map<String, Integer> expected = expectedItems(level, built.portrait());
        RocketCrash.crashPortrait(level, built.portrait(), new Vec3(cx + 0.5, baseY + 5.0, cz + 0.5), 3.0, null);

        List<BlockPos> boxes = findWrecks(level, cx, baseY + 4, cz, 12);
        boolean allSupported = !boxes.isEmpty();
        for (BlockPos b : boxes) {
            if (!hasSolidSupport(level, b)) {
                allSupported = false;
            }
        }
        AABB area = new AABB(cx - 16, baseY - 6, cz - 16, cx + 17, baseY + 24, cz + 17);
        Map<String, Integer> got = collectAll(level, boxes, area);
        SpaceHorizons.LOGGER.info("{}caso encosta: caixas={} em {}, apoiadas={}, itens={}/{}", TAG, boxes.size(), boxes, allSupported,
                total(got), total(expected));
        check("encosta: caixas colocadas, todas apoiadas e nenhum item sumiu",
                !boxes.isEmpty() && allSupported && got.equals(expected),
                "caixas=" + boxes.size() + " apoiadas=" + allSupported
                        + " obtido=" + total(got) + " esperado=" + total(expected));
    }

    private static void testVoidCrash(ServerLevel level, int cx, int cz) {
        int baseY = 90;
        clearArea(level, cx, baseY, cz, 10, level.getMinY(), baseY + 20);
        ShipTestRocket.Built built = ShipTestRocket.build(level.registryAccess(), ShipTestRocket.preset(8000));
        Map<String, Integer> expected = expectedItems(level, built.portrait());
        boolean noCrash = true;
        try {
            RocketCrash.crashPortrait(level, built.portrait(), new Vec3(cx + 0.5, baseY, cz + 0.5), 3.0, null);
        } catch (RuntimeException e) {
            noCrash = false;
            SpaceHorizons.LOGGER.error(TAG + "caso vazio: exceção", e);
        }
        List<BlockPos> boxes = findWrecks(level, cx, baseY, cz, 12);
        AABB area = new AABB(cx - 16, level.getMinY(), cz - 16, cx + 17, baseY + 20, cz + 17);
        Map<String, Integer> got = collectAll(level, boxes, area);
        SpaceHorizons.LOGGER.info("{}caso vazio: semExcecao={}, caixas={} em {}, itens={}/{}", TAG, noCrash, boxes.size(), boxes,
                total(got), total(expected));
        check("vazio: não trava nem quebra o servidor", noCrash && got.equals(expected),
                "semExcecao=" + noCrash + " caixas=" + boxes.size() + " obtido=" + total(got) + " esperado=" + total(expected));
    }

    private static void testCrampedCrash(ServerLevel level, int cx, int cz) {
        int baseY = 90;
        clearArea(level, cx, baseY, cz, 10, baseY - 8, baseY + 20);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int y = baseY - 7; y <= baseY + 8; y++) {
            for (int z = cz - 8; z <= cz + 8; z++) {
                for (int x = cx - 8; x <= cx + 8; x++) {
                    level.setBlock(pos.set(x, y, z), Blocks.STONE.defaultBlockState(), 2);
                }
            }
        }
        level.setBlock(new BlockPos(cx, baseY + 1, cz), Blocks.AIR.defaultBlockState(), 2);
        ShipTestRocket.Built built = ShipTestRocket.build(level.registryAccess(), ShipTestRocket.preset(8000));
        Map<String, Integer> expected = expectedItems(level, built.portrait());
        RocketCrash.crashPortrait(level, built.portrait(), new Vec3(cx + 0.5, baseY + 1.0, cz + 0.5), 3.0, null);

        List<BlockPos> boxes = findWrecks(level, cx, baseY + 1, cz, 10);
        AABB area = new AABB(cx - 16, baseY - 4, cz - 16, cx + 17, baseY + 20, cz + 17);
        Map<String, Integer> got = collectAll(level, boxes, area);
        SpaceHorizons.LOGGER.info("{}caso pouco espaço: caixas={} em {}, itens={}/{}", TAG, boxes.size(), boxes,
                total(got), total(expected));
        check("pouco espaço: cabe no espaço livre e nada some", boxes.size() == 1 && got.equals(expected),
                "caixas=" + boxes.size() + " obtido=" + total(got) + " esperado=" + total(expected));
    }

    private static void testSaveReload(MinecraftServer server, ServerLevel level) {
        if (big.boxes.isEmpty()) {
            check("salvar/recarregar: há caixa para testar", false, "nenhuma");
            return;
        }
        BlockPos pos = big.boxes.get(0);
        if (!(level.getBlockEntity(pos) instanceof ShipWreckBlockEntity wreck)) {
            check("salvar/recarregar: entidade da caixa presente", false, "null em " + pos);
            return;
        }
        Map<String, Integer> before = new TreeMap<>();
        for (int slot = 0; slot < wreck.getContainerSize(); slot++) {
            sum(before, wreck.getItem(slot));
        }
        boolean saved = server.saveEverything(false, true, false);
        CompoundTag tag = wreck.saveWithoutMetadata(level.registryAccess());
        ShipWreckBlockEntity reloaded = new ShipWreckBlockEntity(pos, level.getBlockState(pos));
        reloaded.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), tag));
        Map<String, Integer> after = new TreeMap<>();
        for (int slot = 0; slot < reloaded.getContainerSize(); slot++) {
            sum(after, reloaded.getItem(slot));
        }
        SpaceHorizons.LOGGER.info("{}caso salvar/recarregar: saveEverything={}, antes={}, depois={}", TAG, saved, total(before), total(after));
        check("salvar/recarregar: conteúdo da caixa preservado", saved && !before.isEmpty() && before.equals(after),
                "saved=" + saved + " antes=" + total(before) + " depois=" + total(after));
    }
}
