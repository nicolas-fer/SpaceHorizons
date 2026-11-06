package com.spacehorizons.dh;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;

import com.seibel.distanthorizons.api.DhApi;
import com.seibel.distanthorizons.api.enums.worldGeneration.EDhApiDistantGeneratorMode;
import com.seibel.distanthorizons.api.enums.worldGeneration.EDhApiWorldGenerationStep;
import com.seibel.distanthorizons.api.enums.worldGeneration.EDhApiWorldGeneratorReturnType;
import com.seibel.distanthorizons.api.interfaces.block.IDhApiBiomeWrapper;
import com.seibel.distanthorizons.api.interfaces.block.IDhApiBlockStateWrapper;
import com.seibel.distanthorizons.api.interfaces.override.worldGenerator.IDhApiWorldGenerator;
import com.seibel.distanthorizons.api.interfaces.world.IDhApiLevelWrapper;
import com.seibel.distanthorizons.api.objects.data.DhApiTerrainDataPoint;
import com.seibel.distanthorizons.api.objects.data.IDhApiFullDataSource;

import com.spacehorizons.SpaceHorizons;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;

/**
 * Gerador de LOD das dimensões sem terreno (espaço e estaleiro, ver {@link DhLodPolicy}). Não amostra terreno nem gera chunk
 * vanilla: marca cada coluna como ar com luz do céu, o que o DH conta como "já gerado". Um dado deixado sem preencher faria o
 * DH pedir a mesma região sem parar (visto: ~10 mil pedidos em 15 s).
 */
final class EmptyLodGenerator implements IDhApiWorldGenerator {
    /** Quantos pedidos de geração o DH fez a geradores vazios (diagnóstico do autoteste). */
    static final AtomicLong REQUESTS = new AtomicLong();
    private static final int FULL_SKY_LIGHT = 15;

    private final IDhApiLevelWrapper levelWrapper;
    private final Level level;
    private volatile IDhApiBlockStateWrapper air;
    private volatile IDhApiBiomeWrapper biome;

    EmptyLodGenerator(IDhApiLevelWrapper levelWrapper, Level level) {
        this.levelWrapper = levelWrapper;
        this.level = level;
    }

    /** O mesmo teto do gerador dos corpos: sem isto cada pedido grosso vira centenas de pedidos de colunas de 1 bloco, todas de ar. */
    @Override
    public byte getLargestDataDetailLevel() {
        return PlanetLodGenerator.LARGEST_DETAIL;
    }

    @Override
    public EDhApiWorldGeneratorReturnType getReturnType() {
        return EDhApiWorldGeneratorReturnType.API_DATA_SOURCES;
    }

    @Override
    public CompletableFuture<Void> generateLod(int chunkX, int chunkZ, int sectionX, int sectionZ, byte detailLevel,
            IDhApiFullDataSource dataSource, EDhApiDistantGeneratorMode mode, ExecutorService executor,
            Consumer<IDhApiFullDataSource> resultConsumer) {
        REQUESTS.incrementAndGet();
        return CompletableFuture.runAsync(() -> {
            if (air == null || biome == null) {
                // vários fios do DH chegam juntos: sem o bloqueio um deles via o ar pronto e o bioma ainda nulo (NPE "Biome wrapper shouldn't be null", visto em Ceres)
                synchronized (this) {
                    if (biome == null) {
                        ResourceKey<Biome> key = ResourceKey.create(Registries.BIOME,
                                Identifier.fromNamespaceAndPath(SpaceHorizons.MODID, "space"));
                        Holder<Biome> holder = level.registryAccess().lookupOrThrow(Registries.BIOME).getOrThrow(key);
                        biome = DhApi.Delayed.wrapperFactory.getBiomeWrapper(new Object[] {holder}, levelWrapper);
                    }
                    if (air == null) {
                        air = DhApi.Delayed.wrapperFactory.getBlockStateWrapper(new Object[] {Blocks.AIR.defaultBlockState()}, levelWrapper);
                    }
                }
            }
            // uma coluna de ar só para o pedido inteiro: o ponto é imutável (campos final) e o DH não guarda a lista (setApiDataPointColumn a converte
            // em longs empacotados; com um ponto só nem a reordena), então reaproveitar a mesma lista nas ~4.000 colunas não aloca nada por coluna
            List<DhApiTerrainDataPoint> column = List.of(DhApiTerrainDataPoint.create(detailLevel, 0, FULL_SKY_LIGHT, 0,
                    level.getHeight(), air, biome));
            int width = dataSource.getWidthInDataColumns();
            for (int i = 0; i < width; i++) {
                for (int j = 0; j < width; j++) {
                    dataSource.setApiDataPointColumn(i, j, EDhApiWorldGenerationStep.SURFACE, column);
                }
            }
        }, executor).thenRun(() -> resultConsumer.accept(dataSource));
    }

    @Override
    public void preGeneratorTaskStart() {
        // nada a preparar
    }

    @Override
    public void close() {
        // nada a liberar
    }
}
