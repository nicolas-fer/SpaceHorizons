package com.spacehorizons.client.space;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ForkJoinPool;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.spacehorizons.SpaceHorizons;
import com.spacehorizons.client.planetmesh.PlanetMeshGeometry;
import com.spacehorizons.client.planetmesh.PlanetMeshPalette;
import com.spacehorizons.planet.PlanetDefinition;
import com.spacehorizons.planet.PlanetTerrains;
import com.spacehorizons.space.SolarSystem;

import org.jspecify.annotations.Nullable;

/**
 * A calota de detalhe da esfera do corpo mais próximo, para quem o vê de fora de perto (foguete no espaço, nave em órbita): a esfera tem no máximo {@link BodySky#MAX_SEGMENTS} segmentos, que na Terra viram facetas de
 * vários pixels e não enxergam a pirâmide de dados. Só há uma, construída em background ({@link BodyCapGeometry}) e fixa no corpo: entre reconstruções ela gira e anda junto com ele. Nada aqui bloqueia o render thread.
 */
final class BodyCap {
    /** Uma célula da esfera tem de passar disto, em pixels embaixo da câmera, para a calota valer o desenho. */
    static final double MIN_SPHERE_CELL_PIXELS = 3.0;
    /** Teto de vértices, o mesmo da malha orbital. */
    static final int MAX_VERTICES = 50_000;
    /** Raio do primeiro anel, em blocos: o miolo que sobra é a esfera, da mesma cor, e cabe em poucos pixels. */
    static final double INNER_RADIUS = 16.0;
    /** A partir desta fração da altura de saída, a calota do planeta atual e as esferas ficam prontas para a troca de dimensão. */
    private static final double HOME_FRACTION = 0.7;
    private static final long MIN_REBUILD_NANOS = 150_000_000L;
    private static final int VERTEX_BYTES = 16;

    /** Calota na GPU. */
    record Mesh(PlanetDefinition planet, GpuBuffer vertices, GpuBuffer indices, int indexCount, double[] nadir, double altitude) {
    }

    private record Built(PlanetDefinition planet, ByteBuffer vertices, ByteBuffer indices, int indexCount, double[] nadir, double altitude) {
    }

    /** Só autoteste: sem a calota, para comparar os prints com a esfera sozinha. */
    static volatile boolean enabled = true;

    private final ExecutorService worker = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "SpaceHorizons-BodyCap");
        thread.setDaemon(true);
        thread.setPriority(Thread.NORM_PRIORITY - 1);
        return thread;
    });
    private final ForkJoinPool pool = new ForkJoinPool(Math.max(1, Math.min(3, Runtime.getRuntime().availableProcessors() / 4)));

    private volatile @Nullable Built ready;
    private volatile boolean busy;
    private @Nullable Mesh mesh;
    private long lastBuildStart;
    private int builtDetail;
    private int builtMap;
    private int session;

    /** A altitude em que o planeta atual começa a se preparar para a troca de dimensão: o que for desenhado depois dela já tem de estar pronto antes. */
    static double prepareAltitude(PlanetDefinition planet) {
        return HOME_FRACTION * com.spacehorizons.rocket.ZoneSwitch.leaveHeight(planet);
    }

    /** Até que altitude a calota vale para o corpo: onde a célula da esfera mais fina ainda passa de {@link #MIN_SPHERE_CELL_PIXELS} pixels embaixo da câmera. */
    static double maxAltitude(PlanetDefinition planet, double pixelAngle) {
        return 2.0 * Math.PI * planet.radius() / BodySky.MAX_SEGMENTS / (MIN_SPHERE_CELL_PIXELS * pixelAngle);
    }

    /** O vetor unitário do centro do corpo à câmera, nos eixos fixos no corpo. {@code basis} é {@link SkyObserver#meshToLocal}. */
    static void nadir(BodySky.Apparent apparent, double[] basis, double[] out) {
        // a direção aparente vai da câmera ao corpo, nos eixos locais; a volta é o oposto, levado aos eixos do corpo pela transposta
        out[0] = -(basis[0] * apparent.x() + basis[3] * apparent.y() + basis[6] * apparent.z());
        out[1] = -(basis[1] * apparent.x() + basis[4] * apparent.y() + basis[7] * apparent.z());
        out[2] = -(basis[2] * apparent.x() + basis[5] * apparent.y() + basis[8] * apparent.z());
    }

    /** A cada quadro: sobe a calota pronta e, se a câmera andou, se o corpo mais próximo mudou ou chegaram dados, pede outra. */
    void update(SkyObserver observer, double pixelAngle) {
        uploadReady();
        SolarSystem.Body best = null;
        BodySky.Apparent bestApparent = null;
        double bestAltitude = Double.MAX_VALUE;
        for (SolarSystem.Body body : SolarSystem.SKY_BODIES) {
            BodySky.Apparent a = observer.apparent(body);
            double altitude = a.distance() - body.planet().radius();
            // no planeta atual quem desenha é a malha orbital; perto da saída para o espaço a calota já fica pronta (não desenhada), para a troca de dimensão não mostrar a esfera sozinha
            if (body == observer.home() && altitude < prepareAltitude(body.planet())) {
                continue;
            }
            if (altitude >= 0.0 && altitude < bestAltitude && altitude < maxAltitude(body.planet(), pixelAngle)) {
                best = body;
                bestApparent = a;
                bestAltitude = altitude;
            }
        }
        if (best == null) {
            release();
            return;
        }
        if (busy || System.nanoTime() - lastBuildStart < MIN_REBUILD_NANOS) {
            return;
        }
        PlanetDefinition planet = best.planet();
        double[] basis = new double[9];
        observer.meshToLocal(best, basis);
        double[] wanted = new double[3];
        nadir(bestApparent, basis, wanted);
        Mesh current = mesh;
        int detail = PlanetTerrains.detailVersion(planet);
        int map = PlanetTerrains.version(planet);
        if (current != null && current.planet() == planet && detail == builtDetail && map == builtMap) {
            double moved = angle(current.nadir(), wanted) * planet.radius();
            boolean far = moved > Math.max(64.0, 0.10 * bestAltitude);
            boolean climbed = Math.abs(bestAltitude - current.altitude()) > Math.max(50.0, 0.10 * current.altitude());
            if (!far && !climbed) {
                return;
            }
        }
        lastBuildStart = System.nanoTime();
        builtDetail = detail;
        builtMap = map;
        submit(planet, wanted, bestAltitude, pixelAngle);
    }

    private static double angle(double[] a, double[] b) {
        double cx = a[1] * b[2] - a[2] * b[1];
        double cy = a[2] * b[0] - a[0] * b[2];
        double cz = a[0] * b[1] - a[1] * b[0];
        return Math.atan2(Math.sqrt(cx * cx + cy * cy + cz * cz), a[0] * b[0] + a[1] * b[1] + a[2] * b[2]);
    }

    private void submit(PlanetDefinition planet, double[] nadir, double altitude, double pixelAngle) {
        busy = true;
        // a paleta olha os blocos: fica no render thread, como em BodyMeshCache
        PlanetMeshGeometry.Palette palette = PlanetMeshPalette.of(planet);
        int startedIn = session;
        worker.execute(() -> {
            try {
                Built built = build(planet, palette, nadir, altitude, pixelAngle);
                if (startedIn == session) {
                    ready = built;
                } else {
                    busy = false;
                }
            } catch (Throwable t) {
                SpaceHorizons.LOGGER.error("Falha ao gerar a calota de {}", planet.id(), t);
                busy = false;
            }
        });
    }

    private Built build(PlanetDefinition planet, PlanetMeshGeometry.Palette palette, double[] nadir, double altitude, double pixelAngle) {
        double outer = PlanetMeshGeometry.outerRadius(planet, altitude);
        PlanetMeshGeometry.Layout layout = PlanetMeshGeometry.Layout.adaptive(planet.radius(), altitude, INNER_RADIUS, outer, pixelAngle, MAX_VERTICES);
        int vertexCount = layout.vertexCount();
        float[] positions = new float[vertexCount * 3];
        int[] colors = new int[vertexCount];
        BodyCapGeometry.fill(PlanetTerrains.get(planet), palette, layout, nadir, positions, colors, pool);
        int[] indices = new int[layout.indexCount()];
        PlanetMeshGeometry.fillIndices(layout, indices);
        ByteBuffer vertexBytes = ByteBuffer.allocateDirect(vertexCount * VERTEX_BYTES).order(ByteOrder.nativeOrder());
        for (int v = 0; v < vertexCount; v++) {
            vertexBytes.putFloat(positions[v * 3]).putFloat(positions[v * 3 + 1]).putFloat(positions[v * 3 + 2]);
            int argb = colors[v];
            vertexBytes.put((byte) (argb >> 16)).put((byte) (argb >> 8)).put((byte) argb).put((byte) (argb >>> 24));
        }
        vertexBytes.flip();
        ByteBuffer indexBytes = ByteBuffer.allocateDirect(indices.length * Integer.BYTES).order(ByteOrder.nativeOrder());
        indexBytes.asIntBuffer().put(indices);
        indexBytes.limit(indices.length * Integer.BYTES);
        return new Built(planet, vertexBytes, indexBytes, indices.length, nadir, altitude);
    }

    private void uploadReady() {
        Built built = ready;
        if (built == null) {
            return;
        }
        ready = null;
        GpuBuffer vertices = RenderSystem.getDevice().createBuffer(() -> "SpaceHorizons body cap vertices", GpuBuffer.USAGE_VERTEX, built.vertices());
        GpuBuffer indices = RenderSystem.getDevice().createBuffer(() -> "SpaceHorizons body cap indices", GpuBuffer.USAGE_INDEX, built.indices());
        closeMesh();
        mesh = new Mesh(built.planet(), vertices, indices, built.indexCount(), built.nadir(), built.altitude());
        busy = false;
    }

    /** A calota pronta de {@code planet}, ou null. */
    @Nullable Mesh meshFor(PlanetDefinition planet) {
        Mesh current = mesh;
        return enabled && current != null && current.planet() == planet ? current : null;
    }

    private void release() {
        closeMesh();
    }

    private void closeMesh() {
        if (mesh != null) {
            mesh.vertices().close();
            mesh.indices().close();
            mesh = null;
        }
    }

    /** Sai do mundo: libera a calota. Uma construção em andamento é descartada ao terminar. */
    void reset() {
        session++;
        ready = null;
        closeMesh();
    }
}
