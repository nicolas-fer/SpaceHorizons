package com.spacehorizons.worldgen;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

import com.spacehorizons.SpaceHorizons;
import com.spacehorizons.planet.geometry.CubeGeometry;
import com.spacehorizons.planet.geometry.Crossing;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;

/**
 * A travessia de aresta do cubo-esfera para jogadores (spike F1 de {@code docs/PLANO_CUBO_ESFERA.md}): quem passa da aresta da
 * própria face é levado, no mesmo tick, ao mesmo ponto da esfera na face vizinha, com a velocidade e o olhar girados pelo
 * quadro local, de modo que o olhar e o céu seguem contínuos no corpo-fixo (D3). O corpo da travessia é o da costura em X do
 * cilindro ({@link PlanetWrap}) generalizado para 12 arestas e 8 cantos.
 *
 * Perto da aresta (a menos de {@link #PRELOAD_DISTANCE} blocos) o destino é segurado por tickets de chunk, renovados a cada
 * {@link #PRELOAD_INTERVAL} ticks, para estar gerado quando o jogador chegar. Cada travessia imprime a linha
 * {@code CRUZAMENTO face a → b} no log e fica em {@link #events()} (o autoteste lê dali). Só jogadores a pé: veículos e
 * foguetes são da F3.
 */
public final class FaceCrossing {
    /** Distância até a aresta (blocos) a partir da qual o destino é pré-carregado. */
    public static final int PRELOAD_DISTANCE = 800;
    /** Ticks entre as renovações do ticket de pré-carga. */
    static final int PRELOAD_INTERVAL = 10;
    /** Duração do ticket; renovado a cada PRELOAD_INTERVAL, então expira logo depois que o jogador se afasta. */
    private static final TicketType PRELOAD = new TicketType(100L, TicketType.FLAG_LOADING);
    private static final int MAX_PRELOAD_RADIUS = 10;
    private static final int MAX_EVENTS = 512;

    /** Quantos ticks seguidos cada jogador passou na zona fantasma. */
    private static final Map<UUID, Integer> GHOST_TICKS = new ConcurrentHashMap<>();
    private static final AtomicInteger MAX_GHOST_TICKS = new AtomicInteger();
    private static final List<Event> EVENTS = new CopyOnWriteArrayList<>();

    /** Uma travessia: onde, quando e quanto o olhar girou. */
    public record Event(long gameTime, UUID player, int fromFace, int toFace, double fromX, double fromZ, double toX, double toZ,
            float yawBefore, float yawAfter, double turnDegrees, int ghostTicks, boolean destinationLoaded) {
    }

    private FaceCrossing() {
    }

    /** As travessias desde o início (ou desde {@link #reset()}), da mais antiga para a mais nova. */
    public static List<Event> events() {
        return List.copyOf(EVENTS);
    }

    /** Maior número de ticks seguidos que algum jogador passou na zona fantasma. */
    public static int maxGhostTicks() {
        return MAX_GHOST_TICKS.get();
    }

    /** Esquece as travessias e os contadores (começo de um autoteste). */
    public static void reset() {
        EVENTS.clear();
        GHOST_TICKS.clear();
        MAX_GHOST_TICKS.set(0);
    }

    static void onLevelTick(ServerLevel level, CubeGeometry geometry) {
        boolean preload = level.getGameTime() % PRELOAD_INTERVAL == 0;
        int radius = Math.min(MAX_PRELOAD_RADIUS, level.getServer().getPlayerList().getViewDistance());
        for (ServerPlayer player : level.players()) {
            if (player.isPassenger() || player.isRemoved()) {
                continue; // veículos e foguetes: F3
            }
            double x = player.getX();
            double z = player.getZ();
            if (geometry.isGhost(x, z)) {
                int ticks = GHOST_TICKS.merge(player.getUUID(), 1, Integer::sum);
                MAX_GHOST_TICKS.accumulateAndGet(ticks, Math::max);
            } else {
                GHOST_TICKS.remove(player.getUUID());
            }
            Crossing crossing = geometry.crossing(x, z);
            if (crossing != null) {
                cross(level, player, crossing, geometry);
            } else if (preload) {
                preload(level, player, geometry, radius);
            }
        }
    }

    private static void cross(ServerLevel level, ServerPlayer player, Crossing c, CubeGeometry geometry) {
        double fromX = player.getX();
        double fromZ = player.getZ();
        float yawBefore = player.getYRot();
        Vec3 velocity = player.getDeltaMovement();
        double[] v = {velocity.x, velocity.z};
        c.rotate(v[0], v[1], v);
        float yawAfter = c.rotateYaw(yawBefore);
        ChunkPos destination = new ChunkPos((int) Math.floor(c.x()) >> 4, (int) Math.floor(c.z()) >> 4);
        boolean loaded = level.getChunkSource().getChunkNow(destination.x(), destination.z()) != null;
        int ghostTicks = GHOST_TICKS.getOrDefault(player.getUUID(), 0);
        // posição e olhar absolutos, com a velocidade já girada: o cliente aplica tudo junto
        player.connection.teleport(new PositionMoveRotation(new Vec3(c.x(), player.getY(), c.z()),
                new Vec3(v[0], velocity.y, v[1]), yawAfter, player.getXRot()), Set.<Relative>of());
        GHOST_TICKS.remove(player.getUUID());
        Event event = new Event(level.getGameTime(), player.getUUID(), c.fromFace(), c.toFace(), fromX, fromZ, c.x(), c.z(),
                yawBefore, yawAfter, c.turnDegrees(), ghostTicks, loaded);
        EVENTS.add(event);
        if (EVENTS.size() > MAX_EVENTS) {
            EVENTS.remove(0);
        }
        SpaceHorizons.LOGGER.info("[CUBO] CRUZAMENTO face {} → {}: ({}, {}) → ({}, {}), yaw {} → {} (giro {}°), zona fantasma {} tick(s), "
                + "chunk do destino carregado: {}", c.fromFace(), c.toFace(), fmt(fromX), fmt(fromZ), fmt(c.x()), fmt(c.z()),
                fmt(yawBefore), fmt(yawAfter), fmt(c.turnDegrees()), ghostTicks, loaded);
    }

    private static void preload(ServerLevel level, ServerPlayer player, CubeGeometry geometry, int radius) {
        List<double[]> targets = geometry.crossingTargets(player.getX(), player.getZ(), PRELOAD_DISTANCE);
        List<ChunkPos> seen = new ArrayList<>(targets.size());
        for (double[] t : targets) {
            ChunkPos pos = new ChunkPos((int) Math.floor(t[0]) >> 4, (int) Math.floor(t[1]) >> 4);
            if (!seen.contains(pos)) {
                seen.add(pos);
                level.getChunkSource().addTicketWithRadius(PRELOAD, pos, radius);
            }
        }
    }

    private static String fmt(double value) {
        return String.format(java.util.Locale.ROOT, "%.2f", value);
    }
}
