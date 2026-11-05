package com.spacehorizons.planet.map;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.zip.Deflater;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.InflaterInputStream;

import org.jspecify.annotations.Nullable;

import com.spacehorizons.planet.PlanetDefinition;
import com.spacehorizons.planet.SurfaceType;
import com.spacehorizons.planet.geometry.CubeGeometry;
import com.spacehorizons.planet.geometry.PlanetGeometries;
import com.spacehorizons.planet.geometry.WorldShape;

/**
 * Mapa do planeta pré-calculado a partir do gerador real do mundo: grade equirretangular com a altura da superfície,
 * a cor média vista de longe, a flag de água e o tipo de superfície aproximado. É a fonte da vista de longe da Terra
 * (malha orbital, corpos no céu, pouso), igual no servidor e no cliente.
 *
 * Geometria: {@code width} colunas cobrem a circunferência inteira (periódicas em X; o nó i fica em
 * x = -C/2 + i·célula) e as linhas cobrem Z de -maxLatitudeBlocks até +maxLatitudeBlocks (o nó j fica em
 * z = -maxLat + j·célula; a última linha pode passar um pouco do limite). Fora disso as consultas repetem a borda.
 * As consultas interpolam bilinearmente (altura e cor) entre os quatro nós vizinhos, com wrap exato em X, então não
 * há costura. Java puro; depois de pronto (fim do bake) só é lido, então pode ser consultado de várias threads.
 *
 * Formato serializado ({@link #serialize()}): cabeçalho fixo (magia, formato, semente, tamanho, impressão do gerador)
 * seguido do corpo (altura, cor, flags) comprimido com deflate. O mesmo byte[] serve para o arquivo de cache e para
 * a rede.
 *
 * <h2>Mapa de um cubo-esfera (F5 do plano do cubo)</h2>
 * No cubo o mapa são SEIS mapas de face ({@link #forCube}): cada face tem {@code cells} x {@code cells} células de
 * {@code faceSize/cells} blocos, ou seja {@code cells + 1} nós por lado (as bordas entram, então duas faces vizinhas guardam os mesmos
 * valores na aresta). Os nós ficam em (centro da face + (-S/2 + i·célula)) no plano da dimensão, e as consultas recebem o
 * mesmo (x, z) de bloco do plano: o ponto é levado à face canônica (zona fantasma incluída) e interpolado bilinearmente na grade
 * dela. {@link #width()} e {@link #height()} valem {@code cells + 1} (nós por lado) e há {@link #faces()} grades. O formato
 * serializado do cubo é o 2; o do cilindro segue sendo o 1, byte a byte.
 */
public final class PlanetMap {
    public static final int MAGIC = 0x53484D50; // "SHMP"
    public static final int FORMAT = 1;
    /** Formato do mapa de cubo-esfera (seis grades de face). */
    public static final int FORMAT_CUBE = 2;
    /**
     * Células por lado de cada face no mapa do cubo: 512 (Terra: S = 163.840, célula de 320 blocos como a do mapa equirretangular,
     * 6 x 513 x 513 = 1,58 milhão de nós contra 1,63 milhão do cilindro, então o bake leva o mesmo tempo).
     */
    public static final int DEFAULT_CUBE_CELLS = 512;
    /**
     * Largura (colunas) escolhida para a Terra: célula de 320 blocos na circunferência de 655.360, ~1,6 milhão de nós. Medido: 4096
     * colunas (célula 160, 6,5 milhões de nós) levaram 487 s de bake e 13,9 MiB comprimidos; 2048 leva ~1/4 disso. 1024 (célula 640)
     * seria grosso demais para a malha distante.
     */
    public static final int DEFAULT_WIDTH = 2048;

    private static final int FLAG_WATER = 0x01;
    private static final int TYPE_SHIFT = 1;
    private static final int TYPE_MASK = 0x0F;

    private final PlanetDefinition planet;
    private final long seed;
    private final int width;
    private final int height;
    private final int circumference;
    private final int maxLat;
    private final double cell;
    private final @Nullable CubeGeometry cube;
    private final int faces;
    private final short[] heights;
    private final int[] colors;
    private final byte[] flags;
    private final String fingerprint;

    public PlanetMap(PlanetDefinition planet, long seed, int width, String fingerprint) {
        this(planet, seed, width, fingerprint, false, null, null, null);
    }

    /** Mapa de um cubo-esfera com {@code cells} células por lado de face ({@code cells + 1} nós por lado). */
    public static PlanetMap forCube(PlanetDefinition planet, long seed, int cells, String fingerprint) {
        return new PlanetMap(planet, seed, cells + 1, fingerprint, true, null, null, null);
    }

    private PlanetMap(PlanetDefinition planet, long seed, int width, String fingerprint, boolean isCube,
            short[] heights, int[] colors, byte[] flags) {
        this.planet = planet;
        this.seed = seed;
        this.width = width;
        this.fingerprint = fingerprint;
        this.circumference = planet.circumferenceBlocks();
        this.maxLat = planet.maxLatitudeBlocks();
        if (isCube) {
            CubeGeometry geometry = PlanetGeometries.cubeOf(planet, WorldShape.CUBE);
            if (geometry == null) {
                throw new IllegalArgumentException("o planeta " + planet.id() + " não tem forma de cubo");
            }
            int cells = width - 1;
            if (cells < 8 || geometry.faceSize() % cells != 0) {
                throw new IllegalArgumentException("as células devem dividir o lado da face (" + geometry.faceSize() + "): " + cells);
            }
            this.cube = geometry;
            this.faces = 6;
            this.cell = (double) geometry.faceSize() / cells;
            this.height = width;
        } else {
            if (width < 8 || planet.circumferenceBlocks() % width != 0) {
                throw new IllegalArgumentException("largura deve dividir a circunferência: " + width);
            }
            this.cube = null;
            this.faces = 1;
            this.cell = (double) circumference / width;
            this.height = rowsFor(planet, width);
        }
        int count = faces * width * height;
        if (heights != null && (heights.length != count || colors.length != count || flags.length != count)) {
            throw new IllegalArgumentException("arrays do mapa com tamanho errado");
        }
        this.heights = heights != null ? heights : new short[count];
        this.colors = colors != null ? colors : new int[count];
        this.flags = flags != null ? flags : new byte[count];
    }

    /** Número de linhas para a largura dada: cobre [-maxLat, +maxLat] com folga de um nó. */
    public static int rowsFor(PlanetDefinition planet, int width) {
        double cell = (double) planet.circumferenceBlocks() / width;
        return (int) Math.ceil(2.0 * planet.maxLatitudeBlocks() / cell) + 1;
    }

    public PlanetDefinition planet() {
        return planet;
    }

    public long seed() {
        return seed;
    }

    public int width() {
        return width;
    }

    public int height() {
        return height;
    }

    /** Número de grades: 1 no cilindro, 6 no cubo (uma por face). */
    public int faces() {
        return faces;
    }

    /** O mapa é de um cubo-esfera (seis grades de face)? */
    public boolean isCube() {
        return cube != null;
    }

    /** A forma de mundo a que este mapa pertence. */
    public WorldShape shape() {
        return cube != null ? WorldShape.CUBE : WorldShape.CYLINDER;
    }

    /** Lado da célula em blocos. */
    public double cellSize() {
        return cell;
    }

    public String fingerprint() {
        return fingerprint;
    }

    /** X do mundo do nó da coluna i. */
    public double nodeX(int column) {
        return -circumference / 2.0 + column * cell;
    }

    /** Z do mundo do nó da linha j. */
    public double nodeZ(int row) {
        return -maxLat + row * cell;
    }

    /** X do plano da dimensão do nó (coluna i) da face {@code face} (só no cubo). */
    public double nodePlaneX(int face, int column) {
        return cube.centerX(face) - cube.faceSize() / 2.0 + column * cell;
    }

    /** Z do plano da dimensão do nó (linha j) da face {@code face} (só no cubo). */
    public double nodePlaneZ(int face, int row) {
        return cube.centerZ(face) - cube.faceSize() / 2.0 + row * cell;
    }

    // ---- escrita (só durante o bake; linhas distintas podem ser escritas de threads distintas) ----

    public void set(int column, int row, int surfaceY, int rgb, boolean water, SurfaceType type) {
        set(0, column, row, surfaceY, rgb, water, type);
    }

    /** Escreve o nó (coluna, linha) da face {@code face}. */
    public void set(int face, int column, int row, int surfaceY, int rgb, boolean water, SurfaceType type) {
        int index = (face * height + row) * width + column;
        heights[index] = (short) Math.max(Short.MIN_VALUE, Math.min(Short.MAX_VALUE, surfaceY));
        colors[index] = rgb & 0xFFFFFF;
        flags[index] = (byte) ((water ? FLAG_WATER : 0) | (type.ordinal() & TYPE_MASK) << TYPE_SHIFT);
    }

    // ---- leitura ----

    public int heightAtNode(int column, int row) {
        return heights[row * width + column];
    }

    public int colorAtNode(int column, int row) {
        return colors[row * width + column];
    }

    public boolean waterAtNode(int column, int row) {
        return (flags[row * width + column] & FLAG_WATER) != 0;
    }

    public SurfaceType typeAtNode(int column, int row) {
        return SurfaceType.values()[flags[row * width + column] >> TYPE_SHIFT & TYPE_MASK];
    }

    /** Altura do nó (coluna, linha) da face dada. */
    public int heightAtNode(int face, int column, int row) {
        return heights[(face * height + row) * width + column];
    }

    public int colorAtNode(int face, int column, int row) {
        return colors[(face * height + row) * width + column];
    }

    public boolean waterAtNode(int face, int column, int row) {
        return (flags[(face * height + row) * width + column] & FLAG_WATER) != 0;
    }

    public SurfaceType typeAtNode(int face, int column, int row) {
        return SurfaceType.values()[flags[(face * height + row) * width + column] >> TYPE_SHIFT & TYPE_MASK];
    }

    /**
     * Leva o ponto do plano ao ponto canônico, onde um tile da pirâmide o encontra: no cubo, a face da direção dele (a zona fantasma e a lacuna caem na face vizinha certa); no cilindro, o X dentro da volta.
     * Devolve o X canônico em {@code out[0]} e o Z em {@code out[1]}.
     */
    public void canonical(double x, double z, double[] out) {
        if (cube != null) {
            double[] dir = new double[3];
            cube.toDirection(x, z, dir);
            double[] point = new double[3];
            cube.fromDirection(dir[0], dir[1], dir[2], point);
            out[0] = point[1];
            out[1] = point[2];
            return;
        }
        double wrapped = x + circumference / 2.0;
        out[0] = wrapped - Math.floor(wrapped / circumference) * circumference - circumference / 2.0;
        out[1] = z;
    }

    /** Altura (Y do bloco sólido mais alto) interpolada bilinearmente. */
    public double heightAt(double x, double z) {
        Cursor c = cursor(x, z);
        return lerp(lerp(heights[c.i00], heights[c.i10], c.fx), lerp(heights[c.i01], heights[c.i11], c.fx), c.fz);
    }

    /**
     * Cor 0xRRGGBB interpolada bilinearmente por canal, só entre os nós da mesma classe do ponto (terra ou água, pela mesma regra de {@link #waterAt}): perto da costa, a terra não puxa o azul do mar nem o mar a cor da
     * terra.
     */
    public int colorAt(double x, double z) {
        Cursor c = cursor(x, z);
        double w00 = (1.0 - c.fx) * (1.0 - c.fz);
        double w10 = c.fx * (1.0 - c.fz);
        double w01 = (1.0 - c.fx) * c.fz;
        double w11 = c.fx * c.fz;
        boolean water = (flags[c.i00] & FLAG_WATER) * w00 + (flags[c.i10] & FLAG_WATER) * w10 + (flags[c.i01] & FLAG_WATER) * w01 + (flags[c.i11] & FLAG_WATER) * w11 >= 0.5;
        return ColorBlend.sameClass(colors[c.i00], (flags[c.i00] & FLAG_WATER) != 0, w00, colors[c.i10], (flags[c.i10] & FLAG_WATER) != 0, w10,
                colors[c.i01], (flags[c.i01] & FLAG_WATER) != 0, w01, colors[c.i11], (flags[c.i11] & FLAG_WATER) != 0, w11, water);
    }

    /** Água se a fração interpolada de nós com água passa de metade. */
    public boolean waterAt(double x, double z) {
        Cursor c = cursor(x, z);
        double w = lerp(
                lerp(flags[c.i00] & FLAG_WATER, flags[c.i10] & FLAG_WATER, c.fx),
                lerp(flags[c.i01] & FLAG_WATER, flags[c.i11] & FLAG_WATER, c.fx), c.fz);
        return w >= 0.5;
    }

    /** Tipo do nó mais próximo. */
    public SurfaceType typeAt(double x, double z) {
        Cursor c = cursor(x, z);
        int index;
        if (c.fx >= 0.5) {
            index = c.fz < 0.5 ? c.i10 : c.i11;
        } else {
            index = c.fz < 0.5 ? c.i00 : c.i01;
        }
        return SurfaceType.values()[flags[index] >> TYPE_SHIFT & TYPE_MASK];
    }

    /** Mesmos dados (mesmo planeta, semente, tamanho e conteúdo). */
    public boolean sameContent(PlanetMap other) {
        return other != null && planet.equals(other.planet) && seed == other.seed && width == other.width
                && height == other.height && Arrays.equals(heights, other.heights)
                && Arrays.equals(colors, other.colors) && Arrays.equals(flags, other.flags);
    }

    private static double lerp(double a, double b, double t) {
        return a + (b - a) * t;
    }

    /** Os quatro nós vizinhos e as frações (o JIT elimina a alocação por consulta). */
    private record Cursor(int i00, int i10, int i01, int i11, double fx, double fz) {
    }

    private Cursor cursor(double x, double z) {
        if (cube != null) {
            return cubeCursor(x, z);
        }
        double wrapped = x + circumference / 2.0;
        wrapped -= Math.floor(wrapped / circumference) * circumference;
        double u = wrapped / cell;
        int i0 = (int) Math.floor(u);
        double fx = u - i0;
        if (i0 >= width) { // arredondamento extremo em ponto flutuante
            i0 = 0;
            fx = 0.0;
        }
        int i1 = i0 + 1 == width ? 0 : i0 + 1;

        double v = (Math.max(-maxLat, Math.min(maxLat, z)) + maxLat) / cell;
        v = Math.max(0.0, Math.min(height - 1.0, v));
        int j0 = Math.min((int) Math.floor(v), height - 2);
        double fz = v - j0;
        int j1 = j0 + 1;
        return new Cursor(j0 * width + i0, j0 * width + i1, j1 * width + i0, j1 * width + i1, fx, fz);
    }

    /** Cursor do cubo: leva o ponto do plano à face canônica da direção dele e interpola na grade dessa face. */
    private Cursor cubeCursor(double x, double z) {
        double[] dir = new double[3];
        cube.toDirection(x, z, dir);
        double[] point = new double[3];
        cube.fromDirection(dir[0], dir[1], dir[2], point);
        int face = (int) point[0];
        int cells = width - 1;
        double half = cube.faceSize() / 2.0;
        double u = Math.max(0.0, Math.min(cells, (point[1] - cube.centerX(face) + half) / cell));
        double v = Math.max(0.0, Math.min(cells, (point[2] - cube.centerZ(face) + half) / cell));
        int i0 = Math.min((int) Math.floor(u), cells - 1);
        int j0 = Math.min((int) Math.floor(v), cells - 1);
        double fx = u - i0;
        double fz = v - j0;
        int base = (face * height + j0) * width + i0;
        return new Cursor(base, base + 1, base + width, base + width + 1, fx, fz);
    }

    // ---- serialização ----

    /** Bytes (cabeçalho + corpo deflate), prontos para arquivo e rede. */
    public byte[] serialize() {
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream(faces * width * height * 3);
            DataOutputStream out = new DataOutputStream(bytes);
            out.writeInt(MAGIC);
            out.writeInt(cube != null ? FORMAT_CUBE : FORMAT);
            out.writeLong(seed);
            out.writeInt(width);
            out.writeInt(height);
            out.writeUTF(fingerprint);
            out.flush();
            Deflater deflater = new Deflater(6);
            try (DataOutputStream body = new DataOutputStream(new DeflaterOutputStream(bytes, deflater, 1 << 16))) {
                for (short h : heights) {
                    body.writeShort(h);
                }
                for (int rgb : colors) {
                    body.writeByte(rgb >> 16);
                    body.writeByte(rgb >> 8);
                    body.writeByte(rgb);
                }
                body.write(flags);
            } finally {
                deflater.end();
            }
            return bytes.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("falha ao serializar o mapa do planeta", e);
        }
    }

    /** Cabeçalho lido sem inflar o corpo: serve para validar o cache antes de pagar pela descompressão. */
    public record Header(long seed, int width, int height, String fingerprint, boolean cube) {
        public Header(long seed, int width, int height, String fingerprint) {
            this(seed, width, height, fingerprint, false);
        }

        public boolean matches(PlanetDefinition planet, long expectedSeed, int expectedWidth, String expectedFingerprint) {
            return !cube && seed == expectedSeed && width == expectedWidth && height == rowsFor(planet, expectedWidth)
                    && fingerprint.equals(expectedFingerprint);
        }

        /** O cabeçalho é de um mapa de cubo com {@code expectedCells} células por lado (o cabeçalho guarda {@code cells + 1} nós)? */
        public boolean matchesCube(long expectedSeed, int expectedCells, String expectedFingerprint) {
            return cube && seed == expectedSeed && width == expectedCells + 1 && height == expectedCells + 1
                    && fingerprint.equals(expectedFingerprint);
        }
    }

    /** @return o cabeçalho, ou null se os bytes não são um mapa deste formato. */
    public static Header readHeader(byte[] data) {
        try {
            return readHeader(new DataInputStream(new ByteArrayInputStream(data)));
        } catch (IOException e) {
            return null;
        }
    }

    private static Header readHeader(DataInputStream in) throws IOException {
        if (in.readInt() != MAGIC) {
            return null;
        }
        int format = in.readInt();
        if (format != FORMAT && format != FORMAT_CUBE) {
            return null;
        }
        long seed = in.readLong();
        int width = in.readInt();
        int height = in.readInt();
        String fingerprint = in.readUTF();
        return new Header(seed, width, height, fingerprint, format == FORMAT_CUBE);
    }

    /** @throws IOException se os bytes forem inválidos, de outro formato ou não couberem no planeta */
    public static PlanetMap deserialize(PlanetDefinition planet, byte[] data) throws IOException {
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(data));
        Header header = readHeader(in);
        if (header == null) {
            throw new IOException("mapa do planeta inválido ou de outro formato");
        }
        if (header.cube()) {
            CubeGeometry geometry = PlanetGeometries.cubeOf(planet, WorldShape.CUBE);
            int cells = header.width() - 1;
            if (geometry == null || cells < 8 || header.height() != header.width() || geometry.faceSize() % cells != 0) {
                throw new IOException("tamanho do mapa de cubo incompatível com o planeta: " + header.width() + "x" + header.height());
            }
        } else if (header.width() < 8 || planet.circumferenceBlocks() % header.width() != 0
                || header.height() != rowsFor(planet, header.width())) {
            throw new IOException("tamanho do mapa incompatível com o planeta: " + header.width() + "x" + header.height());
        }
        int count = (header.cube() ? 6 : 1) * header.width() * header.height();
        short[] heights = new short[count];
        int[] colors = new int[count];
        byte[] flags = new byte[count];
        try (DataInputStream body = new DataInputStream(new InflaterInputStream(in))) {
            for (int i = 0; i < count; i++) {
                heights[i] = body.readShort();
            }
            for (int i = 0; i < count; i++) {
                colors[i] = body.readUnsignedByte() << 16 | body.readUnsignedByte() << 8 | body.readUnsignedByte();
            }
            body.readFully(flags);
        }
        return new PlanetMap(planet, header.seed(), header.width(), header.fingerprint(), header.cube(), heights, colors, flags);
    }
}
