package com.spacehorizons.client.planetmesh;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.atomic.AtomicLong;

import com.spacehorizons.SpaceHorizons;
import com.spacehorizons.planet.PlanetDefinition;
import com.spacehorizons.planet.PlanetTerrain;
import com.spacehorizons.planet.PlanetTerrains;

import org.jspecify.annotations.Nullable;

/**
 * Monta a faixa de LOD em segundo plano, como {@link PlanetMeshBuilder}: uma tarefa por vez, com buffers reaproveitados. A cada tarefa escolhe os blocos, calcula até {@link #BATCH} dos que faltam e empacota tudo num
 * buffer só. O que ainda falta fica para a próxima tarefa, e o render thread segue pedindo enquanto houver pendência. O cache de blocos só é tocado pelo worker.
 */
final class LodBandBuilder {
    /** Blocos calculados por tarefa: o suficiente para encher a vista em poucas tarefas sem atrasar o bloco seguinte a sair. */
    static final int BATCH = 48;
    /** Blocos guardados. Cada um custa ~20 KB de heap. */
    static final int CACHE_PATCHES = 1500;

    record Request(PlanetDefinition planet, double camX, double height, double camZ, double radius, PlanetMeshGeometry.Palette palette, int mapVersion, int detailVersion) {
    }

    /** {@code pending}: quantos blocos ainda faltam calcular para a vista desta tarefa. */
    record Built(Request request, ByteBuffer vertices, int patches, int pending) {
    }

    private final ExecutorService worker = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "SpaceHorizons-LodBand");
        thread.setDaemon(true);
        thread.setPriority(Thread.NORM_PRIORITY - 1);
        return thread;
    });
    private final ForkJoinPool pool = new ForkJoinPool(Math.max(1, Math.min(4, Runtime.getRuntime().availableProcessors() / 4)));
    private final Map<LodPlan.Key, LodPatch> cache = new LinkedHashMap<>(256, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<LodPlan.Key, LodPatch> eldest) {
            return size() > CACHE_PATCHES;
        }
    };
    private final ByteBuffer vertexBytes = ByteBuffer.allocateDirect(LodPlan.MAX_PATCHES * LodPatch.VERTICES * LodPatch.VERTEX_BYTES).order(ByteOrder.nativeOrder());
    private final AtomicLong computed = new AtomicLong();
    private final AtomicLong computeNanos = new AtomicLong();
    private @Nullable PlanetDefinition cachePlanet;
    private int cacheMap;
    private int cacheDetail;
    /** Blocos calculados antes dos últimos dados do terreno: seguem na tela, e são refeitos aos poucos, sem abrir buraco a cada tile novo. */
    private final java.util.Set<LodPlan.Key> stale = new java.util.HashSet<>();

    private volatile boolean busy;
    private volatile @Nullable Built ready;

    boolean isIdle() {
        return !busy;
    }

    void submit(Request request) {
        busy = true;
        worker.execute(() -> {
            try {
                ready = build(request);
            } catch (Throwable t) {
                SpaceHorizons.LOGGER.error("Falha ao gerar a faixa de LOD", t);
                busy = false;
            }
        });
    }

    @Nullable Built poll() {
        Built built = ready;
        ready = null;
        return built;
    }

    void release() {
        busy = false;
    }

    /** Blocos calculados e o tempo de thread gasto, desde o início do jogo. */
    String stats() {
        return computed.get() + " blocos, " + computeNanos.get() / 1_000_000L + " ms de thread";
    }

    private Built build(Request request) {
        if (request.planet() != cachePlanet || request.mapVersion() != cacheMap) {
            cache.clear();
            stale.clear();
            cachePlanet = request.planet();
            cacheMap = request.mapVersion();
            cacheDetail = request.detailVersion();
        } else if (request.detailVersion() != cacheDetail) {
            stale.addAll(cache.keySet());
            cacheDetail = request.detailVersion();
        }
        List<LodPlan.Key> emit = new ArrayList<>();
        List<LodPlan.Key> missing = new ArrayList<>();
        LodPlan.select(request.camX(), request.height(), request.camZ(), request.radius(), this::cached, emit, missing);
        // o que falta primeiro; depois, na vista, o que está velho
        List<LodPlan.Key> work = new ArrayList<>(missing.subList(0, Math.min(BATCH, missing.size())));
        for (int i = 0; i < emit.size() && work.size() < BATCH; i++) {
            if (stale.contains(emit.get(i))) {
                work.add(emit.get(i));
            }
        }
        if (!work.isEmpty()) {
            compute(request, work);
            stale.removeAll(work);
            emit.clear();
            missing.clear();
            LodPlan.select(request.camX(), request.height(), request.camZ(), request.radius(), this::cached, emit, missing);
        }
        int staleInView = 0;
        for (LodPlan.Key key : emit) {
            if (stale.contains(key)) {
                staleInView++;
            }
        }
        stale.retainAll(cache.keySet());
        vertexBytes.clear();
        for (LodPlan.Key key : emit) {
            cache.get(key).write(vertexBytes, Math.rint(request.camX()), Math.rint(request.camZ()));
        }
        vertexBytes.flip();
        return new Built(request, vertexBytes, emit.size(), missing.size() + staleInView);
    }

    /** Pelo {@code get}, e não pelo {@code containsKey}: renova o uso também dos pais divididos, que não são desenhados. Sem isso a raiz era o bloco mais velho do cache cheio, saía, e a vista ficava vazia. */
    private boolean cached(LodPlan.Key key) {
        return cache.get(key) != null;
    }

    private void compute(Request request, List<LodPlan.Key> keys) {
        long start = System.nanoTime();
        PlanetTerrain terrain = PlanetTerrains.get(request.planet());
        Map<LodPlan.Key, LodPatch> done = new ConcurrentHashMap<>();
        try {
            pool.submit(() -> keys.parallelStream().forEach(key -> done.put(key, LodPatch.compute(key, terrain, request.palette())))).get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("faixa de LOD interrompida", e);
        } catch (ExecutionException e) {
            throw new IllegalStateException("falha ao calcular a faixa de LOD", e.getCause());
        }
        cache.putAll(done);
        computed.addAndGet(done.size());
        computeNanos.addAndGet((System.nanoTime() - start) * pool.getParallelism());
    }
}
