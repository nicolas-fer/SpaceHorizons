package com.spacehorizons.client.devtest;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;

import com.spacehorizons.SpaceHorizons;
import com.spacehorizons.planet.PlanetDefinition;
import com.spacehorizons.planet.PlanetTerrains;
import com.spacehorizons.planet.Planets;
import com.spacehorizons.planet.SurfacePalette;
import com.spacehorizons.planet.SurfaceType;
import com.spacehorizons.planet.TerrainStyle;
import com.spacehorizons.planet.geometry.CubeGeometry;
import com.spacehorizons.planet.geometry.PlanetGeometries;
import com.spacehorizons.planet.geometry.WorldShape;
import com.spacehorizons.planet.terrain.ParametricTerrain;
import com.spacehorizons.space.SolarSystem;
import com.spacehorizons.space.SpaceClock;
import com.spacehorizons.space.SpaceFrame;
import com.spacehorizons.space.SunModel;
import com.spacehorizons.space.travel.TravelMath;
import com.spacehorizons.space.travel.TravelTransfers;
import com.spacehorizons.worldgen.PlanetChunkGenerator;
import com.spacehorizons.worldgen.PlanetNoiseChunkGenerator;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;

/**
 * Só em dev: o autoteste {@code cubeworld} da F4 do cubo-esfera ({@code docs/PLANO_CUBO_ESFERA.md}): o preset "Space Horizons
 * (cubo-esfera)" cria o mundo e gera cada corpo real (Terra, Lua, Marte, Vênus e Mercúrio).
 *
 * <ul>
 *   <li>forma do mundo, tipos de dimensão {@code *_cube}, geradores com a geometria do cubo e lado S = C/4 de cada corpo;</li>
 *   <li>20 amostras por corpo espalhadas nas 6 faces (e num canto): a altura do servidor (chunk gerado de verdade) igual a
 *       {@code terrain(dir)} analítico; na Terra (gerador vanilla) igual à do ruído e igual à do mesmo ponto visto da face vizinha;</li>
 *   <li>os dois polos de cada corpo: chegada, face 4 ou 5, chão sob o pé, céu aberto e o sol (no modelo, sobre o horizonte);</li>
 *   <li>uma aresta da Terra real: print antes e a travessia 0 → 1 pela zona fantasma.</li>
 * </ul>
 *
 * Tudo é medido no servidor sem andar; o jogador só é teleportado.
 */
final class CubeWorldDevtest {
    private static final String TAG = "[AUTOTEST] CUBEWORLD ";
    static final List<SolarSystem.Body> BODIES = List.of(SolarSystem.EARTH, SolarSystem.MOON, SolarSystem.MARS, SolarSystem.VENUS,
            SolarSystem.MERCURY);
    private static final int SAMPLES = 20;
    private static final int TOP_Y = 319;

    private static int passed;
    private static int failed;

    private CubeWorldDevtest() {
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

    static String name(SolarSystem.Body body) {
        return body.planet().id().getPath();
    }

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

    private record Ctx(ServerLevel level, ChunkGenerator generator, RandomState random) {
        static Ctx of(MinecraftServer server, PlanetDefinition planet) {
            ServerLevel level = TravelTransfers.findLevel(server, planet);
            if (level == null) {
                throw new IllegalStateException("sem a dimensão de " + planet.id());
            }
            return new Ctx(level, level.getChunkSource().getGenerator(), level.getChunkSource().randomState());
        }

        int baseHeight(double x, double z) {
            return this.generator.getBaseHeight((int) Math.floor(x), (int) Math.floor(z), Heightmap.Types.OCEAN_FLOOR_WG, this.level,
                    this.random);
        }
    }

    // ------------------------------------------------------------------------------------------------ forma do mundo

    /** O preset do cubo: forma, tipos de dimensão, geradores e tamanho das faces de cada corpo. */
    static void worldShape(Minecraft mc) {
        check("forma_do_mundo_cliente", WorldShape.current() == WorldShape.CUBE, "WorldShape=" + WorldShape.current());
        List<String> report = new ArrayList<>();
        boolean allOk = onServer(mc, server -> {
            boolean ok = WorldShape.current() == WorldShape.CUBE;
            report.add("servidor=" + WorldShape.current());
            for (SolarSystem.Body body : BODIES) {
                PlanetDefinition planet = body.planet();
                ServerLevel level = TravelTransfers.findLevel(server, planet);
                if (level == null) {
                    report.add(name(body) + ": SEM DIMENSÃO");
                    ok = false;
                    continue;
                }
                String type = level.dimensionTypeRegistration().unwrapKey().map(k -> k.identifier().getPath()).orElse("?");
                CubeGeometry cube = PlanetGeometries.cubeOf(planet);
                ChunkGenerator generator = level.getChunkSource().getGenerator();
                WorldShape generatorShape = generator instanceof PlanetNoiseChunkGenerator noise ? noise.shape()
                        : generator instanceof PlanetChunkGenerator plain ? plain.shape() : null;
                boolean bodyOk = type.equals(name(body) + "_cube") && cube != null && cube.faceCount() == 6
                        && cube.faceSize() == planet.circumferenceBlocks() / 4 && generatorShape == WorldShape.CUBE
                        && planet.circumferenceBlocks() % 64 == 0 && cube.faceSize() % 16 == 0;
                report.add(String.format(Locale.ROOT, "%s: tipo=%s S=%d gerador=%s/%s%s", name(body), type, cube == null ? 0 : cube.faceSize(),
                        generator.getClass().getSimpleName(), generatorShape, bodyOk ? "" : " <-- ERRADO"));
                ok &= bodyOk;
            }
            return ok;
        });
        check("preset_cubo_corpos_e_geradores", allOk, String.join(" | ", report));
    }

    // ------------------------------------------------------------------------------------------------ amostras

    /** Os pontos do plano (x, z) das amostras: 3 por face em posições sorteadas, mais perto do polo norte e de um canto. */
    static List<int[]> samplePoints(CubeGeometry cube, long seed) {
        Random random = new Random(seed);
        List<int[]> points = new ArrayList<>();
        int half = cube.faceSize() / 2 - 8;
        for (int i = 0; i < SAMPLES - 2; i++) {
            int face = i % 6;
            points.add(new int[] {(int) cube.centerX(face) + random.nextInt(2 * half + 1) - half,
                    (int) cube.centerZ(face) + random.nextInt(2 * half + 1) - half});
        }
        points.add(new int[] {(int) cube.centerX(4) + 3, (int) cube.centerZ(4) + 5});
        points.add(new int[] {(int) cube.centerX(0) + half - 20, (int) cube.centerZ(0) + half - 20});
        return points;
    }

    /**
     * 20 amostras de cada corpo no servidor: o chunk é gerado de verdade e a altura do chão tem de ser a do terreno analítico na
     * direção do ponto ({@code terrain(dir)}); a Terra (gerador vanilla) compara com a altura do ruído do gerador e, perto das arestas, com
     * a do mesmo ponto visto da face vizinha (zona fantasma).
     */
    static void samples(Minecraft mc) {
        for (SolarSystem.Body body : BODIES) {
            PlanetDefinition planet = body.planet();
            long start = System.nanoTime();
            String result = onServer(mc, server -> sampleBody(server, planet));
            long ms = (System.nanoTime() - start) / 1_000_000L;
            boolean ok = result.startsWith("OK");
            check("amostras_" + name(body), ok, result + " (" + ms + " ms)");
        }
    }

    private static String sampleBody(MinecraftServer server, PlanetDefinition planet) {
        Ctx ctx = Ctx.of(server, planet);
        CubeGeometry cube = PlanetGeometries.cubeOf(planet);
        if (cube == null) {
            return "FALHOU: o planeta não é cubo";
        }
        List<int[]> points = samplePoints(cube, 20261101L + planet.seed());
        boolean parametric = planet.style() == TerrainStyle.PARAMETRIC;
        ParametricTerrain terrain = parametric ? (ParametricTerrain) PlanetTerrains.analytic(planet) : null;
        SurfacePalette palette = SurfacePalette.of(planet);
        int bad = 0;
        int ghostChecked = 0;
        int iceExplained = 0;
        int maxDiff = 0;
        StringBuilder detail = new StringBuilder();
        double[] dir = new double[3];
        double[] back = new double[3];
        double[] other = new double[2];
        for (int[] p : points) {
            int x = p[0];
            int z = p[1];
            cube.toDirection(x, z, dir);
            cube.fromDirection(dir[0], dir[1], dir[2], back);
            if (Math.abs(back[1] - x) > 1.0e-3 || Math.abs(back[2] - z) > 1.0e-3) {
                bad++;
                detail.append(" ida_e_volta(").append(x).append(',').append(z).append(')');
                continue;
            }
            ChunkAccess chunk = ctx.level().getChunk(Math.floorDiv(x, 16), Math.floorDiv(z, 16));
            int lx = Math.floorMod(x, 16);
            int lz = Math.floorMod(z, 16);
            int serverHeight;
            if (parametric) {
                serverHeight = TOP_Y;
                while (serverHeight > -64 && chunk.getBlockState(new BlockPos(x, serverHeight, z)).isAir()) {
                    serverHeight--;
                }
                int expected = Math.min(TOP_Y, (int) Math.round(terrain.heightAtDirection(dir[0], dir[1], dir[2])));
                SurfaceType type = terrain.typeAtDirection(dir[0], dir[1], dir[2]);
                BlockState top = chunk.getBlockState(new BlockPos(x, serverHeight, z));
                boolean block = top.getBlock() == palette.top(type).getBlock();
                maxDiff = Math.max(maxDiff, Math.abs(serverHeight - expected));
                if (serverHeight != expected || !block) {
                    bad++;
                    detail.append(String.format(Locale.ROOT, " (%d,%d)h=%d esperado=%d bloco=%s tipo=%s", x, z, serverHeight, expected,
                            top.getBlock().getDescriptionId(), type));
                }
            } else {
                // Terra: o chão do chunk gerado é o do ruído do gerador
                // ChunkAccess.getHeight devolve o y do bloco mais alto; getBaseHeight, o primeiro livre (+1)
                serverHeight = chunk.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, lx, lz) + 1;
                int noise = ctx.baseHeight(x, z);
                maxDiff = Math.max(maxDiff, Math.abs(serverHeight - noise));
                boolean ok = serverHeight == noise;
                if (!ok && serverHeight > noise) {
                    // o gelo do oceano congelado (e os icebergs), a neve e as árvores entra na superfície depois do ruído e sobe o mapa de altura
                    String top = chunk.getBlockState(new BlockPos(x, serverHeight - 1, z)).getBlock().getDescriptionId();
                    if (top.contains("ice") || top.contains("snow") || top.contains("leaves") || top.contains("log")) {
                        ok = true;
                        iceExplained++;
                    }
                }
                // perto de uma aresta: o mesmo ponto da esfera visto da face vizinha (zona fantasma) tem a mesma altura
                if (cube.edgeDistance(x, z) < 300.0) {
                    int face = cube.faceOf(x, z);
                    for (int g = 0; g < 6 && ok; g++) {
                        if (g == face) {
                            continue;
                        }
                        cube.projectOnFace(g, dir[0], dir[1], dir[2], other);
                        double edge = cube.edgeDistance(other[0], other[1]);
                        if (edge < 0.0 && edge > -300.0 && cube.faceOf(other[0], other[1]) == g) {
                            int ghost = ctx.baseHeight(other[0], other[1]);
                            ghostChecked++;
                            maxDiff = Math.max(maxDiff, Math.abs(ghost - noise));
                            if (Math.abs(ghost - noise) > 3) {
                                ok = false;
                                detail.append(String.format(Locale.ROOT, " fantasma(%d,%d)=%d contra %d", (int) other[0], (int) other[1], ghost, noise));
                            }
                        }
                    }
                }
                if (!ok) {
                    bad++;
                    detail.append(String.format(Locale.ROOT, " (%d,%d)h=%d ruído=%d topo=%s", x, z, serverHeight, noise,
                            chunk.getBlockState(new BlockPos(x, serverHeight - 1, z)).getBlock().getDescriptionId()));
                }
            }
        }
        return (bad == 0 ? "OK" : "FALHOU") + ": " + points.size() + " amostras em " + facesCovered(cube, points) + " faces, " + bad
                + " erradas, maior diferença " + maxDiff + (ghostChecked > 0 ? ", " + ghostChecked + " conferências pela zona fantasma" : "")
                + (iceExplained > 0 ? ", " + iceExplained + " colunas com gelo acima do ruído" : "")
                + detail;
    }

    private static int facesCovered(CubeGeometry cube, List<int[]> points) {
        boolean[] seen = new boolean[6];
        for (int[] p : points) {
            seen[cube.faceOf(p[0], p[1])] = true;
        }
        int n = 0;
        for (boolean s : seen) {
            n += s ? 1 : 0;
        }
        return n;
    }

    // ------------------------------------------------------------------------------------------------ polos

    /** Comando de ida ao polo ({@code north} ou {@code south}) do corpo. */
    static String poleCommand(SolarSystem.Body body, boolean north) {
        return "spacehorizons goto " + name(body) + " pole " + (north ? "north" : "south");
    }

    /**
     * Chegada ao polo: no corpo certo, no centro da face 4 (norte) ou 5 (sul), com chão sob o pé, céu aberto e o sol calculável.
     * No modelo o eixo de rotação é perpendicular à órbita, então no polo o sol fica sobre o horizonte (altura ~0; até 5° na Lua, cuja órbita é inclinada).
     */
    static void poleArrival(Minecraft mc, SolarSystem.Body body, boolean north) {
        String label = name(body) + (north ? " norte" : " sul");
        PlanetDefinition planet = body.planet();
        boolean inBody = mc.level != null && Planets.forLevel(mc.level).filter(planet::equals).isPresent();
        check("polo_dimensao_" + label, inBody, "dim=" + (mc.level == null ? "?" : mc.level.dimension().identifier()));
        if (!inBody) {
            return;
        }
        CubeGeometry cube = PlanetGeometries.cubeOf(planet);
        double px = mc.player.getX();
        double pz = mc.player.getZ();
        int face = cube.faceOf(px, pz);
        double[] dir = new double[3];
        cube.toDirection(px, pz, dir);
        double arc = Math.acos(Math.max(-1.0, Math.min(1.0, north ? dir[1] : -dir[1]))) * planet.radius();
        check("polo_face_e_posicao_" + label, face == (north ? 4 : 5) && arc < 5.0 && cube.edgeDistance(px, pz) > 1_000.0,
                "face=" + face + " arco até o polo=" + f(arc) + " blocos, aresta a " + (int) cube.edgeDistance(px, pz) + " blocos");

        // chão: o servidor diz a altura do terreno; o pé fica sobre ele
        int groundY = onServer(mc, server -> {
            Ctx ctx = Ctx.of(server, planet);
            if (planet.style() == TerrainStyle.PARAMETRIC) {
                return PlanetTerrains.analytic(planet).surfaceHeight((int) Math.floor(px), (int) Math.floor(pz));
            }
            return ctx.baseHeight(px, pz) - 1;
        });
        BlockPos feet = mc.player.blockPosition();
        boolean parametricBody = planet.style() == TerrainStyle.PARAMETRIC;
        // Terra: o polo é oceano congelado, o pé fica sobre o gelo (acima do chão do mar); nos outros corpos, sobre o chão
        BlockState below = mc.level.getBlockState(parametricBody ? new BlockPos(feet.getX(), groundY, feet.getZ()) : feet.below());
        boolean chunkLoaded = mc.level.getChunkSource().hasChunk(feet.getX() >> 4, feet.getZ() >> 4);
        boolean standing = parametricBody ? Math.abs(mc.player.getY() - (groundY + 1)) < 4.0 : mc.player.getY() >= groundY + 1 && mc.player.getY() < 80.0;
        check("polo_terreno_" + label, chunkLoaded && !below.isAir() && standing,
                String.format(Locale.ROOT, "chunk=%s chão y=%d bloco=%s pé y=%.2f", chunkLoaded, groundY, below.getBlock().getDescriptionId(),
                        mc.player.getY()));

        // calota: o polo é do tipo da calota no corpo por parâmetros; na Terra o bioma é frio
        if (planet.style() == TerrainStyle.PARAMETRIC) {
            SurfaceType type = PlanetTerrains.analytic(planet).surfaceType((int) Math.floor(px), (int) Math.floor(pz));
            SurfaceType cap = com.spacehorizons.planet.Planets.spec(planet).terrain().relief().orElseThrow().polar().capType();
            check("polo_calota_" + label, type == cap, "tipo no polo=" + type + " calota=" + cap);
        } else {
            var biome = mc.level.getBiome(feet);
            boolean cold = biome.value().coldEnoughToSnow(feet, mc.level.getSeaLevel());
            check("polo_frio_" + label, cold, "bioma=" + biome.unwrapKey().map(k -> k.identifier().toString()).orElse("?")
                    + " bloco do chão=" + below.getBlock().getDescriptionId());
        }

        // céu aberto e sol
        int skyLight = mc.level.getBrightness(LightLayer.SKY, feet);
        double clock = SpaceClock.ticks(mc.level);
        double[] sun = new double[3];
        SunModel.localDirection(body, px, pz, clock, sun);
        double norm = Math.sqrt(sun[0] * sun[0] + sun[1] * sun[1] + sun[2] * sun[2]);
        double effective = SunModel.effectiveClock(body, px, pz, clock);
        boolean sunOk = Double.isFinite(norm) && Math.abs(norm - 1.0) < 1.0e-6 && Double.isFinite(effective) && Math.abs(sun[1]) < 0.1;
        check("polo_ceu_e_sol_" + label, skyLight >= 10 && sunOk,
                String.format(Locale.ROOT, "luz do céu=%d sol (leste, cima, norte)=(%.3f, %.3f, %.3f) relógio efetivo=%.1f", skyLight, sun[0],
                        sun[1], sun[2], effective));
    }

    /** Comando que gira o jogador para o sol (sobre o horizonte, no polo) e o inclina um pouco para cima, para o print. */
    static String lookAtSunCommand(Minecraft mc, SolarSystem.Body body) {
        double[] sun = new double[3];
        SunModel.localDirection(body, mc.player.getX(), mc.player.getZ(), SpaceClock.ticks(mc.level), sun);
        float yaw = TravelMath.yawOf(sun[0], sun[2]);
        return String.format(Locale.ROOT, "tp @s ~ ~ ~ %.1f 4", yaw);
    }

    // ------------------------------------------------------------------------------------------------ aresta da Terra real

    private static final double EDGE_BEFORE = 60.0;
    private static double beforeX;
    private static double beforeZ;

    /** Comando para 60 blocos antes da aresta 0 → 1 (leste da face 0), olhando para ela, sobre o chão. */
    static String edgeCommand(Minecraft mc) {
        CubeGeometry cube = PlanetGeometries.cubeOf(Planets.EARTH);
        double x = cube.centerX(0) + cube.faceSize() / 2.0 - EDGE_BEFORE;
        double z = cube.centerZ(0);
        int y = onServer(mc, server -> Ctx.of(server, Planets.EARTH).baseHeight(x, z)) + 3;
        beforeX = x;
        beforeZ = z;
        return String.format(Locale.ROOT, "tp @s %.2f %d %.2f -90 8", x, y, z);
    }

    /** Comando para 1,5 bloco além da aresta, na zona fantasma: o próximo tick do servidor leva o jogador à face 1. */
    static String ghostCommand(Minecraft mc) {
        CubeGeometry cube = PlanetGeometries.cubeOf(Planets.EARTH);
        double x = cube.centerX(0) + cube.faceSize() / 2.0 + 1.5;
        double z = cube.centerZ(0);
        int y = onServer(mc, server -> Ctx.of(server, Planets.EARTH).baseHeight(x, z)) + 3;
        beforeX = x;
        beforeZ = z;
        return String.format(Locale.ROOT, "tp @s %.2f %d %.2f -90 8", x, y, z);
    }

    static void edgeBefore(Minecraft mc) {
        CubeGeometry cube = PlanetGeometries.cubeOf(Planets.EARTH);
        double px = mc.player.getX();
        double pz = mc.player.getZ();
        boolean inEarth = Planets.forLevel(mc.level).filter(Planets.EARTH::equals).isPresent();
        check("aresta_antes", inEarth && cube.faceOf(px, pz) == 0 && Math.abs(cube.edgeDistance(px, pz) - EDGE_BEFORE) < 3.0,
                "face=" + cube.faceOf(px, pz) + " aresta a " + f(cube.edgeDistance(px, pz)) + " blocos, y=" + f(mc.player.getY()));
    }

    static void edgeCrossed(Minecraft mc) {
        CubeGeometry cube = PlanetGeometries.cubeOf(Planets.EARTH);
        double px = mc.player.getX();
        double pz = mc.player.getZ();
        double[] a = new double[3];
        double[] b = new double[3];
        cube.toDirection(beforeX, beforeZ, a);
        cube.toDirection(px, pz, b);
        double arc = Math.acos(Math.max(-1.0, Math.min(1.0, a[0] * b[0] + a[1] * b[1] + a[2] * b[2]))) * Planets.EARTH.radius();
        int face = cube.faceOf(px, pz);
        // a coluna de destino está carregada e o jogador está de pé nela
        BlockPos feet = mc.player.blockPosition();
        boolean chunk = mc.level.getChunkSource().hasChunk(feet.getX() >> 4, feet.getZ() >> 4);
        check("aresta_travessia_0_para_1", face == 1 && !cube.isGhost(px, pz) && arc < 3.0 && chunk,
                String.format(Locale.ROOT, "face=%d fantasma=%s arco na esfera=%.2f bloco chunk=%s y=%.2f yaw=%.1f", face,
                        cube.isGhost(px, pz), arc, chunk, mc.player.getY(), mc.player.getYRot()));
    }

    // ------------------------------------------------------------------------------------------------ depois de reabrir

    /** O mundo reaberto continua em cubo: forma, tipos e geradores vêm do que foi salvo. */
    static void afterReload(Minecraft mc) {
        worldShape(mc);
    }

    /** O corpo na face do cubo em graus, para o log do print. */
    static String describe(Minecraft mc, SolarSystem.Body body) {
        double[] local = new double[3];
        SpaceFrame.toBodyFixed(body, mc.player.getX(), mc.player.getY(), mc.player.getZ(), local);
        double r = Math.sqrt(local[0] * local[0] + local[1] * local[1] + local[2] * local[2]);
        return String.format(Locale.ROOT, "%s: lat=%.2f° r=%.1f", name(body), Math.toDegrees(Math.asin(local[1] / r)), r);
    }
}
