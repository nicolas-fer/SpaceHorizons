package com.spacehorizons.client.devtest;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import com.spacehorizons.SpaceHorizons;
import com.spacehorizons.planet.PlanetTerrain;
import com.spacehorizons.planet.PlanetTerrains;
import com.spacehorizons.planet.Planets;
import com.spacehorizons.planet.map.PlanetMapBaker;
import com.spacehorizons.planet.map.PlanetMapTerrain;
import com.spacehorizons.planet.map.TerrainTiles;

import net.minecraft.client.Minecraft;
import net.minecraft.server.level.ServerLevel;

/**
 * Fase F1 da pirâmide de dados ({@code docs/PLANO_PIRAMIDE_TERRENO.md}, {@code -PshOnly=lodtiles}): prova sem rede nem disco. Calcula, em background e pelo gerador real, 8 x 8 tiles de cada nível em volta
 * do jogador e os entrega de uma vez ao terreno da Terra. Só faz sentido em integrado, onde cliente e servidor dividem o terreno.
 */
final class TerrainTilesDevtest {
    private static final String TAG = "[AUTOTEST] LOD ";
    private static final int THREADS = 8;
    private static final int HALF = 4;

    private TerrainTilesDevtest() {
    }

    static void build(Minecraft mc, AtomicBoolean done) {
        double cx = mc.player.getX();
        double cz = mc.player.getZ();
        var server = mc.getSingleplayerServer();
        var dimension = mc.level.dimension();
        Thread thread = new Thread(() -> {
            ServerLevel level = server.getLevel(dimension);
            PlanetMapBaker baker = new PlanetMapBaker(Planets.EARTH, level.getChunkSource().getGenerator(), level.getChunkSource().randomState(), level.getMinY(), level.getHeight());
            List<TerrainTiles.Tile> tiles = new ArrayList<>();
            for (int l = 1; l <= 4; l++) {
                int size = TerrainTiles.size(l);
                long ox = Math.floorDiv((long) Math.floor(cx), size);
                long oz = Math.floorDiv((long) Math.floor(cz), size);
                for (int i = -HALF; i < HALF; i++) {
                    for (int j = -HALF; j < HALF; j++) {
                        tiles.add(TerrainTiles.create(l, (int) ox + i, (int) oz + j));
                    }
                }
            }
            TerrainTiles result = new TerrainTiles();
            ExecutorService pool = Executors.newFixedThreadPool(THREADS);
            long start = System.nanoTime();
            for (TerrainTiles.Tile tile : tiles) {
                pool.execute(() -> {
                    baker.bakeTile(tile);
                    result.put(tile);
                });
            }
            pool.shutdown();
            try {
                pool.awaitTermination(10, TimeUnit.MINUTES);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            double seconds = (System.nanoTime() - start) / 1.0e9;
            long nodes = (long) tiles.size() * TerrainTiles.NODES * TerrainTiles.NODES;
            SpaceHorizons.LOGGER.info("{}tiles: {} prontos em {} s com {} threads: {} nós/s, {} ms por tile numa thread", TAG, result.count(), String.format(java.util.Locale.ROOT, "%.1f", seconds), THREADS,
                    Math.round(nodes / seconds), Math.round(seconds * 1000.0 * THREADS / tiles.size()));
            PlanetTerrain terrain = PlanetTerrains.get(Planets.EARTH);
            if (terrain instanceof PlanetMapTerrain mapTerrain) {
                mapTerrain.setTiles(result);
            } else {
                SpaceHorizons.LOGGER.error("{}o terreno da Terra não tem mapa: {}", TAG, terrain.getClass().getName());
            }
            done.set(true);
        }, "SpaceHorizons-TerrainTiles");
        thread.setDaemon(true);
        thread.start();
    }
}
