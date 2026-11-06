package com.spacehorizons.worldgen;

import net.minecraft.server.level.ServerLevel;

/**
 * O chunk já está gerado e pronto, sem fazer o servidor esperar? {@code level.hasChunk} não serve para isto: ele só diz que o ticket chegou ao chunk e responde true com o chunk ainda na fila do gerador. Quem acredita
 * nele e move uma entidade para lá para a thread do servidor em {@code Entity.setPosRaw} até a geração acabar.
 */
public final class ChunkReady {
    private ChunkReady() {
    }

    /** Só na thread do servidor (fora dela {@code getChunkNow} sempre devolve null). */
    public static boolean at(ServerLevel level, int chunkX, int chunkZ) {
        return level.getChunkSource().getChunkNow(chunkX, chunkZ) != null;
    }
}
