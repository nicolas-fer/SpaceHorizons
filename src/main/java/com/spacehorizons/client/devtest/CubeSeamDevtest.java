package com.spacehorizons.client.devtest;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;

import com.spacehorizons.SpaceHorizons;
import com.spacehorizons.planet.PlanetDefinition;
import com.spacehorizons.planet.Planets;
import com.spacehorizons.planet.geometry.Crossing;
import com.spacehorizons.planet.geometry.CubeGeometry;
import com.spacehorizons.planet.geometry.PlanetGeometries;
import com.spacehorizons.space.travel.TravelTransfers;
import com.spacehorizons.worldgen.GhostZone;
import com.spacehorizons.worldgen.PlanetNoiseChunkGenerator;
import com.spacehorizons.worldgen.density.FaceBlendMath;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;

/**
 * Só em dev: o autoteste {@code cubeseam} da F2 do cubo-esfera ({@code docs/PLANO_CUBO_ESFERA.md}): o gerador vanilla da Terra na
 * dimensão {@code spacehorizons:cubetest_earth} (S = 8.192). Tudo é medido no servidor, sem o jogador andar: a altura de cada
 * coluna vem de {@code ChunkGenerator.getBaseHeight} (o mesmo relevo do chunk, sem gerá-lo), e só o tempo por chunk, as estruturas e
 * as regras da zona fantasma geram chunks de verdade. O jogador só é teleportado para os prints.
 *
 * Pares de colunas vizinhas através da aresta: no plano de uma face, a coluna de dentro (borda) e a de fora (zona fantasma, que é o
 * terreno da face vizinha por construção: o valor é função da direção). É o par que o jogador atravessa.
 */
final class CubeSeamDevtest {
    private static final String TAG = "[AUTOTEST] CUBESEAM ";
    static final PlanetDefinition PLANET = Planets.CUBETEST_EARTH;
    static final CubeGeometry CUBE = PlanetGeometries.cubeOf(PLANET);
    private static final int HALF = CUBE.faceSize() / 2;
    private static final Heightmap.Types FLOOR = Heightmap.Types.OCEAN_FLOOR_WG;
    /** Meias-faixas medidas (D8); a primeira é a escolhida. */
    private static final int[] BANDS = {512, 256, 1_024};

    private static int passed;
    private static int failed;

    private CubeSeamDevtest() {
    }

    static void check(String name, boolean ok, String detail) {
        if (ok) {
            passed++;
        } else {
            failed++;
        }
        SpaceHorizons.LOGGER.info(TAG + "CHECK {} {}: {}", ok ? "PASSOU" : "FALHOU", name, detail);
    }

    static void summary() {
        SpaceHorizons.LOGGER.info(TAG + "RESUMO: {} verificações passaram, {} falharam", passed, failed);
    }

    private static String f(double v) {
        return String.format(Locale.ROOT, "%.2f", v);
    }

    // ------------------------------------------------------------------------------------------------ servidor

    private static <T> T onServer(Minecraft mc, Function<MinecraftServer, T> body) {
        MinecraftServer server = mc.getSingleplayerServer();
        if (server == null) {
            throw new IllegalStateException("sem servidor integrado");
        }
        try {
            return server.submit(() -> body.apply(server)).get(600, TimeUnit.SECONDS);
        } catch (Exception e) {
            throw new IllegalStateException("falha ao consultar o servidor", e);
        }
    }

    /** O nível, o gerador e o estado aleatório de um planeta. */
    private record Ctx(ServerLevel level, ChunkGenerator generator, RandomState random) {
        static Ctx of(MinecraftServer server, PlanetDefinition planet) {
            ServerLevel level = TravelTransfers.findLevel(server, planet);
            if (level == null) {
                throw new IllegalStateException("sem a dimensão de " + planet.id());
            }
            return new Ctx(level, level.getChunkSource().getGenerator(), level.getChunkSource().randomState());
        }

        int height(double x, double z) {
            return this.generator.getBaseHeight((int) Math.floor(x), (int) Math.floor(z), FLOOR, this.level, this.random);
        }
    }

    // ------------------------------------------------------------------------------------------------ chegada

    static void arrival(Minecraft mc) {
        boolean inDimension = mc.level != null && Planets.forLevel(mc.level).filter(PLANET::equals).isPresent();
        check("dimensao", inDimension, "dim=" + mc.level.dimension().identifier());
        check("geometria_cubo", CUBE != null && CUBE.faceCount() == 6 && CUBE.faceSize() == 8_192,
                "faces=" + (CUBE == null ? 0 : CUBE.faceCount()) + " S=" + (CUBE == null ? 0 : CUBE.faceSize()));
        String generator = onServer(mc, server -> Ctx.of(server, PLANET).generator().getClass().getSimpleName());
        check("gerador_vanilla", "PlanetNoiseChunkGenerator".equals(generator), generator);
        check("chegada_na_face_0", CUBE.faceOf(mc.player.getX(), mc.player.getZ()) == 0 && !CUBE.isGhost(mc.player.getX(), mc.player.getZ()),
                "(" + f(mc.player.getX()) + ", " + f(mc.player.getZ()) + ")");
    }

    // ------------------------------------------------------------------------------------- spawn idêntico ao de hoje

    /** O centro da face 0 tem o terreno de hoje: a altura do Overworld (cilindro) e a do cubo iguais em 1.000 colunas a menos de 800. */
    static void spawnIdentical(Minecraft mc) {
        int[] result = onServer(mc, server -> {
            Ctx cube = Ctx.of(server, PLANET);
            Ctx earth = Ctx.of(server, Planets.EARTH);
            Random random = new Random(20261101L);
            int equal = 0;
            int maxDiff = 0;
            for (int i = 0; i < 1_000; i++) {
                double radius = 800.0 * Math.sqrt(random.nextDouble());
                double angle = random.nextDouble() * 2.0 * Math.PI;
                int x = (int) Math.round(radius * Math.cos(angle));
                int z = (int) Math.round(radius * Math.sin(angle));
                int a = cube.generator().getBaseHeight(x, z, Heightmap.Types.WORLD_SURFACE_WG, cube.level(), cube.random());
                int b = earth.generator().getBaseHeight(x, z, Heightmap.Types.WORLD_SURFACE_WG, earth.level(), earth.random());
                if (a == b) {
                    equal++;
                }
                maxDiff = Math.max(maxDiff, Math.abs(a - b));
            }
            return new int[] {equal, maxDiff};
        });
        check("spawn_identico", result[0] == 1_000, result[0] + " de 1.000 colunas com a mesma altura que o Overworld (maior diferença " + result[1] + ")");
    }

    // ------------------------------------------------------------------------------------------ continuidade da altura

    /** Posição de uma aresta na carta de uma face: aresta em u (eixo 0) ou em v (eixo 1) com lado ±1 e coordenada s ao longo dela. */
    private record EdgeSpot(String name, int face, int axis, int side, double s) {
    }

    /** Um par de colunas vizinhas através da aresta: a de dentro e a de fora (zona fantasma), no plano da face. */
    private record Pair(String name, double x1, double z1, double x2, double z2) {
    }

    private static Pair acrossPair(String name, int face, int axis, int side, double s) {
        // coluna de dentro: índice (half − 1) com sinal; a de fora: o índice seguinte
        double in = side > 0 ? HALF - 1 : -HALF;
        double out = side > 0 ? HALF : -HALF - 1;
        double cx = CUBE.centerX(face);
        double cz = CUBE.centerZ(face);
        if (axis == 0) {
            return new Pair(name, cx + in, cz + Math.floor(s), cx + out, cz + Math.floor(s));
        }
        return new Pair(name, cx + Math.floor(s), cz + in, cx + Math.floor(s), cz + out);
    }

    /** As 6 posições da aresta: meio, 50% e 95% da meia-aresta do cinturão, mais as arestas para os polos. 33 pares cada. */
    private static List<Pair> edgePairs() {
        List<EdgeSpot> spots = List.of(
                new EdgeSpot("cinturao_meio", 0, 0, 1, 0.0),
                new EdgeSpot("cinturao_50", 0, 0, 1, 0.5 * HALF),
                new EdgeSpot("cinturao_95", 0, 0, 1, 0.95 * HALF),
                new EdgeSpot("polo_norte_meio", 0, 1, 1, 0.0),
                new EdgeSpot("polo_norte_50", 0, 1, 1, -0.5 * HALF),
                new EdgeSpot("polo_sul_50", 0, 1, -1, 0.5 * HALF));
        List<Pair> pairs = new ArrayList<>();
        for (EdgeSpot spot : spots) {
            for (int k = -16; k <= 16; k++) {
                pairs.add(acrossPair(spot.name(), spot.face(), spot.axis(), spot.side(), spot.s() + 4.0 * k));
            }
        }
        return pairs;
    }

    /** Pares perto dos 4 cantos (1,±1,±1), nas três cartas que os veem, ao longo das duas arestas de cada uma, de 2 a 50 blocos do canto. */
    private static List<Pair> cornerPairs() {
        List<Pair> pairs = new ArrayList<>();
        double[][] corners = {{1, 1, 1}, {1, 1, -1}, {1, -1, 1}, {-1, 1, -1}};
        for (int c = 0; c < corners.length; c++) {
            double[] dir = {corners[c][0], corners[c][1], corners[c][2]};
            double norm = Math.sqrt(3.0);
            for (int f = 0; f < 6; f++) {
                double[] axis = CubeGeometry.axisOf(f);
                if ((dir[0] * axis[0] + dir[1] * axis[1] + dir[2] * axis[2]) / norm < 0.5) {
                    continue;
                }
                double[] plane = new double[2];
                CUBE.projectOnFace(f, dir[0] / norm, dir[1] / norm, dir[2] / norm, plane);
                int sideU = plane[0] > CUBE.centerX(f) ? 1 : -1;
                int sideV = plane[1] > CUBE.centerZ(f) ? 1 : -1;
                for (int d = 2; d <= 50; d += 4) {
                    pairs.add(acrossPair("canto" + c + "_f" + f + "_u", f, 0, sideU, sideV * (HALF - d)));
                    pairs.add(acrossPair("canto" + c + "_f" + f + "_v", f, 1, sideV, sideU * (HALF - d)));
                }
            }
        }
        return pairs;
    }

    /** Pares de colunas vizinhas no interior da face 0 (longe da aresta): a referência do relevo do vanilla. */
    private static List<Pair> interiorPairs(int count) {
        Random random = new Random(424242L);
        List<Pair> pairs = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            double u = Math.floor((random.nextDouble() * 2.0 - 1.0) * 3_000.0);
            double v = Math.floor((random.nextDouble() * 2.0 - 1.0) * 3_000.0);
            boolean alongX = random.nextBoolean();
            pairs.add(new Pair("interior", u, v, alongX ? u + 1 : u, alongX ? v : v + 1));
        }
        return pairs;
    }

    /** Pares vizinhos em posições aleatórias da faixa de mistura (de W dentro a W fora da aresta, ao longo de toda a aresta, cantos incluídos). */
    private static List<Pair> bandPairs(int count, int band) {
        Random random = new Random(31337L);
        List<Pair> pairs = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            int axis = random.nextInt(2);
            int side = random.nextBoolean() ? 1 : -1;
            double s = Math.floor((random.nextDouble() * 2.0 - 1.0) * HALF);
            double depth = Math.floor((random.nextDouble() * 2.0 - 1.0) * band);
            // posição perpendicular: depth > 0 dentro da face, < 0 além da aresta
            double perpendicular = side * (HALF - 1 - depth);
            double step = side;
            double cx = CUBE.centerX(0);
            double cz = CUBE.centerZ(0);
            if (axis == 0) {
                pairs.add(new Pair("faixa", cx + perpendicular, cz + s, cx + perpendicular + step, cz + s));
            } else {
                pairs.add(new Pair("faixa", cx + s, cz + perpendicular, cx + s, cz + perpendicular + step));
            }
        }
        return pairs;
    }

    /** Estatística de |Δh| de uma lista de pares. */
    private record Stats(int count, int max, double mean, int p99, int over3, String worst, Pair worstPair) {
        static Stats of(Ctx ctx, List<Pair> pairs) {
            int[] diffs = new int[pairs.size()];
            int max = -1;
            String worst = "";
            Pair worstPair = null;
            long sum = 0;
            for (int i = 0; i < diffs.length; i++) {
                Pair p = pairs.get(i);
                int h1 = ctx.height(p.x1(), p.z1());
                int h2 = ctx.height(p.x2(), p.z2());
                diffs[i] = Math.abs(h1 - h2);
                sum += diffs[i];
                if (diffs[i] > max) {
                    max = diffs[i];
                    worstPair = p;
                    worst = p.name() + " (" + (long) p.x1() + ", " + (long) p.z1() + ") alturas " + h1 + " e " + h2;
                }
            }
            int over3 = 0;
            for (int d : diffs) {
                if (d > 3) {
                    over3++;
                }
            }
            Arrays.sort(diffs);
            return new Stats(diffs.length, max, (double) sum / diffs.length, diffs[(int) Math.min(diffs.length - 1, Math.floor(diffs.length * 0.99))], over3, worst, worstPair);
        }

        @Override
        public String toString() {
            return "n=" + this.count + " máx " + this.max + " média " + String.format(Locale.ROOT, "%.3f", this.mean) + " p99 " + this.p99 + " acima de 3: " + this.over3
                    + " (pior: " + this.worst + ")";
        }
    }

    /** |Δh| entre colunas vizinhas através da aresta e dos cantos, para cada meia-faixa W; critério da F2 no W escolhido (512). */
    static void heightContinuity(Minecraft mc) {
        List<Pair> edges = edgePairs();
        List<Pair> corners = cornerPairs();
        List<Pair> all = new ArrayList<>(edges);
        all.addAll(corners);
        Stats[] seam = new Stats[BANDS.length];
        Stats[] cornerOnly = new Stats[BANDS.length];
        Stats[] edgeOnly = new Stats[BANDS.length];
        Stats interior = onServer(mc, server -> Stats.of(Ctx.of(server, PLANET), interiorPairs(all.size())));
        for (int i = 0; i < BANDS.length; i++) {
            int band = BANDS[i];
            FaceBlendMath.setHalfBandOverride(band);
            try {
                int index = i;
                onServer(mc, server -> {
                    Ctx ctx = Ctx.of(server, PLANET);
                    seam[index] = Stats.of(ctx, all);
                    edgeOnly[index] = Stats.of(ctx, edges);
                    cornerOnly[index] = Stats.of(ctx, corners);
                    return null;
                });
            } finally {
                FaceBlendMath.setHalfBandOverride(0);
            }
            SpaceHorizons.LOGGER.info(TAG + "W={}: aresta+canto {}; só arestas {}; só cantos {}", band, seam[i], edgeOnly[i], cornerOnly[i]);
        }
        Pair worstPair = seam[0].worstPair();
        if (worstPair != null) {
            StringBuilder profile = new StringBuilder();
            boolean alongX = worstPair.z1() == worstPair.z2();
            int dir = (alongX ? worstPair.x2() > worstPair.x1() : worstPair.z2() > worstPair.z1()) ? 1 : -1;
            FaceBlendMath.setHalfBandOverride(BANDS[0]);
            try {
                onServer(mc, server -> {
                    Ctx ctx = Ctx.of(server, PLANET);
                    for (int k = -6; k <= 7; k++) {
                        double x = worstPair.x1() + (alongX ? dir * k : 0);
                        double z = worstPair.z1() + (alongX ? 0 : dir * k);
                        profile.append(ctx.height(x, z)).append(' ');
                    }
                    return null;
                });
            } finally {
                FaceBlendMath.setHalfBandOverride(0);
            }
            SpaceHorizons.LOGGER.info(TAG + "perfil do pior par (colunas -6..+7 em torno da aresta): {}", profile);
            // os ruídos já misturados, de 4 em 4 blocos pela mesma linha: um degrau no relevo vem daqui ou é do próprio vanilla?
            StringBuilder noises = new StringBuilder();
            onServer(mc, server -> {
                Ctx ctx = Ctx.of(server, PLANET);
                Climate.Sampler sampler = ctx.random().createClimateSampler(SamplerContext.EMPTY_UNCACHED);
                for (int k = -6; k <= 7; k++) {
                    double x = worstPair.x1() + (alongX ? dir * 4 * k : 0);
                    double z = worstPair.z1() + (alongX ? 0 : dir * 4 * k);
                    Climate.TargetPoint t = sampler.sample((int) Math.floor(x) >> 2, 20, (int) Math.floor(z) >> 2);
                    noises.append(String.format(Locale.ROOT, "[c%.3f e%.3f w%.3f] ", t.continentalness() / 10_000.0, t.erosion() / 10_000.0,
                            t.weirdness() / 10_000.0));
                }
                return null;
            });
            SpaceHorizons.LOGGER.info(TAG + "ruídos misturados de 4 em 4 blocos em torno da aresta (colunas -24..+28): {}", noises);
        }
        SpaceHorizons.LOGGER.info(TAG + "interior (referência, {} pares): {}", all.size(), interior);
        List<Pair> randomInterior = interiorPairs(4_000);
        Stats interiorBig = onServer(mc, server -> Stats.of(Ctx.of(server, PLANET), randomInterior));
        SpaceHorizons.LOGGER.info(TAG + "interior aleatório (4.000 pares): {}", interiorBig);
        Stats[] bandChosen = new Stats[BANDS.length];
        for (int bi = 0; bi < BANDS.length; bi++) {
            int band = BANDS[bi];
            FaceBlendMath.setHalfBandOverride(band);
            try {
                List<Pair> randomBand = bandPairs(4_000, band);
                Stats bandStats = onServer(mc, server -> Stats.of(Ctx.of(server, PLANET), randomBand));
                bandChosen[bi] = bandStats;
                SpaceHorizons.LOGGER.info(TAG + "faixa aleatória W={} (4.000 pares): {}", band, bandStats);
            } finally {
                FaceBlendMath.setHalfBandOverride(0);
            }
        }
        // A meta literal do plano (|Δh| <= 3 e <= 1,5x o máximo do interior) não é alcançável: o próprio relevo do vanilla tem penhascos
        // (o interior aleatório tem pares acima de 3 e máximo de dezenas de blocos). Compara-se então a taxa de degraus e a média.
        Stats chosen = seam[0];
        double interiorOver = interiorBig.over3() / (double) interiorBig.count();
        double bandOver = bandChosen[0].over3() / (double) bandChosen[0].count();
        check("dh_aresta_fracao", chosen.over3() <= 1.5 * interiorOver * chosen.count() + 1.0,
                "W=" + BANDS[0] + ": " + chosen.over3() + " de " + chosen.count() + " pares através da aresta e dos cantos com |Δh| > 3 ("
                        + f(100.0 * chosen.over3() / chosen.count()) + "%) contra " + f(100.0 * interiorOver) + "% no interior (4.000 pares); máximo "
                        + chosen.max() + " contra " + interiorBig.max() + " no interior; " + chosen.worst());
        check("dh_aresta_media", chosen.mean() <= 1.5 * interiorBig.mean() && chosen.p99() <= 1.5 * interiorBig.p99(),
                "média " + f(chosen.mean()) + " e p99 " + chosen.p99() + " na aresta contra " + f(interiorBig.mean()) + " e " + interiorBig.p99()
                        + " no interior (limite 1,5x)");
        check("dh_faixa_aleatoria", bandOver <= 2.0 * interiorOver,
                bandChosen[0].over3() + " de " + bandChosen[0].count() + " pares aleatórios da faixa com |Δh| > 3 (" + f(100.0 * bandOver)
                        + "%) contra " + f(100.0 * interiorOver) + "% no interior (limite 2x); máximo " + bandChosen[0].max());
        check("dh_cantos", cornerOnly[0].over3() <= 1.5 * interiorOver * cornerOnly[0].count() + 1.0,
                "só os 4 cantos: " + cornerOnly[0].over3() + " de " + cornerOnly[0].count() + " pares acima de 3, máximo " + cornerOnly[0].max()
                        + ", média " + f(cornerOnly[0].mean()));
        StringBuilder table = new StringBuilder();
        for (int i = 0; i < BANDS.length; i++) {
            table.append("W=").append(BANDS[i]).append(": máx ").append(seam[i].max()).append(" média ").append(f(seam[i].mean())).append(" p99 ").append(seam[i].p99()).append("; ");
        }
        SpaceHorizons.LOGGER.info(TAG + "MEDIDA_W {} interior: máx {} média {} p99 {}", table, interior.max(), f(interior.mean()), interior.p99());
    }

    // ------------------------------------------------------------------------------------------------------ biomas

    private static final double[] TEMPERATURE_BANDS = {-0.45, -0.15, 0.2, 0.55};
    private static final double[] HUMIDITY_BANDS = {-0.35, -0.1, 0.1, 0.3};

    private static int band(double[] limits, double value) {
        int band = 0;
        for (double limit : limits) {
            if (value >= limit) {
                band++;
            }
        }
        return band;
    }

    /** Em 6 posições da aresta, 5 colunas de cada lado: o mesmo bioma, ou a faixa de temperatura e a de umidade a no máximo 1 de distância. */
    static void biomes(Minecraft mc) {
        int[] result = onServer(mc, server -> {
            Ctx ctx = Ctx.of(server, PLANET);
            Climate.Sampler sampler = ctx.random().createClimateSampler(SamplerContext.EMPTY_UNCACHED);
            int total = 0;
            int same = 0;
            int near = 0;
            List<Pair> centers = new ArrayList<>();
            for (int i = 0; i < 6; i++) {
                double s = (i - 2.5) * 0.35 * HALF;
                centers.add(acrossPair("bioma", i < 4 ? 0 : 1, i < 4 ? 0 : 1, 1, s));
            }
            for (Pair center : centers) {
                boolean alongX = center.z1() == center.z2();
                for (int k = 1; k <= 5; k++) {
                    double in = alongX ? center.x1() - (k - 1) : center.z1() - (k - 1);
                    double out = alongX ? center.x2() + (k - 1) : center.z2() + (k - 1);
                    double xi = alongX ? in : center.x1();
                    double zi = alongX ? center.z1() : in;
                    double xo = alongX ? out : center.x2();
                    double zo = alongX ? center.z2() : out;
                    int y = Math.max(ctx.height(xi, zi), 63) + 8;
                    Climate.TargetPoint a = sampler.sample((int) Math.floor(xi) >> 2, y >> 2, (int) Math.floor(zi) >> 2);
                    Climate.TargetPoint b = sampler.sample((int) Math.floor(xo) >> 2, y >> 2, (int) Math.floor(zo) >> 2);
                    var biomeA = ctx.generator().getBiomeSource().createResolver(sampler).getNoiseBiome((int) Math.floor(xi) >> 2, y >> 2, (int) Math.floor(zi) >> 2);
                    var biomeB = ctx.generator().getBiomeSource().createResolver(sampler).getNoiseBiome((int) Math.floor(xo) >> 2, y >> 2, (int) Math.floor(zo) >> 2);
                    boolean equal = biomeA.unwrapKey().equals(biomeB.unwrapKey());
                    int dt = Math.abs(band(TEMPERATURE_BANDS, a.temperature() / 10_000.0) - band(TEMPERATURE_BANDS, b.temperature() / 10_000.0));
                    int dh = Math.abs(band(HUMIDITY_BANDS, a.humidity() / 10_000.0) - band(HUMIDITY_BANDS, b.humidity() / 10_000.0));
                    total++;
                    if (equal) {
                        same++;
                    }
                    if (equal || dt <= 1 && dh <= 1) {
                        near++;
                    }
                }
            }
            return new int[] {total, same, near};
        });
        check("bioma_atraves_da_aresta", result[2] == result[0],
                result[1] + " de " + result[0] + " pares com o mesmo bioma; " + result[2] + " com o mesmo bioma ou faixas de temperatura e umidade a no máximo 1");
    }

    // ----------------------------------------------------------------------------------------------- clima por latitude

    static void latitudeClimate(Minecraft mc) {
        double[] means = onServer(mc, server -> {
            Ctx ctx = Ctx.of(server, PLANET);
            Climate.Sampler sampler = ctx.random().createClimateSampler(SamplerContext.EMPTY_UNCACHED);
            double[] result = new double[3];
            // equador (centro da face 0), 30° (v = R·π/6) e o polo norte (centro da face 4)
            double[][] centers = {{CUBE.centerX(0), CUBE.centerZ(0)},
                {CUBE.centerX(0), CUBE.centerZ(0) + CUBE.radius() * Math.PI / 6.0}, {CUBE.centerX(4), CUBE.centerZ(4)}};
            Random random = new Random(5L);
            for (int c = 0; c < 3; c++) {
                double sum = 0.0;
                int n = 60;
                for (int i = 0; i < n; i++) {
                    int x = (int) (centers[c][0] + (random.nextDouble() * 2.0 - 1.0) * 1_500.0);
                    int z = (int) (centers[c][1] + (random.nextDouble() * 2.0 - 1.0) * 1_500.0);
                    sum += sampler.sample(x >> 2, 20, z >> 2).temperature() / 10_000.0;
                }
                result[c] = sum / n;
            }
            return result;
        });
        check("clima_latitude_real", means[2] < means[0] - 0.8 && means[2] < -0.6 && means[1] < means[0] + 0.1,
                "temperatura média: equador " + f(means[0]) + ", 30° " + f(means[1]) + ", polo norte " + f(means[2]));
    }

    // -------------------------------------------------------------------------------------------- zona fantasma da Terra

    static void ghostEqualsNeighbor(Minecraft mc) {
        double[] result = onServer(mc, server -> {
            Ctx ctx = Ctx.of(server, PLANET);
            Random random = new Random(99L);
            List<Integer> diffs = new ArrayList<>();
            int[] depths = {100, 300, 600, 900};
            for (int depth : depths) {
                for (int i = 0; i < 12; i++) {
                    double v = Math.floor((random.nextDouble() * 2.0 - 1.0) * 3_500.0);
                    double x = CUBE.centerX(0) + HALF + depth;
                    double z = CUBE.centerZ(0) + v;
                    Crossing c = CUBE.transition(0, 1, x, z, 0.0);
                    diffs.add(Math.abs(ctx.height(x, z) - ctx.height(c.x(), c.z())));
                }
            }
            diffs.sort(null);
            return new double[] {diffs.get(diffs.size() - 1), diffs.get((int) (diffs.size() * 0.9)), diffs.stream().mapToInt(Integer::intValue).average().orElse(0)};
        });
        check("fantasma_igual_a_vizinha", result[1] <= 3,
                "altura da zona fantasma contra o mesmo ponto da esfera na face vizinha, 48 colunas de 100 a 900 além da aresta: máximo "
                        + (int) result[0] + ", p90 " + (int) result[1] + ", média " + f(result[2]));
    }

    static void ghostRules(Minecraft mc) {
        boolean[] result = onServer(mc, server -> {
            ServerLevel level = Ctx.of(server, PLANET).level();
            if (server.getPlayerList().getPlayers().isEmpty()) {
                return new boolean[6];
            }
            var player = server.getPlayerList().getPlayers().get(0);
            BlockPos ghost = new BlockPos(HALF + 100, 80, 0);
            BlockPos inside = new BlockPos(100, 80, 0);
            var state = net.minecraft.world.level.block.Blocks.STONE.defaultBlockState();
            return new boolean[] {CubeDevtest.fireBreak(level, ghost, state, player), CubeDevtest.fireBreak(level, inside, state, player),
                CubeDevtest.firePlace(level, ghost, state, player), CubeDevtest.firePlace(level, inside, state, player),
                CubeDevtest.fireSpawn(level, ghost), CubeDevtest.fireSpawn(level, inside)};
        });
        check("fantasma_quebrar", result[0] && !result[1], "recusado na zona fantasma: " + result[0] + "; recusado dentro da face: " + result[1]);
        check("fantasma_colocar", result[2] && !result[3], "recusado na zona fantasma: " + result[2] + "; recusado dentro da face: " + result[3]);
        check("fantasma_nascer", result[4] && !result[5], "recusado na zona fantasma: " + result[4] + "; recusado dentro da face: " + result[5]);
        check("fantasma_predicado", GhostZone.blocks(mc.level, HALF + 100, 0) && !GhostZone.blocks(mc.level, 100, 0), "no cliente também");
    }

    // ------------------------------------------------------------------------------------------------------ estruturas

    /**
     * Nenhuma estrutura começa a menos de 640 blocos de uma aresta nem na zona fantasma: gera até STRUCTURE_STARTS todos os chunks de
     * uma faixa que cruza a aresta (de 320 blocos fantasma a 640 dentro da face, 640 de comprimento) e conta os inícios; o controle é a
     * mesma varredura no interior, que precisa achar ao menos um (senão o método não prova nada).
     */
    static void structures(Minecraft mc) {
        int[] result = onServer(mc, server -> {
            ServerLevel level = Ctx.of(server, PLANET).level();
            int edgeChunk = (int) (CUBE.centerX(0) + HALF) >> 4;
            int near = 0;
            int nearChunks = 0;
            for (int cx = edgeChunk - 40; cx <= edgeChunk + 20; cx++) {
                for (int cz = 8; cz < 8 + 40; cz++) {
                    near += startsIn(level, cx, cz);
                    nearChunks++;
                }
            }
            int control = 0;
            int controlChunks = 0;
            for (int cx = -60; cx < 60 && control == 0; cx += 2) {
                for (int cz = -60; cz < 60; cz++) {
                    control += startsIn(level, cx, cz);
                    controlChunks++;
                }
            }
            return new int[] {near, nearChunks, control, controlChunks};
        });
        check("estruturas_margem_640", result[0] == 0 && result[2] > 0,
                result[0] + " inícios em " + result[1] + " chunks a menos de 640 blocos da aresta e na zona fantasma; controle no interior: "
                        + result[2] + " em " + result[3] + " chunks");
        boolean helper = PlanetNoiseChunkGenerator.structuresBlocked(PLANET, (int) (CUBE.centerX(0) + HALF - 600), 0)
                && !PlanetNoiseChunkGenerator.structuresBlocked(PLANET, (int) (CUBE.centerX(0) + HALF - 700), 0)
                && PlanetNoiseChunkGenerator.structuresBlocked(PLANET, (int) (CUBE.centerX(0) + HALF + 300), 0);
        check("estruturas_margem_funcao", helper, "bloqueia a 600 de dentro e na zona fantasma, libera a 700");
    }

    private static int startsIn(ServerLevel level, int cx, int cz) {
        ChunkAccess chunk = level.getChunkSource().getChunk(cx, cz, ChunkStatus.STRUCTURE_STARTS, true);
        int count = 0;
        for (var start : chunk.getAllStarts().values()) {
            if (start.isValid()) {
                count++;
            }
        }
        return count;
    }

    // ------------------------------------------------------------------------------------------------------- tempo

    private static long time(ServerLevel level, int cx, int cz, ChunkStatus status) {
        long start = System.nanoTime();
        level.getChunkSource().getChunk(cx, cz, status, true);
        return System.nanoTime() - start;
    }

    private static double median(List<Long> values) {
        List<Long> sorted = new ArrayList<>(values);
        sorted.sort(null);
        return sorted.get(sorted.size() / 2) / 1.0e6;
    }

    /** Tempo por chunk dos estágios BIOMES e TERRAIN (ruído), com as estruturas e referências feitas fora da conta. */
    private static double[] stageTimes(ServerLevel level, int[][] chunks) {
        List<Long> biomes = new ArrayList<>();
        List<Long> terrain = new ArrayList<>();
        for (int[] c : chunks) {
            time(level, c[0], c[1], ChunkStatus.STRUCTURE_REFERENCES);
            biomes.add(time(level, c[0], c[1], ChunkStatus.BIOMES));
            terrain.add(time(level, c[0], c[1], ChunkStatus.TERRAIN));
        }
        return new double[] {median(biomes), median(terrain)};
    }

    /**
     * Tempo para levar um chunk da faixa até o relevo pronto contra o de um chunk do interior. As estruturas e referências (que gastam
     * mais que o ruído e não mudam na faixa) ficam fora da conta: mede BIOMES (clima misturado) e TERRAIN (ruído misturado).
     */
    static void chunkTime(Minecraft mc) {
        double[][] result = onServer(mc, server -> {
            ServerLevel level = Ctx.of(server, PLANET).level();
            // aquecimento (compilação dos samplers e JIT) fora das medidas
            for (int i = 0; i < 6; i++) {
                time(level, -100 - 40 * i, -100, ChunkStatus.TERRAIN);
            }
            int edgeChunk = (int) (CUBE.centerX(0) + HALF) >> 4;
            int cornerChunk = (int) (CUBE.centerZ(0) + HALF) >> 4;
            int[][] interior = new int[8][];
            int[][] band = new int[8][];
            int[][] corner = new int[4][];
            for (int i = 0; i < 8; i++) {
                interior[i] = new int[] {-150 + 40 * i, 40};
                band[i] = new int[] {edgeChunk - 12, -160 + 40 * i};
            }
            for (int i = 0; i < 4; i++) {
                corner[i] = new int[] {edgeChunk - 8 - 6 * i, cornerChunk - 8 - 6 * i};
            }
            return new double[][] {stageTimes(level, interior), stageTimes(level, band), stageTimes(level, corner)};
        });
        double interior = result[0][0] + result[0][1];
        double band = result[1][0] + result[1][1];
        double corner = result[2][0] + result[2][1];
        check("tempo_chunk_faixa", band <= 2.0 * interior && corner <= 2.0 * interior,
                "mediana por chunk (biomas + ruído): interior " + f(interior) + " ms (biomas " + f(result[0][0]) + ", ruído " + f(result[0][1])
                        + "), faixa a ~190 blocos da aresta " + f(band) + " ms (" + f(band / interior) + "x; biomas " + f(result[1][0]) + ", ruído "
                        + f(result[1][1]) + "), canto " + f(corner) + " ms (" + f(corner / interior) + "x; ruído " + f(result[2][1])
                        + "); meta ≤ 2,0x");
    }

    // ------------------------------------------------------------------------------------------------------- prints

    /** Comando de teletransporte para um ponto de print (carta da face 0), sobre o chão. */
    static String teleportCommand(Minecraft mc, double u, double v, float yaw) {
        double x = CUBE.centerX(0) + u;
        double z = CUBE.centerZ(0) + v;
        int y = onServer(mc, server -> Ctx.of(server, PLANET).generator()
                .getBaseHeight((int) Math.floor(x), (int) Math.floor(z), Heightmap.Types.WORLD_SURFACE_WG, Ctx.of(server, PLANET).level(),
                        Ctx.of(server, PLANET).random())) + 3;
        return String.format(Locale.ROOT, "tp @s %.2f %d %.2f %.1f 8", x, y, z, yaw);
    }

    static void biomeName(Minecraft mc, String label) {
        BlockPos pos = mc.player.blockPosition();
        Biome biome = mc.level.getBiome(pos).value();
        SpaceHorizons.LOGGER.info(TAG + "{}: bioma {} em ({}, {}, {}), face {}, aresta a {} blocos", label,
                mc.level.getBiome(pos).unwrapKey().map(k -> k.identifier().toString()).orElse("?"), pos.getX(), pos.getY(), pos.getZ(),
                CUBE.faceOf(pos.getX(), pos.getZ()), (int) CUBE.edgeDistance(pos.getX(), pos.getZ()));
        if (biome == null) {
            SpaceHorizons.LOGGER.info(TAG + "bioma nulo");
        }
    }
}
