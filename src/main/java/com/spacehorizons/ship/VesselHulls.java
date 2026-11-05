package com.spacehorizons.ship;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import org.jspecify.annotations.Nullable;

import com.spacehorizons.SpaceHorizons;
import com.spacehorizons.rocket.PortraitParts;
import com.spacehorizons.rocket.RocketEntity;
import com.spacehorizons.rocket.RocketPortrait;
import com.spacehorizons.space.travel.TravelTransfers;
import com.spacehorizons.space.vessel.VesselEntry;
import com.spacehorizons.space.vessel.VesselHull;
import com.spacehorizons.space.vessel.VesselHullBuilder;
import com.spacehorizons.space.vessel.VesselHullScan;
import com.spacehorizons.space.vessel.VesselHullPartPayload;

import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Os cascos externos que o servidor manda aos clientes sob demanda (docs/PLANO_NAVES.md, 4.3; fase 2d): para cada nave do estaleiro e cada foguete
 * estacionado no espaço, o casco esparso ({@link VesselHull}) codificado, guardado, e enviado em partes ({@link PortraitParts}) a quem o pediu
 * ({@link VesselHullPartPayload}). Um pedido atendido por tick de servidor, no máximo.
 *
 * <p>O casco da nave é lido dos blocos do estaleiro (só com todos os chunks da caixa carregados) e refeito, quando alguém o pede, se tem mais de
 * {@link #SHIP_REFRESH_TICKS}; a versão sobe e o estado dos veículos passa a anunciá-la. O do foguete vem do retrato (que não muda).
 *
 * <p>A varredura da caixa de uma nave grande (até 128x256x128, ~4,2 milhões de blocos) não cabe num tick: ela roda em lotes limitados por tempo
 * ({@link VesselHullScan}, o orçamento de tempo do {@link ConversionBudget}), um casco por vez, ao longo de vários ticks. Enquanto o casco novo não
 * termina, quem pede continua recebendo o antigo (ou espera, se ainda não há nenhum); se a nave muda ou some, ou um chunk da caixa descarrega no meio,
 * a varredura é descartada. Alterações de blocos no meio de uma varredura, sem mudar a nave registrada, não são detectadas: o casco sai misto e é
 * refeito no próximo refresh.
 */
final class VesselHulls {
    /** Tempo (ticks) depois do qual o casco de uma nave é refeito quando alguém o pede de novo. */
    static final long SHIP_REFRESH_TICKS = 6_000L;

    private record Cached(int version, byte[] bytes, long builtTick) {
    }

    private record Request(UUID player, UUID vessel, int version) {
    }

    /** Uma varredura de casco de nave em andamento (no máximo uma). Os pedidos sem casco antigo esperam aqui e voltam à fila quando ela acaba. */
    private static final class Building {
        final UUID vessel;
        final int shipId;
        final ShipRecord ship;
        final VesselHullScan scan;
        final ArrayDeque<Request> waiting = new ArrayDeque<>();
        double totalMs;
        double maxTickMs;
        int ticks;
        final it.unimi.dsi.fastutil.doubles.DoubleArrayList tickMs = new it.unimi.dsi.fastutil.doubles.DoubleArrayList();

        Building(UUID vessel, ShipRecord ship, VesselHullScan scan) {
            this.vessel = vessel;
            this.shipId = ship.id();
            this.ship = ship;
            this.scan = scan;
        }

        /** A nave registrada ainda é a mesma da largada (mesma célula, mesmo tamanho e mesma fase de conversão)? */
        boolean sameShip(ShipRecord now) {
            return now.cell() == this.ship.cell() && now.sizeX() == this.ship.sizeX() && now.sizeY() == this.ship.sizeY()
                    && now.sizeZ() == this.ship.sizeZ() && now.phase() == this.ship.phase();
        }

        void wait(Request r) {
            if (!this.waiting.contains(r) && this.waiting.size() < 64) {
                this.waiting.add(r);
            }
        }
    }

    private static final Map<UUID, Cached> CACHE = new HashMap<>();
    private static final ArrayDeque<Request> QUEUE = new ArrayDeque<>();
    private static @Nullable Building building;
    /**
     * A duração (ms, a soma do trabalho de todos os ticks da varredura mais a codificação), o tamanho e o maior tempo gasto num único tick da última
     * varredura de casco de nave (para o autoteste).
     */
    private static volatile double lastShipBuildMs;
    private static volatile double lastShipMaxTickMs;
    private static volatile int lastShipBuildTicks;
    private static volatile double[] lastShipTickMs = new double[0];
    private static volatile int lastShipHullCells;
    private static volatile int lastShipHullBytes;

    private VesselHulls() {
    }

    /** A versão do casco da nave anunciada no estado (1 até o casco ser feito; sobe a cada refazer). */
    static int shipVersion(int shipId) {
        Cached c = CACHE.get(VesselEntry.shipUuid(shipId));
        return c == null ? 1 : c.version();
    }

    /** A versão do casco do foguete: do retrato, que não muda. */
    static int rocketVersion(RocketEntity rocket) {
        return rocket.portrait().id().hashCode() | 1;
    }

    static double lastShipBuildMs() {
        return lastShipBuildMs;
    }

    /** O maior tempo (ms) que a última varredura gastou num único tick do servidor. */
    static double lastShipMaxTickMs() {
        return lastShipMaxTickMs;
    }

    /** O tempo (ms) de cada tick da última varredura, na ordem (só dev). */
    static double[] lastShipTickMs() {
        return lastShipTickMs;
    }

    /** Só dev: começa já a varredura do casco da nave (sem pedido de jogador); false se há outra em andamento ou a caixa não está toda carregada. */
    static boolean devStartBuild(MinecraftServer server, int shipId) {
        ShipRecord ship = ShipRegistry.get(server).byId(shipId);
        ServerLevel yard = ShipYard.level(server);
        if (building != null || ship == null || yard == null || !chunksLoaded(yard, ship.box())) {
            return false;
        }
        building = startBuild(VesselEntry.shipUuid(shipId), yard, ship);
        return true;
    }

    /** Em quantos ticks a última varredura terminou. */
    static int lastShipBuildTicks() {
        return lastShipBuildTicks;
    }

    static int lastShipHullCells() {
        return lastShipHullCells;
    }

    static int lastShipHullBytes() {
        return lastShipHullBytes;
    }

    /** O jogador pediu o casco {@code vessel} (versão que viu): entra na fila se o servidor o mandou a ele. */
    static void request(ServerPlayer player, UUID vessel, int version) {
        if (!VesselSync.wasSentTo(player.getUUID(), vessel)) {
            return;
        }
        Request r = new Request(player.getUUID(), vessel, version);
        if (!QUEUE.contains(r) && QUEUE.size() < 64) {
            QUEUE.add(r);
        }
    }

    /** A cada tick do servidor: avança a varredura em andamento (dentro do orçamento de tempo) e atende um pedido. */
    static void tick(MinecraftServer server) {
        advanceBuild(server);
        Request r = QUEUE.poll();
        if (r == null) {
            return;
        }
        ServerPlayer player = server.getPlayerList().getPlayer(r.player());
        if (player == null) {
            return;
        }
        long now = server.overworld().getGameTime();
        Cached cached = hullOf(server, r, now);
        if (cached == null) {
            return;      // sem chunks (ou o veículo sumiu): o cliente pede de novo
        }
        List<byte[]> parts = PortraitParts.split(cached.bytes(), PortraitParts.partBytes());
        for (int i = 0; i < parts.size(); i++) {
            PacketDistributor.sendToPlayer(player, new VesselHullPartPayload(r.vessel(), cached.version(), i, parts.size(), parts.get(i)));
        }
        SpaceHorizons.LOGGER.info("[vessel] casco {} v{} enviado a {}: {} bytes em {} parte(s)", r.vessel(), cached.version(), player.getName().getString(),
                cached.bytes().length, parts.size());
    }

    /** O casco a mandar para o pedido: o guardado (mesmo velho, enquanto o novo é varrido) ou null se ainda não há (o pedido espera a varredura ou o cliente pede de novo). */
    private static @Nullable Cached hullOf(MinecraftServer server, Request request, long now) {
        UUID vessel = request.vessel();
        Cached cached = CACHE.get(vessel);
        if (isShip(vessel)) {
            int shipId = (int) vessel.getLeastSignificantBits();
            if (cached != null && now - cached.builtTick() <= SHIP_REFRESH_TICKS) {
                return cached;
            }
            Building current = building;
            if (current == null) {
                ShipRecord ship = ShipRegistry.get(server).byId(shipId);
                ServerLevel yard = ShipYard.level(server);
                if (ship == null || yard == null || !chunksLoaded(yard, ship.box())) {
                    return cached;
                }
                current = startBuild(vessel, yard, ship);
                building = current;
            }
            if (cached == null) {
                current.wait(request);       // sem casco antigo para mandar: espera a varredura (esta ou a que vem depois dela)
            }
            return cached;
        }
        net.minecraft.world.entity.Entity entity = null;
        ServerLevel space = TravelTransfers.findSpace(server);
        if (space != null) {
            entity = space.getEntity(vessel);
        }
        if (!(entity instanceof RocketEntity rocket)) {
            return cached;
        }
        int version = rocketVersion(rocket);
        if (cached != null && cached.version() == version) {
            return cached;
        }
        Cached built = new Cached(version, rocketHull(rocket).encode(), now);
        CACHE.put(vessel, built);
        return built;
    }

    /** O casco do foguete, do retrato dele (pivô no centro da caixa). */
    static VesselHull rocketHull(RocketEntity rocket) {
        RocketPortrait p = rocket.portrait();
        return VesselHullBuilder.build(p.sizeX, p.sizeY, p.sizeZ, (x, y, z) -> rgb(p.get(x, y, z)), p.sizeX / 2.0F, p.sizeY / 2.0F, p.sizeZ / 2.0F);
    }

    static boolean isShip(UUID vessel) {
        return vessel.getMostSignificantBits() == VesselEntry.shipUuid(0).getMostSignificantBits();
    }

    /** Todos os chunks da caixa estão carregados? */
    private static boolean chunksLoaded(ServerLevel yard, ShipYard.Box box) {
        for (int cx = box.chunkMinX(); cx <= box.chunkMaxX(); cx++) {
            for (int cz = box.chunkMinZ(); cz <= box.chunkMaxZ(); cz++) {
                if (yard.getChunkSource().getChunkNow(cx, cz) == null) {
                    return false;
                }
            }
        }
        return true;
    }

    /** A varredura (em passos) dos blocos da caixa da nave, com o pivô no centro. */
    private static VesselHullScan scanOf(ServerLevel yard, ShipYard.Box box) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        return new VesselHullScan(box.sizeX(), box.sizeY(), box.sizeZ(),
                (x, y, z) -> rgb(yard.getBlockState(pos.set(box.minX() + x, box.minY() + y, box.minZ() + z))),
                box.sizeX() / 2.0F, box.sizeY() / 2.0F, box.sizeZ() / 2.0F, VesselHullBuilder.MAX_BLOCKS);
    }

    private static Building startBuild(UUID vessel, ServerLevel yard, ShipRecord ship) {
        SpaceHorizons.LOGGER.info("[vessel] varredura do casco da nave {} começou (caixa {}x{}x{})", ship.id(), ship.sizeX(), ship.sizeY(), ship.sizeZ());
        return new Building(vessel, ship, scanOf(yard, ship.box()));
    }

    /** Um lote da varredura em andamento, dentro do orçamento de tempo por tick; descarta se a nave mudou, sumiu ou perdeu chunk. */
    private static void advanceBuild(MinecraftServer server) {
        Building b = building;
        if (b == null) {
            return;
        }
        ShipRecord ship = ShipRegistry.get(server).byId(b.shipId);
        ServerLevel yard = ShipYard.level(server);
        if (ship == null || yard == null || !b.sameShip(ship) || !chunksLoaded(yard, ship.box())) {
            SpaceHorizons.LOGGER.info("[vessel] varredura do casco da nave {} descartada (a nave mudou, sumiu ou há chunk descarregado) após {} tick(s)", b.shipId,
                    b.ticks);
            building = null;
            requeue(b);
            return;
        }
        long t0 = System.nanoTime();
        ConversionBudget budget = new ConversionBudget(Integer.MAX_VALUE, ConversionBudget.millisPerTick(), System::nanoTime);
        boolean done = b.scan.step(budget::exhausted);
        VesselHull hull = null;
        byte[] bytes = null;
        if (done) {
            hull = b.scan.result();
            bytes = hull.encode();
        }
        double ms = (System.nanoTime() - t0) / 1.0e6;
        b.ticks++;
        b.tickMs.add(ms);
        b.totalMs += ms;
        b.maxTickMs = Math.max(b.maxTickMs, ms);
        if (!done) {
            return;
        }
        building = null;
        lastShipBuildMs = b.totalMs;
        lastShipMaxTickMs = b.maxTickMs;
        lastShipBuildTicks = b.ticks;
        lastShipTickMs = b.tickMs.toDoubleArray();
        lastShipHullCells = hull.cellCount();
        lastShipHullBytes = bytes.length;
        SpaceHorizons.LOGGER.info("[vessel] casco da nave {}: {} células de casco (escala {}) de uma caixa {}x{}x{}, {} bytes, {} ms de trabalho em {} tick(s), no máximo {} ms num tick",
                b.shipId, hull.cellCount(), hull.scale, ship.sizeX(), ship.sizeY(), ship.sizeZ(), bytes.length, String.format(Locale.ROOT, "%.1f", b.totalMs), b.ticks,
                String.format(Locale.ROOT, "%.1f", b.maxTickMs));
        Cached old = CACHE.get(b.vessel);
        long now = server.overworld().getGameTime();
        CACHE.put(b.vessel, new Cached(old == null ? 1 : old.version() + 1, bytes, now));
        requeue(b);
    }

    /** Devolve à frente da fila os pedidos que esperavam a varredura. */
    private static void requeue(Building b) {
        while (!b.waiting.isEmpty()) {
            Request r = b.waiting.pollLast();
            if (!QUEUE.contains(r)) {
                QUEUE.addFirst(r);
            }
        }
    }

    /** O casco da nave lida dos blocos do estaleiro, de uma vez só (uso de dev); null se algum chunk da caixa não está carregado. */
    static @Nullable VesselHull buildShip(ServerLevel yard, ShipRecord ship) {
        ShipYard.Box box = ship.box();
        if (!chunksLoaded(yard, box)) {
            return null;
        }
        VesselHullScan scan = scanOf(yard, box);
        scan.step(() -> false);
        return scan.result();
    }

    /** A cor RGB (não zero) de um bloco para o casco, ou 0 para ar e líquido. */
    static int rgb(BlockState state) {
        if (state.isAir() || !state.getFluidState().isEmpty() && state.getBlock() instanceof net.minecraft.world.level.block.LiquidBlock) {
            return 0;
        }
        int col = state.getMapColor(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).col & 0xFFFFFF;
        return col == 0 ? 0x8A8A92 : col;
    }

    static void reset() {
        CACHE.clear();
        QUEUE.clear();
        building = null;
    }
}
