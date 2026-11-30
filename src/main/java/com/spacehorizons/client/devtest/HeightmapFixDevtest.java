package com.spacehorizons.client.devtest;

import java.util.Arrays;

import com.spacehorizons.SpaceHorizons;
import com.spacehorizons.content.ModEntities;
import com.spacehorizons.rocket.RocketEntity;
import com.spacehorizons.worldgen.PlanetHeightmapCheck;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.ChunkEvent;

final class HeightmapFixDevtest {
    private static final String TAG = "[AUTOTEST] HEIGHTMAPFIX ";
    private static final Heightmap.Types TYPE = Heightmap.Types.MOTION_BLOCKING_NO_LEAVES;
    private static int passed;
    private static int failed;

    private HeightmapFixDevtest() {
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

    static void run(Minecraft mc) {
        passed = 0;
        failed = 0;
        MinecraftServer server = mc.getSingleplayerServer();
        if (server == null) {
            check("servidor integrado ativo", false, "null");
            return;
        }
        server.execute(() -> {
            try {
                exercise(server);
            } catch (RuntimeException e) {
                SpaceHorizons.LOGGER.error(TAG + "erro no servidor", e);
                check("sem erro no servidor", false, e.toString());
            }
        });
    }

    private static void exercise(MinecraftServer server) {
        ServerPlayer player = server.getPlayerList().getPlayers().get(0);
        ServerLevel level = player.level();
        BlockPos origin = player.blockPosition();
        LevelChunk chunk = null;
        int worldX = 0;
        int worldZ = 0;
        BlockState surface = null;
        for (int cx = -3; cx <= 3 && chunk == null; cx++) {
            for (int cz = -3; cz <= 3 && chunk == null; cz++) {
                LevelChunk candidate = level.getChunk((origin.getX() >> 4) + cx, (origin.getZ() >> 4) + cz);
                int[] column = modSurfaceColumn(candidate);
                if (column != null) {
                    chunk = candidate;
                    worldX = column[0];
                    worldZ = column[1];
                    surface = candidate.getBlockState(new BlockPos(worldX, column[2], worldZ));
                }
            }
        }
        if (chunk == null) {
            check("chunk com rocha do mod na superficie", false, "nenhuma coluna em volta de " + origin);
            return;
        }
        final LevelChunk target = chunk;
        final int columnX = worldX;
        final int columnZ = worldZ;
        String block = BuiltInRegistries.BLOCK.getKey(surface.getBlock()).toString();
        check("chunk com rocha do mod na superficie", true, block + " em " + columnX + "," + columnZ + " chunk " + target.getPos());

        int expected = realMotionTop(target, columnX, columnZ);
        Heightmap map = target.getOrCreateHeightmapUnprimed(TYPE);
        long[] raw = map.getRawData().clone();
        Arrays.fill(raw, 0L);
        map.setRawData(target, TYPE, raw);
        int broken = target.getHeight(TYPE, columnX, columnZ);
        boolean staleBefore = isStale(target);
        check("heightmap zerado ficou velho", staleBefore && broken != expected, "salvo=" + broken + " superficie=" + expected);

        target.markUnsaved();
        NeoForge.EVENT_BUS.post(new ChunkEvent.Load(target, false));

        int mismatches = 0;
        int sample = level.getHeight(TYPE, columnX, columnZ);
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                int wx = target.getPos().getMinBlockX() + x;
                int wz = target.getPos().getMinBlockZ() + z;
                if (level.getHeight(TYPE, wx, wz) != realMotionTop(target, wx, wz)) {
                    mismatches++;
                }
            }
        }
        boolean fresh = !isStale(target);
        check("256 colunas batem com a superficie", mismatches == 0 && fresh,
                "divergencias=" + mismatches + " PlanetHeightmapCheck.stale=" + !fresh + " amostra=" + sample);

        RocketEntity rocket = ModEntities.ROCKET.get().create(level, EntitySpawnReason.EVENT);
        if (rocket == null) {
            check("foguete acha o chao pelo heightmap", false, "create devolveu null");
            return;
        }
        int ground = level.getHeight(TYPE, columnX, columnZ);
        rocket.setPos(columnX + 0.5, ground + 4.0, columnZ + 0.5);
        level.addFreshEntity(rocket);
        double found = level.getHeight(TYPE, (int) Math.floor(rocket.getX()), (int) Math.floor(rocket.getZ()));
        check("foguete acha o chao pelo heightmap", found == expected && rocket.getY() - found == 4.0,
                "getHeight=" + found + " esperado=" + expected + " y=" + rocket.getY());
        rocket.discard();
    }

    private static boolean isStale(LevelChunk chunk) {
        int minX = chunk.getPos().getMinBlockX();
        int minZ = chunk.getPos().getMinBlockZ();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        return PlanetHeightmapCheck.stale(
                (x, z) -> chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x, z),
                (x, z) -> chunk.getHeight(TYPE, x, z),
                (x, y, z) -> TYPE.isOpaque().test(chunk.getBlockState(pos.set(minX + x, y, minZ + z))));
    }

    private static int[] modSurfaceColumn(LevelChunk chunk) {
        int minX = chunk.getPos().getMinBlockX();
        int minZ = chunk.getPos().getMinBlockZ();
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                int wx = minX + x;
                int wz = minZ + z;
                int top = realMotionTop(chunk, wx, wz) - 1;
                BlockState state = chunk.getBlockState(new BlockPos(wx, top, wz));
                if (SpaceHorizons.MODID.equals(BuiltInRegistries.BLOCK.getKey(state.getBlock()).getNamespace())) {
                    return new int[] {wx, wz, top};
                }
            }
        }
        return null;
    }

    private static int realMotionTop(LevelChunk chunk, int x, int z) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        var counts = TYPE.isOpaque();
        for (int y = chunk.getMaxY() - 1; y >= chunk.getMinY(); y--) {
            if (counts.test(chunk.getBlockState(pos.set(x, y, z)))) {
                return y + 1;
            }
        }
        return chunk.getMinY();
    }
}
