package com.spacehorizons.client.devtest;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import com.seibel.distanthorizons.api.DhApi;
import com.seibel.distanthorizons.api.interfaces.world.IDhApiLevelWrapper;
import com.seibel.distanthorizons.api.objects.DhApiResult;
import com.seibel.distanthorizons.api.objects.data.DhApiTerrainDataPoint;
import com.spacehorizons.SpaceHorizons;
import com.spacehorizons.planet.PlanetTerrain;
import com.spacehorizons.planet.PlanetTerrains;
import com.spacehorizons.planet.Planets;

import net.minecraft.client.Minecraft;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Medida do autoteste {@code lod}: numa grade em volta do jogador, compara a altura de longe com a verdadeira (a do gerador de chunks, sem gerar chunks), para a superfície que o DH
 * guardou e para o mapa do planeta. A superfície inclui a água, como a vista de longe. Só mede: decide se a superfície bruta do DH serve ou se precisa de gerador próprio.
 */
final class LodFidelityDevtest {
    private static final String TAG = "[AUTOTEST] LOD ";

    private LodFidelityDevtest() {
    }

    /** Mede uma grade de {@code n} x {@code n} pontos, com {@code spacing} blocos entre eles, centrada no jogador. Roda num thread próprio: a leitura do DH pode ir ao banco, e o tick não pode parar por causa da medida. */
    static void measure(Minecraft mc, String label, int n, int spacing) {
        int cx = mc.player.getBlockX();
        int cz = mc.player.getBlockZ();
        IDhApiLevelWrapper wrapper = DhApi.Delayed.worldProxy.getSinglePlayerLevel();
        var server = mc.getSingleplayerServer();
        var dimension = mc.level.dimension();
        Thread thread = new Thread(() -> {
            ServerLevel level = server.getLevel(dimension);
            var cache = DhApi.Delayed.terrainRepo.createSoftCache();
            PlanetTerrain map = PlanetTerrains.get(Planets.EARTH);
            int sea = Planets.EARTH.seaLevel();
            var generator = level.getChunkSource().getGenerator();
            var random = level.getChunkSource().randomState();
            List<Integer> dhErrors = new ArrayList<>();
            List<Integer> mapErrors = new ArrayList<>();
            int[] detailCount = new int[16];
            int missing = 0;
            for (int i = 0; i < n; i++) {
                for (int j = 0; j < n; j++) {
                    int x = cx + (i - n / 2) * spacing;
                    int z = cz + (j - n / 2) * spacing;
                    int real = generator.getBaseHeight(x, z, Heightmap.Types.WORLD_SURFACE_WG, level, random) - 1;
                    mapErrors.add(Math.max(map.surfaceHeight(x, z), sea) - real);
                    DhApiResult<DhApiTerrainDataPoint[]> column = wrapper == null ? null : DhApi.Delayed.terrainRepo.getColumnDataAtBlockPos(wrapper, x, z, cache);
                    int top = Integer.MIN_VALUE;
                    int detail = 0;
                    if (column != null && column.success && column.payload != null) {
                        for (DhApiTerrainDataPoint point : column.payload) {
                            if (point != null && !point.blockStateWrapper.isAir() && point.topYBlockPos > top) {
                                top = point.topYBlockPos;
                                detail = point.detailLevel;
                            }
                        }
                    }
                    if (top == Integer.MIN_VALUE) {
                        missing++;
                    } else {
                        // o repositório do DH já devolve o Y absoluto (medido: com a conversão de minY o erro era 64 em toda a grade)
                        dhErrors.add(top - 1 - real);
                        detailCount[Math.min(detail, 15)]++;
                    }
                }
            }
            StringBuilder details = new StringBuilder();
            for (int d = 0; d < detailCount.length; d++) {
                if (detailCount[d] > 0) {
                    details.append(' ').append(d).append(':').append(detailCount[d]);
                }
            }
            SpaceHorizons.LOGGER.info("{}{}: grade {}x{} a cada {} blocos | DH {} | sem dado no DH {} | detalhe do DH{} | mapa {}", TAG, label, n, n, spacing, summary(dhErrors), missing, details,
                    summary(mapErrors));
        }, "SpaceHorizons-LodFidelity");
        thread.setDaemon(true);
        thread.start();
    }

    /**
     * Fase F0 da pirâmide ({@code docs/PLANO_PIRAMIDE_TERRENO.md}): nós por segundo do gerador real, em volta do jogador e em pontos sempre novos (o gerador guarda cache), com 1 e 4 threads, só com a
     * altura e com a altura mais um bioma. Roda fora do tick; o resultado vai ao log e {@code done} avisa o autoteste.
     */
    static void rate(Minecraft mc, java.util.concurrent.atomic.AtomicBoolean done) {
        int cx = mc.player.getBlockX();
        int cz = mc.player.getBlockZ();
        var server = mc.getSingleplayerServer();
        var dimension = mc.level.dimension();
        Thread thread = new Thread(() -> {
            ServerLevel level = server.getLevel(dimension);
            var generator = level.getChunkSource().getGenerator();
            var random = level.getChunkSource().randomState();
            int[] offset = {0};
            for (int threads : new int[] {1, 4}) {
                for (boolean biome : new boolean[] {false, true}) {
                    int perThread = threads == 1 ? 1500 : 1000;
                    int base = offset[0]++ * 4000;
                    long start = System.nanoTime();
                    java.util.stream.IntStream.range(0, threads).parallel().forEach(t -> {
                        var resolver = generator.getBiomeSource().createUncachedResolver(random);
                        for (int i = 0; i < perThread; i++) {
                            int x = cx + base + t * 37 + (i % 40) * 40;
                            int z = cz + base + t * 41 + (i / 40) * 40;
                            int surface = generator.getBaseHeight(x, z, Heightmap.Types.WORLD_SURFACE_WG, level, random);
                            generator.getBaseHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG, level, random);
                            if (biome) {
                                resolver.getNoiseBiome(x >> 2, surface >> 2, z >> 2);
                            }
                        }
                    });
                    double seconds = (System.nanoTime() - start) / 1.0e9;
                    SpaceHorizons.LOGGER.info("{}taxa: {} threads, {}: {} nós/s no total ({} ms por tile de 33x33 no total das threads)", TAG, threads, biome ? "altura e bioma" : "só altura",
                            Math.round(threads * perThread / seconds), Math.round(33 * 33 * seconds * 1000.0 / (threads * perThread)));
                }
            }
            done.set(true);
        }, "SpaceHorizons-LodRate");
        thread.setDaemon(true);
        thread.start();
    }

    /** Erro de altura em blocos: mediana e percentil 90 do valor absoluto, e os extremos com sinal (positivo: a vista de longe está acima do real). */
    private static String summary(List<Integer> errors) {
        if (errors.isEmpty()) {
            return "sem amostras";
        }
        List<Integer> absolute = new ArrayList<>();
        for (int error : errors) {
            absolute.add(Math.abs(error));
        }
        Collections.sort(absolute);
        return String.format(Locale.ROOT, "erro mediano %d, p90 %d, de %d a %d (%d amostras)", absolute.get(absolute.size() / 2), absolute.get(absolute.size() * 9 / 10), Collections.min(errors),
                Collections.max(errors), errors.size());
    }
}
