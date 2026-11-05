package com.spacehorizons.planet.map;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

import com.spacehorizons.SpaceHorizons;
import com.spacehorizons.network.TerrainTileNetwork;
import com.spacehorizons.planet.PlanetDefinition;
import com.spacehorizons.planet.PlanetTerrains;
import com.spacehorizons.planet.Planets;
import com.spacehorizons.planet.geometry.PlanetGeometries;
import com.spacehorizons.space.travel.TravelTransfers;

import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import org.jspecify.annotations.Nullable;

/**
 * O servidor da pirâmide de dados do terreno: atende as listas de tiles que os clientes pedem, primeiro pelo cache em disco do mundo e senão pelo gerador real, em poucas threads de baixa prioridade, sem tocar
 * no tick. Serve a qualquer planeta com mapa (gerador vanilla), esteja o jogador nele ou no espaço olhando para ele; os analíticos não precisam, porque a vista de longe já amostra o terreno direto.
 */
@EventBusSubscriber(modid = SpaceHorizons.MODID)
public final class TerrainTileService {
    private static final Object LOCK = new Object();
    /** A fila de cada jogador, em ordem de prioridade: cada lista nova substitui a anterior. */
    private static final Map<UUID, Deque<Job>> QUEUES = new HashMap<>();
    /** Em quem cada tile em andamento vai ser entregue. */
    private static final Map<Job, Set<UUID>> RUNNING = new HashMap<>();
    private static final Deque<UUID> TURNS = new ArrayDeque<>();
    /** O tile entregue há menos que isto ainda está a caminho: a lista do cliente pode citá-lo de novo sem que ele esteja faltando. */
    private static final long IN_TRANSIT_NANOS = 3_000_000_000L;
    /** Quando cada jogador recebeu cada tile, para não mandar de novo o que está a caminho. */
    private static final Map<UUID, Map<Job, Long>> DELIVERED = new HashMap<>();

    private static final List<Thread> WORKERS = new ArrayList<>();
    private static final Map<PlanetDefinition, Source> SOURCES = new HashMap<>();

    /** Diagnóstico do autoteste: tiles lidos do disco e calculados pelo gerador. */
    public static final AtomicLong DISK_HITS = new AtomicLong();
    public static final AtomicLong BAKED = new AtomicLong();

    /** De onde saem os tiles de um planeta do mundo aberto. */
    private record Source(MinecraftServer server, PlanetDefinition planet, PlanetMapBaker baker, Path folder) {
    }

    /** Um tile de um planeta. */
    private record Job(Source source, long key) {
    }

    private TerrainTileService() {
    }

    /** Roda na thread principal do servidor. Pedido inválido (planeta sem mapa, tile fora da pirâmide) é ignorado. */
    public static void request(ServerPlayer player, String planetId, List<Long> keys) {
        Identifier id = Identifier.tryParse(planetId);
        PlanetDefinition planet = id == null ? null : Planets.byId(id).orElse(null);
        MinecraftServer server = player.level().getServer();
        if (planet == null || server == null || PlanetTerrains.map(planet) == null) {
            return;
        }
        ServerLevel level = TravelTransfers.findLevel(server, planet);
        if (level == null) {
            return;
        }
        synchronized (LOCK) {
            Source source = SOURCES.computeIfAbsent(planet, p -> open(level, p));
            Deque<Job> queue = new ArrayDeque<>();
            for (long key : keys) {
                int tileLevel = TerrainTiles.levelOf(key);
                if (tileLevel >= 1 && tileLevel <= TerrainTiles.MAX_LEVEL) {
                    queue.add(new Job(source, key));
                }
            }
            UUID uuid = player.getUUID();
            QUEUES.put(uuid, queue);
            if (!TURNS.contains(uuid)) {
                TURNS.add(uuid);
            }
            startWorkers();
            LOCK.notifyAll();
        }
    }

    private static Source open(ServerLevel level, PlanetDefinition planet) {
        var generator = level.getChunkSource().getGenerator();
        boolean cube = PlanetGeometries.isCube(planet) && PlanetGeometries.isRealBody(planet);
        String fingerprint = Integer.toHexString(java.util.Objects.hash(level.getSeed(), PlanetMapService.fingerprint(generator, planet, cube)));
        Path folder = level.getServer().getWorldPath(LevelResource.DATA).resolve("spacehorizons").resolve("tiles_" + planet.id().getPath()).resolve(fingerprint);
        return new Source(level.getServer(), planet, new PlanetMapBaker(planet, generator, level.getChunkSource().randomState(), level.getMinY(), level.getHeight()), folder);
    }

    private static void startWorkers() {
        if (!WORKERS.isEmpty()) {
            return;
        }
        int threads = Math.max(1, Math.min(4, Runtime.getRuntime().availableProcessors() / 4));
        for (int i = 0; i < threads; i++) {
            Thread thread = new Thread(TerrainTileService::work, "SpaceHorizons-TerrainTile-" + i);
            thread.setDaemon(true);
            thread.setPriority(Thread.MIN_PRIORITY + 1);
            WORKERS.add(thread);
            thread.start();
        }
    }

    private static void work() {
        try {
            while (true) {
                Job job;
                synchronized (LOCK) {
                    job = next();
                    while (job == null) {
                        LOCK.wait();
                        job = next();
                    }
                }
                byte[] data = load(job.source(), job.key());
                Set<UUID> receivers;
                synchronized (LOCK) {
                    receivers = RUNNING.remove(job);
                    if (receivers != null) {
                        long now = System.nanoTime();
                        for (UUID uuid : receivers) {
                            Map<Job, Long> delivered = DELIVERED.computeIfAbsent(uuid, u -> new HashMap<>());
                            delivered.values().removeIf(at -> now - at >= IN_TRANSIT_NANOS);
                            delivered.put(job, now);
                        }
                    }
                }
                if (data != null && receivers != null) {
                    deliver(job, data, receivers);
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /** O próximo tile, um jogador por vez; quem pede um tile já em andamento só entra na entrega. Com o {@link #LOCK}. */
    private static @Nullable Job next() {
        for (int i = TURNS.size(); i > 0; i--) {
            UUID uuid = TURNS.poll();
            Deque<Job> queue = QUEUES.get(uuid);
            if (queue == null) {
                continue;
            }
            TURNS.add(uuid);
            Job job;
            Map<Job, Long> delivered = DELIVERED.get(uuid);
            long now = System.nanoTime();
            while ((job = queue.poll()) != null) {
                Long at = delivered == null ? null : delivered.get(job);
                if (at != null && now - at < IN_TRANSIT_NANOS) {
                    continue;
                }
                Set<UUID> running = RUNNING.get(job);
                if (running == null) {
                    Set<UUID> receivers = new HashSet<>();
                    receivers.add(uuid);
                    RUNNING.put(job, receivers);
                    return job;
                }
                running.add(uuid);
            }
        }
        return null;
    }

    /** Os bytes do tile: do disco ou, sem cache, calculados pelo gerador e gravados. Null se o cálculo falhar. */
    private static byte @Nullable [] load(Source from, long key) {
        Path file = from.folder().resolve(Integer.toString(TerrainTiles.levelOf(key))).resolve(TerrainTiles.ixOf(key) + "_" + TerrainTiles.izOf(key) + ".bin");
        try {
            if (Files.isRegularFile(file)) {
                DISK_HITS.incrementAndGet();
                return Files.readAllBytes(file);
            }
        } catch (IOException e) {
            SpaceHorizons.LOGGER.warn("Tile de terreno ilegível em {}; recalculando", file, e);
        }
        try {
            TerrainTiles.Tile tile = TerrainTiles.create(TerrainTiles.levelOf(key), TerrainTiles.ixOf(key), TerrainTiles.izOf(key));
            from.baker().bakeTile(tile);
            byte[] data = tile.serialize();
            BAKED.incrementAndGet();
            save(file, data);
            return data;
        } catch (RuntimeException e) {
            SpaceHorizons.LOGGER.error("Falha ao calcular o tile de terreno {} de {}", key, from.planet().id(), e);
            return null;
        }
    }

    private static void save(Path file, byte[] data) {
        try {
            Files.createDirectories(file.getParent());
            Path temp = file.resolveSibling(file.getFileName() + "." + Thread.currentThread().threadId() + ".tmp");
            Files.write(temp, data);
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            SpaceHorizons.LOGGER.warn("Não foi possível gravar o tile de terreno em {}", file, e);
        }
    }

    private static void deliver(Job job, byte[] data, Set<UUID> receivers) {
        Source from = job.source();
        // a lista de jogadores é da thread principal
        from.server().execute(() -> {
            TerrainTileNetwork.Tile payload = new TerrainTileNetwork.Tile(from.planet().id().toString(), job.key(), data);
            for (UUID uuid : receivers) {
                ServerPlayer player = from.server().getPlayerList().getPlayer(uuid);
                if (player != null) {
                    PacketDistributor.sendToPlayer(player, payload);
                }
            }
        });
    }

    @SubscribeEvent
    static void onServerStopped(ServerStoppedEvent event) {
        synchronized (LOCK) {
            for (Thread thread : WORKERS) {
                thread.interrupt();
            }
            WORKERS.clear();
            QUEUES.clear();
            RUNNING.clear();
            DELIVERED.clear();
            TURNS.clear();
            SOURCES.clear();
        }
    }
}
