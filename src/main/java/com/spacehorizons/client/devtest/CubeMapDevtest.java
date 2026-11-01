package com.spacehorizons.client.devtest;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;

import com.spacehorizons.SpaceHorizons;
import com.spacehorizons.planet.PlanetTerrain;
import com.spacehorizons.planet.PlanetTerrains;
import com.spacehorizons.planet.Planets;
import com.spacehorizons.planet.geometry.CubeGeometry;
import com.spacehorizons.planet.geometry.PlanetGeometries;
import com.spacehorizons.planet.geometry.WorldShape;
import com.spacehorizons.planet.map.PlanetMap;
import com.spacehorizons.planet.map.PlanetMapService;
import com.spacehorizons.planet.map.PlanetMapTerrain;

import net.minecraft.client.Minecraft;

/**
 * Só em dev: o autoteste {@code cubemap} da F5 do cubo-esfera ({@code docs/PLANO_CUBO_ESFERA.md}): a vista de longe do mundo em cubo.
 *
 * <ul>
 *   <li>o mapa global da Terra são seis mapas de face (6 x 513 x 513 nós de 320 blocos), calculados pelo gerador do mundo, e o tempo do bake
 *       fica dentro de 1,2x o do cilindro (~139 s);</li>
 *   <li>os nós do mapa são exatamente a altura do gerador no ponto do plano (amostras nas seis faces, bordas e cantos);</li>
 *   <li>prints a 1.000, 5.000 e 15.000 de altitude sobre o centro da face 0, o meio de uma aresta, um canto e o polo norte (a malha orbital),
 *       e a Terra vista do espaço (a esfera em seis grades).</li>
 * </ul>
 *
 * A geometria (deslizamento entre as cartas, quadro do nadir, vão entre a malha e os chunks) é conferida em JUnit
 * ({@code CubeMeshProjectionTest}); aqui entram o gerador de verdade e o que a câmera vê.
 */
final class CubeMapDevtest {
    private static final String TAG = "[AUTOTEST] CUBEMAP ";
    /** Bake do mapa equirretangular da Terra no cilindro (s), medido na F5: o teto do cubo é 1,2x isto. */
    static final double CYLINDER_BAKE_SECONDS = 139.0;
    static final double BAKE_LIMIT = 1.2 * CYLINDER_BAKE_SECONDS;

    /** Onde ficar para o print: nome e o ponto do plano (x, z). */
    record Spot(String name, double x, double z) {
    }

    static final int[] ALTITUDES = {1_000, 5_000, 15_000};

    private static int passed;
    private static int failed;

    private CubeMapDevtest() {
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

    /** Os quatro pontos dos prints: centro da face 0, meio da aresta 0/1, canto 0/1/4 e polo norte (centro da face 4). */
    static List<Spot> spots() {
        CubeGeometry cube = PlanetGeometries.cubeOf(Planets.EARTH);
        double half = cube.faceSize() / 2.0;
        // a 30 blocos da aresta, dentro da face (a malha e os chunks do lado de lá são a zona fantasma)
        return List.of(
                new Spot("centro_face0", cube.centerX(0), cube.centerZ(0)),
                new Spot("meio_aresta", cube.centerX(0) + half - 30.0, cube.centerZ(0)),
                new Spot("canto", cube.centerX(0) + half - 30.0, cube.centerZ(0) + half - 30.0),
                new Spot("polo_norte", cube.centerX(4), cube.centerZ(4)));
    }

    static void worldShape(Minecraft mc) {
        check("forma_do_mundo_cliente", WorldShape.current() == WorldShape.CUBE, "WorldShape=" + WorldShape.current());
        CubeGeometry cube = PlanetGeometries.cubeOf(Planets.EARTH);
        check("terra_em_cubo", cube != null && cube.faceSize() * 4 == Planets.EARTH.circumferenceBlocks(),
                cube == null ? "sem cubo" : "S=" + cube.faceSize() + " Gh=" + cube.ghostHalf());
    }

    /** O mapa da Terra no cliente: seis faces, o tempo do bake e os nós iguais ao gerador do servidor. */
    static void mapChecks(Minecraft mc) {
        PlanetMap map = PlanetTerrains.map(Planets.EARTH);
        PlanetTerrain terrain = PlanetTerrains.get(Planets.EARTH);
        boolean ready = map != null && terrain instanceof PlanetMapTerrain mapTerrain && mapTerrain.hasMap();
        check("mapa_pronto", ready, ready ? map.width() + "x" + map.height() + " x " + map.faces() + " faces" : "o mapa não ficou pronto");
        if (!ready) {
            return;
        }
        check("mapa_seis_faces", map.isCube() && map.faces() == 6 && map.width() == PlanetMap.DEFAULT_CUBE_CELLS + 1
                && Math.abs(map.cellSize() - 320.0) < 1.0e-9,
                "cubo=" + map.isCube() + " faces=" + map.faces() + " nós por lado=" + map.width() + " célula=" + f(map.cellSize()));
        double seconds = PlanetMapService.lastBakeSeconds();
        check("bake_do_mapa_no_tempo", seconds > 0.0 && seconds <= BAKE_LIMIT,
                f(seconds) + " s contra o limite de " + f(BAKE_LIMIT) + " s (1,2x os " + f(CYLINDER_BAKE_SECONDS) + " s do cilindro)");

        // nós iguais ao gerador: o mapa foi calculado pelo ponto (x, z) do plano de cada nó
        CubeGeometry cube = PlanetGeometries.cubeOf(Planets.EARTH);
        Random random = new Random(20261101L);
        List<int[]> nodes = new ArrayList<>();
        int n = map.width();
        for (int face = 0; face < 6; face++) {
            nodes.add(new int[] {face, 0, 0});
            nodes.add(new int[] {face, n - 1, n - 1});
            nodes.add(new int[] {face, n / 2, n / 2});
            for (int k = 0; k < 5; k++) {
                nodes.add(new int[] {face, random.nextInt(n), random.nextInt(n)});
            }
        }
        List<String> bad = new ArrayList<>();
        int total = onServerCount(mc, nodes, map, bad);
        check("mapa_nos_iguais_ao_gerador", bad.isEmpty(), total + " nós conferidos nas 6 faces (bordas, cantos e sorteados)" + (bad.isEmpty() ? "" : "; diferentes: " + bad));

        // a consulta pelo ponto do plano devolve o nó (no centro da face 0) e a mesma altura dos dois lados de uma aresta
        double cx = cube.centerX(0);
        double cz = cube.centerZ(0);
        double atCenter = map.heightAt(cx, cz);
        int nodeCenter = map.heightAtNode(0, n / 2, n / 2);
        check("mapa_consulta_no_centro_da_face", Math.abs(atCenter - nodeCenter) < 1.0e-6, "heightAt=" + f(atCenter) + " nó=" + nodeCenter);
        double edgeX = cx + cube.faceSize() / 2.0;
        double inside = map.heightAt(edgeX - 1.0, cz);
        double ghost = map.heightAt(edgeX + 1.0, cz);
        check("mapa_continuo_na_aresta", Math.abs(inside - ghost) < 4.0, "dentro=" + f(inside) + " zona fantasma=" + f(ghost));
    }

    private static int onServerCount(Minecraft mc, List<int[]> nodes, PlanetMap map, List<String> bad) {
        return CubeWorldDevtest.onServer(mc, server -> {
            CubeWorldDevtest.Ctx ctx = CubeWorldDevtest.Ctx.of(server, Planets.EARTH);
            int count = 0;
            for (int[] node : nodes) {
                int x = (int) Math.round(map.nodePlaneX(node[0], node[1]));
                int z = (int) Math.round(map.nodePlaneZ(node[0], node[2]));
                int expected = ctx.baseHeight(x, z) - 1;
                int got = map.heightAtNode(node[0], node[1], node[2]);
                count++;
                if (expected != got) {
                    bad.add(String.format(Locale.ROOT, "face %d (%d,%d) mapa=%d gerador=%d", node[0], node[1], node[2], got, expected));
                }
            }
            return count;
        });
    }

    /** Comando para ir ao ponto do plano na altitude (y = altitude sobre o nível do mar, 63), com a câmera inclinada para ver o horizonte. */
    static String teleportCommand(Spot spot, int altitude) {
        float pitch = altitude <= 1_000 ? 25.0F : altitude <= 5_000 ? 45.0F : 60.0F;
        return String.format(Locale.ROOT, "tp @s %.2f %d %.2f -90 %.1f", spot.x(), Planets.EARTH.seaLevel() + altitude, spot.z(), pitch);
    }
}
