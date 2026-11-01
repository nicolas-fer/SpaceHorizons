package com.spacehorizons.client.devtest;

import java.util.Locale;

import com.spacehorizons.SpaceHorizons;
import com.spacehorizons.client.space.SpaceSun;
import com.spacehorizons.planet.PlanetDefinition;
import com.spacehorizons.planet.PlanetTerrain;
import com.spacehorizons.planet.PlanetTerrains;
import com.spacehorizons.planet.Planets;
import com.spacehorizons.planet.SurfacePalette;
import com.spacehorizons.planet.SurfaceType;
import com.spacehorizons.planet.atmosphere.AtmosphereModel;
import com.spacehorizons.space.SolarSystem;
import com.spacehorizons.space.SpaceDimension;
import com.spacehorizons.space.SpaceFrame;
import com.spacehorizons.space.SunModel;
import com.spacehorizons.space.flight.BodyPhysics;
import com.spacehorizons.space.flight.V3;
import com.spacehorizons.space.flight.Zones;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Só em dev: as conferências do autoteste {@code -PshOnly=venusmercury} (o roteiro fica no fim do AutoTest): F2 dos planetas distantes,
 * rodada 1. Vênus e Mercúrio como mundos: dimensão, gravidade, chão da paleta e relevo igual ao analítico, o sol (posição, sentido do dia),
 * a atmosfera da física de voo (densidade no chão e em altitude) e a travessia superfície ↔ espaço sem salto.
 */
final class VenusMercuryDevtest {
    private static final String TAG = "[AUTOTEST] VENUSMERCURY ";
    private static int passed;
    private static int failed;

    private VenusMercuryDevtest() {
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
        return String.format(Locale.ROOT, "%.3f", v);
    }

    static boolean on(Minecraft mc, SolarSystem.Body body) {
        return mc.level != null && Planets.forLevel(mc.level).filter(body.planet()::equals).isPresent();
    }

    /** Dimensão, gravidade, bloco do chão da paleta, pé no chão e relevo igual ao da função analítica numa grade de 25 colunas. */
    static void checkArrival(Minecraft mc, SolarSystem.Body body) {
        PlanetDefinition planet = body.planet();
        String name = planet.id().getPath();
        check(name + "_dimensao", on(mc, body), "dim=" + mc.level.dimension().identifier());
        double gravity = mc.player.getAttributeValue(Attributes.GRAVITY);
        double expected = 0.08 * Math.max(planet.surfaceGravity(), 0.05); // piso de 0,05 g do jogador a pé (PlanetGravity.MIN_WALK_GRAVITY)
        check(name + "_gravidade", Math.abs(gravity - expected) < 1e-6,
                String.format(Locale.ROOT, "atributo=%.5f esperado=%.5f", gravity, expected));
        PlanetTerrain terrain = PlanetTerrains.analytic(planet);
        int x = mc.player.getBlockX();
        int z = mc.player.getBlockZ();
        int top = terrain.surfaceHeight(x, z);
        BlockState ground = mc.level.getBlockState(new BlockPos(x, top, z));
        BlockState above = mc.level.getBlockState(new BlockPos(x, top + 1, z));
        SurfaceType type = terrain.surfaceType(x, z);
        BlockState paletteTop = SurfacePalette.of(planet).top(type);
        check(name + "_chao_da_paleta", ground.getBlock() == paletteTop.getBlock() && above.isAir(),
                "coluna (" + x + ", " + z + ") tipo=" + type + " y=" + top + " bloco=" + id(ground) + " esperado=" + id(paletteTop));
        check(name + "_pe_no_chao", Math.abs(mc.player.getY() - (top + 1)) < 3.0,
                String.format(Locale.ROOT, "y do jogador=%.2f chão=%d", mc.player.getY(), top));
        int worst = 0;
        for (int dx = -32; dx <= 32; dx += 16) {
            for (int dz = -32; dz <= 32; dz += 16) {
                int h = mc.level.getHeight(Heightmap.Types.WORLD_SURFACE, x + dx, z + dz) - 1;
                worst = Math.max(worst, Math.abs(h - terrain.surfaceHeight(x + dx, z + dz)));
            }
        }
        check(name + "_relevo_igual_ao_analitico", worst == 0, "maior diferença em 25 colunas=" + worst);
    }

    /** O sol a pino ao meio-dia (relógio 6000), o sentido do dia e a posição contra a direção geométrica ao sol. */
    static void checkSun(Minecraft mc, SolarSystem.Body body, boolean retrograde) {
        String name = body.planet().id().getPath();
        double x = mc.player.getX();
        double z = mc.player.getZ();
        double clock = SpaceSun.clock(mc.level);
        double[] sun = new double[3];
        SunModel.localDirection(SolarSystem.skyBodyOf(body.planet()), x, z, clock, sun);
        check(name + "_sol_a_pino_ao_meio_dia", sun[1] > 0.95 && Math.abs(clock - 6000.0) < 1.0,
                "relógio=" + f(clock) + " altura do sol=" + f(Math.toDegrees(Math.asin(sun[1]))) + " graus");

        // posição esperada: a direção geométrica do centro do corpo ao sol, levada aos eixos locais do ponto
        double[] dir = new double[3];
        SolarSystem.sunDirectionFrom(body, clock, dir);
        double[] expected = new double[3];
        SpaceFrame.spaceToLocal(body, clock, x, z, dir[0], dir[1], dir[2], expected);
        double dot = sun[0] * expected[0] + sun[1] * expected[1] + sun[2] * expected[2];
        double angle = Math.toDegrees(Math.acos(Math.max(-1.0, Math.min(1.0, dot / Math.sqrt(
                (expected[0] * expected[0] + expected[1] * expected[1] + expected[2] * expected[2]))))));
        check(name + "_sol_na_direcao_geometrica", angle < 3.0, "desvio entre o SunModel e a direção ao sol do sistema=" + f(angle) + " graus");

        // sentido do dia: antes do meio-dia o sol da Terra fica a leste (x > 0); o dia retrógrado de Vênus inverte
        double day = Planets.spec(body.planet()).dayLengthTicks();
        double[] earthBefore = new double[3];
        double[] earthAfter = new double[3];
        double[] before = new double[3];
        double[] after = new double[3];
        SunModel.localDirection(SolarSystem.EARTH, 0, 0, 6000.0 - 3000.0, earthBefore);
        SunModel.localDirection(SolarSystem.EARTH, 0, 0, 6000.0 + 3000.0, earthAfter);
        SunModel.localDirection(SolarSystem.skyBodyOf(body.planet()), x, z, 6000.0 - day / 8.0, before);
        SunModel.localDirection(SolarSystem.skyBodyOf(body.planet()), x, z, 6000.0 + day / 8.0, after);
        boolean earthEastBefore = earthBefore[0] > 0.0 && earthAfter[0] < 0.0;
        boolean sameAsEarth = before[0] > 0.0 && after[0] < 0.0;
        boolean opposite = before[0] < 0.0 && after[0] > 0.0;
        check(name + "_sentido_do_dia", earthEastBefore && (retrograde ? opposite : sameAsEarth),
                "sol x antes/depois do meio-dia: Terra " + f(earthBefore[0]) + "/" + f(earthAfter[0]) + ", " + name + " " + f(before[0]) + "/"
                        + f(after[0]) + (retrograde ? " (esperado retrógrado: nasce a oeste)" : " (esperado prógrado: nasce a leste)"));
    }

    /**
     * A atmosfera da física de voo no chão, a meia altura e acima do ar: a densidade que o arrasto, o calor e o paraquedas usam
     * ({@link BodyPhysics#dragDensity}) e o modelo que o cliente vê. Vênus: 4 no chão, caindo até 0 na espessura; Mercúrio: 0 em tudo.
     */
    static void checkAir(Minecraft mc, SolarSystem.Body body) {
        PlanetDefinition planet = body.planet();
        String name = planet.id().getPath();
        BodyPhysics physics = BodyPhysics.of(body);
        AtmosphereModel client = AtmosphereModel.of(planet);
        double ground = mc.player.getY() - planet.seaLevel();
        double dGround = physics.dragDensity(Math.max(0.0, ground));
        double dHigh = physics.dragDensity(1_650.0);
        double dTop = physics.dragDensity(3_500.0);
        boolean air = Planets.spec(planet).atmosphere().present();
        if (air) {
            double surface = Planets.spec(planet).atmosphere().surfaceDensity();
            check(name + "_densidade_no_chao", Math.abs(dGround - surface) < 1e-6 && surface == 4.0,
                    "altitude do jogador=" + f(ground) + " densidade=" + f(dGround) + " (esperado 4 vezes a da Terra)");
            check(name + "_densidade_em_altitude", dHigh > 0.0 && dHigh < dGround && dTop == 0.0,
                    "em 1.650: " + f(dHigh) + "; em 3.500: " + f(dTop) + " (cai até zero na espessura)");
            check(name + "_cliente_com_ar", client.present() && !client.isVacuum(ground) && client.needsOxygen(ground),
                    "presente=" + client.present() + " vácuo no chão=" + client.isVacuum(ground) + " precisa de oxigênio=" + client.needsOxygen(ground));
        } else {
            check(name + "_sem_densidade", dGround == 0.0 && dHigh == 0.0 && dTop == 0.0,
                    "no chão " + f(dGround) + ", em 1.650 " + f(dHigh) + ", em 3.500 " + f(dTop));
            check(name + "_cliente_sem_ar", !client.present() && client.isVacuum(ground), "presente=" + client.present() + " vácuo=" + client.isVacuum(ground));
        }
    }

    /**
     * A zona de espaço do corpo com o relógio e a posição vivos: a altitude de saída é {@code 5000·R/R_Terra}, a entrada só abaixo de 0,8 dela e
     * o jogador de dentro da zona está abaixo da saída.
     */
    static void checkZone(Minecraft mc, SolarSystem.Body body) {
        PlanetDefinition planet = body.planet();
        String name = planet.id().getPath();
        double clock = SpaceSun.clock(mc.level);
        double exit = Zones.exitAltitude(planet);
        double[] c = new double[3];
        body.positionAt(clock, c);
        V3 center = V3.of(c);
        double r = planet.radius();
        boolean near = Zones.shouldEnter(clock, center.plus(new V3(r + 0.5 * exit, 0, 0))) == body;
        boolean edge = Zones.shouldEnter(clock, center.plus(new V3(r + 0.79 * exit, 0, 0))) == body;
        boolean gap = Zones.shouldEnter(clock, center.plus(new V3(r + 0.9 * exit, 0, 0))) == null;
        boolean far = Zones.shouldEnter(clock, center.plus(new V3(r + 1.5 * exit, 0, 0))) == null;
        check(name + "_zona_de_espaco", near && edge && gap && far && Math.abs(exit - 5000.0 * r / Planets.EARTH.radius()) < 1e-6,
                "saída=" + f(exit) + " entra a 0,5=" + near + ", a 0,79=" + edge + "; não entra a 0,9=" + gap + ", a 1,5=" + far);
    }

    /** Posição absoluta do jogador no espaço (os eixos do SolarSystem), esteja ele na dimensão do corpo ou na de espaço. */
    static void logClocks(Minecraft mc, String label) {
        net.minecraft.server.MinecraftServer server = mc.getSingleplayerServer();
        double serverClock = server == null ? Double.NaN : server.submit(() -> com.spacehorizons.space.SpaceClock.ticks(server.overworld())).join();
        net.minecraft.server.level.ServerPlayer sp = server == null ? null : server.getPlayerList().getPlayer(mc.player.getUUID());
        SpaceHorizons.LOGGER.info(TAG + "RELOGIOS {}: cliente={} servidor={} jogador cliente=({}, {}, {}) servidor=({}, {})", label, f(SpaceSun.clock(mc.level)),
                f(serverClock), f(mc.player.getX()), f(mc.player.getY()), f(mc.player.getZ()), sp == null ? "?" : f(sp.getY()), sp == null ? "?" : f(sp.getX()));
    }

    static double[] spacePosition(Minecraft mc, SolarSystem.Body body) {
        double[] s = new double[3];
        double clock = SpaceSun.clock(mc.level);
        if (SpaceDimension.is(mc.level)) {
            SpaceDimension.toSpace(mc.player.getX(), mc.player.getY(), mc.player.getZ(), s);
        } else {
            SpaceFrame.toSpace(body, clock, mc.player.getX(), mc.player.getY(), mc.player.getZ(), s);
        }
        return s;
    }

    static void checkSeam(String name, double[] before, double[] after, double tolerance) {
        double d = Math.sqrt(Math.pow(after[0] - before[0], 2) + Math.pow(after[1] - before[1], 2) + Math.pow(after[2] - before[2], 2));
        check(name, d <= tolerance, "salto de posição=" + f(d) + " blocos (limite " + f(tolerance) + ") antes=(" + f(before[0]) + ", " + f(before[1])
                + ", " + f(before[2]) + ") depois=(" + f(after[0]) + ", " + f(after[1]) + ", " + f(after[2]) + ")");
    }

    /**
     * A troca sem salto quando o relógio do instante da troca não é conhecido ao tick: na dimensão de espaço (eixos E) o chão de Vênus e de Mercúrio
     * anda centenas de blocos por tick, então um tick de diferença entre o relógio do servidor e o que o cliente leu muda o ponto de E em centenas de
     * blocos, e o caminho é um arco (não uma reta ao longo da velocidade). Por isso a continuidade se mede no referencial fixo no corpo: de todos os
     * relógios de {@code clock - maxTicks} a {@code clock + maxTicks}, o que deixa a posição de chegada mais perto da esperada dá a distância, que tem
     * de ficar abaixo de {@code tolerance}. {@code gap} recebe o vetor (chegada convertida - esperado) para o relógio {@code clock + offset}.
     */
    static void checkSeamBodyFixed(String name, double clock, double maxTicks, double tolerance,
            java.util.function.DoubleFunction<double[]> gap) {
        double best = Double.MAX_VALUE;
        double bestOffset = 0.0;
        double[] bestGap = new double[3];
        for (double off = -maxTicks; off <= maxTicks + 1.0e-9; off += 0.001) {
            double[] d = gap.apply(clock + off);
            double dist = Math.sqrt(d[0] * d[0] + d[1] * d[1] + d[2] * d[2]);
            if (dist < best) {
                best = dist;
                bestOffset = off;
                bestGap = d;
            }
        }
        check(name, best <= tolerance, "distância no referencial do corpo=" + f(best) + " (" + f(bestGap[0]) + ", " + f(bestGap[1]) + ", " + f(bestGap[2]) + ")" + " blocos (limite " + f(tolerance) + ") com o relógio "
                + f(bestOffset) + " ticks adiante do lido (procura em ±" + f(maxTicks) + ")");
    }

    private static String id(BlockState state) {
        return BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
    }
}
