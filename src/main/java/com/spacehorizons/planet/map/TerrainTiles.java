package com.spacehorizons.planet.map;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.InflaterInputStream;

import com.spacehorizons.planet.SurfaceType;

import org.jspecify.annotations.Nullable;

/**
 * A pirâmide de dados do terreno ({@code docs/PLANO_PIRAMIDE_TERRENO.md}): blocos de {@link #NODES} x {@link #NODES} nós, em níveis cuja célula é a metade do anterior
 * ({@code BASE_CELL >> nível}), numa grade fixa nas coordenadas do plano do mundo. O mapa global continua sendo a base; quem consulta pega o tile mais fino pronto naquele ponto e, sem nenhum, cai no mapa.
 *
 * <p>Java puro e sem nada específico de um planeta. Thread-safe: um tile só entra aqui depois de preenchido e não muda mais.
 */
public final class TerrainTiles {
    /** Nós por lado de um tile; o último nó de um é o primeiro do vizinho. */
    public static final int NODES = 33;
    /** Célula do nível 0, a do mapa global. */
    public static final int BASE_CELL = 320;
    /** O nível mais fino que existe (célula de 10 blocos). */
    public static final int MAX_LEVEL = 5;

    private static final int CELLS = NODES - 1;
    private static final long OFFSET = 1L << 29;
    private static final long MASK = (1L << 30) - 1;

    private final Map<Long, Tile> tiles = new ConcurrentHashMap<>();
    private volatile int finest;

    /** A célula do nível, em blocos. */
    public static int cell(int level) {
        return BASE_CELL >> level;
    }

    /** O lado do tile do nível, em blocos. */
    public static int size(int level) {
        return cell(level) * CELLS;
    }

    /** Um tile vazio na posição de grade ({@code ix}, {@code iz}) do nível, para preencher e depois entregar a {@link #put}. */
    public static Tile create(int level, int ix, int iz) {
        return new Tile(level, ix, iz);
    }

    /** Publica um tile preenchido. */
    public void put(Tile tile) {
        tiles.put(key(tile.level, tile.ix, tile.iz), tile);
        if (tile.level > finest) {
            finest = tile.level;
        }
    }

    public int count() {
        return tiles.size();
    }

    public boolean contains(long key) {
        return tiles.containsKey(key);
    }

    public void remove(long key) {
        tiles.remove(key);
    }

    /** A chave do tile do nível que cobre o ponto do plano. */
    public static long keyAt(int level, double x, double z) {
        int size = size(level);
        return key(level, Math.floorDiv((long) Math.floor(x), size), Math.floorDiv((long) Math.floor(z), size));
    }

    /** A chave do tile na posição de grade. */
    public static long keyOf(int level, int ix, int iz) {
        return key(level, ix, iz);
    }

    public static int levelOf(long key) {
        return (int) (key >>> 60);
    }

    public static int ixOf(long key) {
        return (int) ((key >>> 30 & MASK) - OFFSET);
    }

    public static int izOf(long key) {
        return (int) ((key & MASK) - OFFSET);
    }

    /** O tile mais fino que cobre o ponto do plano, ou null. */
    public @Nullable Tile finestAt(double x, double z) {
        for (int level = finest; level >= 1; level--) {
            int size = size(level);
            Tile tile = tiles.get(key(level, Math.floorDiv((long) Math.floor(x), size), Math.floorDiv((long) Math.floor(z), size)));
            if (tile != null) {
                return tile;
            }
        }
        return null;
    }

    private static long key(int level, long ix, long iz) {
        return (long) level << 60 | (ix + OFFSET) << 30 | iz + OFFSET;
    }

    /** Um bloco de dados: as mesmas grandezas de um nó do {@link PlanetMap}, com a mesma interpolação. */
    public static final class Tile {
        private final int level;
        private final int ix;
        private final int iz;
        private final int cell;
        private final int[] heights = new int[NODES * NODES];
        private final int[] colors = new int[NODES * NODES];
        private final boolean[] water = new boolean[NODES * NODES];
        private final SurfaceType[] types = new SurfaceType[NODES * NODES];

        private Tile(int level, int ix, int iz) {
            this.level = level;
            this.ix = ix;
            this.iz = iz;
            this.cell = cell(level);
        }

        public int level() {
            return level;
        }

        public long key() {
            return TerrainTiles.key(level, ix, iz);
        }

        /** Os nós comprimidos, para o pacote e o disco. */
        public byte[] serialize() {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream(8_192);
            try (DataOutputStream out = new DataOutputStream(new DeflaterOutputStream(bytes))) {
                for (int i = 0; i < heights.length; i++) {
                    out.writeShort(heights[i]);
                    out.writeByte(colors[i] >> 16);
                    out.writeByte(colors[i] >> 8);
                    out.writeByte(colors[i]);
                    out.writeByte((water[i] ? 0x80 : 0) | types[i].ordinal());
                }
            } catch (IOException e) {
                throw new IllegalStateException("falha ao comprimir um tile em memória", e);
            }
            return bytes.toByteArray();
        }

        /** Lê um tile de {@link #serialize}. */
        public static Tile deserialize(long key, byte[] data) throws IOException {
            Tile tile = new Tile(levelOf(key), ixOf(key), izOf(key));
            SurfaceType[] all = SurfaceType.values();
            try (DataInputStream in = new DataInputStream(new InflaterInputStream(new ByteArrayInputStream(data)))) {
                for (int i = 0; i < tile.heights.length; i++) {
                    tile.heights[i] = in.readShort();
                    tile.colors[i] = in.readUnsignedByte() << 16 | in.readUnsignedByte() << 8 | in.readUnsignedByte();
                    int flags = in.readUnsignedByte();
                    tile.water[i] = (flags & 0x80) != 0;
                    tile.types[i] = all[flags & 0x7F];
                }
            }
            return tile;
        }

        /** O X do plano do nó da coluna. */
        public int nodeX(int column) {
            return ix * size(level) + column * cell;
        }

        /** O Z do plano do nó da linha. */
        public int nodeZ(int row) {
            return iz * size(level) + row * cell;
        }

        public void set(int column, int row, int surfaceY, int rgb, boolean isWater, SurfaceType type) {
            int i = row * NODES + column;
            heights[i] = surfaceY;
            colors[i] = rgb & 0xFFFFFF;
            water[i] = isWater;
            types[i] = type;
        }

        private double u(double x) {
            return Math.max(0.0, Math.min(CELLS, (x - nodeX(0)) / cell));
        }

        private double v(double z) {
            return Math.max(0.0, Math.min(CELLS, (z - nodeZ(0)) / cell));
        }

        /** Altura interpolada bilinearmente. */
        public double heightAt(double x, double z) {
            double u = u(x);
            double v = v(z);
            int i = Math.min((int) u, CELLS - 1);
            int j = Math.min((int) v, CELLS - 1);
            double fx = u - i;
            double fz = v - j;
            int n = j * NODES + i;
            return lerp(lerp(heights[n], heights[n + 1], fx), lerp(heights[n + NODES], heights[n + NODES + 1], fx), fz);
        }

        /** Cor 0xRRGGBB interpolada bilinearmente por canal, só entre os nós da mesma classe do ponto (terra ou água), como em {@link PlanetMap#colorAt}. */
        public int colorAt(double x, double z) {
            double u = u(x);
            double v = v(z);
            int i = Math.min((int) u, CELLS - 1);
            int j = Math.min((int) v, CELLS - 1);
            double fx = u - i;
            double fz = v - j;
            int n = j * NODES + i;
            double w00 = (1.0 - fx) * (1.0 - fz);
            double w10 = fx * (1.0 - fz);
            double w01 = (1.0 - fx) * fz;
            double w11 = fx * fz;
            boolean point = (water[n] ? w00 : 0.0) + (water[n + 1] ? w10 : 0.0) + (water[n + NODES] ? w01 : 0.0) + (water[n + NODES + 1] ? w11 : 0.0) >= 0.5;
            return ColorBlend.sameClass(colors[n], water[n], w00, colors[n + 1], water[n + 1], w10, colors[n + NODES], water[n + NODES], w01, colors[n + NODES + 1], water[n + NODES + 1], w11, point);
        }

        /** Água se a fração interpolada de nós com água passa de metade. */
        public boolean waterAt(double x, double z) {
            double u = u(x);
            double v = v(z);
            int i = Math.min((int) u, CELLS - 1);
            int j = Math.min((int) v, CELLS - 1);
            double fx = u - i;
            double fz = v - j;
            int n = j * NODES + i;
            return lerp(lerp(water[n] ? 1 : 0, water[n + 1] ? 1 : 0, fx), lerp(water[n + NODES] ? 1 : 0, water[n + NODES + 1] ? 1 : 0, fx), fz) >= 0.5;
        }

        /** Tipo do nó mais próximo. */
        public SurfaceType typeAt(double x, double z) {
            int i = (int) Math.round(u(x));
            int j = (int) Math.round(v(z));
            return types[j * NODES + i];
        }

        private static double lerp(double a, double b, double t) {
            return a + (b - a) * t;
        }
    }
}
