package com.spacehorizons.network;

import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import com.spacehorizons.SpaceHorizons;
import com.spacehorizons.planet.PlanetDefinition;
import com.spacehorizons.planet.PlanetTerrain;
import com.spacehorizons.planet.PlanetTerrains;
import com.spacehorizons.planet.Planets;
import com.spacehorizons.planet.map.PlanetMap;
import com.spacehorizons.planet.map.PlanetMapTerrain;
import com.spacehorizons.planet.map.TerrainTilePlanner;
import com.spacehorizons.planet.map.TerrainTiles;

import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

/**
 * O cliente da pirâmide de dados do terreno: a cada meio segundo calcula os tiles que quer em volta da câmera e pede os que faltam; o que chega entra no terreno de longe do planeta, e a vista de longe se
 * reconstrói no máximo uma vez por segundo. Guarda até {@link #MAX_TILES} tiles na memória e solta primeiro os mais antigos fora do que se quer.
 */
@EventBusSubscriber(modid = SpaceHorizons.MODID, value = Dist.CLIENT)
public final class TerrainTileClient {
    /** ~20 KiB por tile: uns 40 MiB no total. */
    static final int MAX_TILES = 2_000;
    private static final int REQUEST_TICKS = 10;
    private static final int DETAIL_TICKS = 20;

    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "SpaceHorizons-TerrainTileReceive");
        thread.setDaemon(true);
        thread.setPriority(Thread.NORM_PRIORITY - 1);
        return thread;
    });

    private static volatile int session;
    private static volatile boolean dirty;
    /** Só a thread principal: a ordem de chegada, para soltar os mais antigos. */
    private static final Deque<Long> ARRIVALS = new ArrayDeque<>();
    private static List<Long> lastRequest = List.of();
    private static long ticks;

    /** Diagnóstico do autoteste: tiles recebidos nesta sessão. */
    public static volatile long received;

    private TerrainTileClient() {
    }

    @SubscribeEvent
    static void onRegisterHandlers(RegisterClientPayloadHandlersEvent event) {
        event.register(TerrainTileNetwork.Tile.TYPE, (payload, context) -> {
            int startedIn = session;
            WORKER.execute(() -> accept(payload, startedIn));
        });
    }

    private static void accept(TerrainTileNetwork.Tile payload, int startedIn) {
        try {
            Identifier id = Identifier.tryParse(payload.planet());
            PlanetDefinition planet = id == null ? null : Planets.byId(id).orElse(null);
            if (planet == null || startedIn != session || !(PlanetTerrains.get(planet) instanceof PlanetMapTerrain terrain)) {
                return;
            }
            TerrainTiles.Tile tile = TerrainTiles.Tile.deserialize(payload.key(), payload.data());
            terrain.tilesOrCreate().put(tile);
            received++;
            dirty = true;
            Minecraft.getInstance().execute(() -> ARRIVALS.add(payload.key()));
        } catch (IOException | RuntimeException e) {
            SpaceHorizons.LOGGER.error("Tile de terreno recebido está inválido", e);
        }
    }

    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        ticks++;
        if (mc.level == null || mc.player == null || ticks % REQUEST_TICKS != 0) {
            return;
        }
        PlanetDefinition planet = Planets.forLevel(mc.level).orElse(null);
        if (planet == null) {
            return;
        }
        PlanetTerrain terrain = PlanetTerrains.get(planet);
        if (!(terrain instanceof PlanetMapTerrain mapTerrain) || !mapTerrain.hasMap()) {
            return;
        }
        PlanetMap map = mapTerrain.map();
        if (map == null) {
            return;
        }
        TerrainTiles tiles = mapTerrain.tilesOrCreate();
        int maxLat = planet.maxLatitudeBlocks();
        boolean cube = map.isCube();
        List<Long> wanted = TerrainTilePlanner.wanted(mc.player.getX(), mc.player.getZ(), (x, z, out) -> {
            if (!cube && Math.abs(z) > maxLat) {
                return false;
            }
            map.canonical(x, z, out);
            return true;
        });
        List<Long> missing = new ArrayList<>();
        for (long key : wanted) {
            if (!tiles.contains(key)) {
                missing.add(key);
                if (missing.size() == TerrainTileNetwork.MAX_REQUEST) {
                    break;
                }
            }
        }
        if (!missing.equals(lastRequest)) {
            lastRequest = missing;
            ClientPacketDistributor.sendToServer(new TerrainTileNetwork.Request(planet.id().toString(), missing));
        }
        evict(tiles, new HashSet<>(wanted));
        if (dirty && ticks % DETAIL_TICKS == 0) {
            dirty = false;
            mapTerrain.touchDetail();
        }
    }

    private static void evict(TerrainTiles tiles, Set<Long> wanted) {
        for (int i = ARRIVALS.size(); i > 0 && tiles.count() > MAX_TILES; i--) {
            long key = ARRIVALS.poll();
            if (wanted.contains(key)) {
                ARRIVALS.add(key);
            } else {
                tiles.remove(key);
            }
        }
    }

    /** Só autoteste: esquece os tiles da memória, para a próxima leva vir do cache em disco do servidor. */
    public static void forgetAll() {
        for (PlanetDefinition planet : Planets.ALL) {
            if (PlanetTerrains.get(planet) instanceof PlanetMapTerrain terrain) {
                terrain.setTiles(null);
            }
        }
        ARRIVALS.clear();
        lastRequest = List.of();
    }

    @SubscribeEvent
    static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        session++;
        forgetAll();
        received = 0;
    }
}
