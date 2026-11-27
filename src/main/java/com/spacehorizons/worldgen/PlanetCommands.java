package com.spacehorizons.worldgen;

import java.util.Locale;
import java.util.Set;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.spacehorizons.planet.PlanetDefinition;
import com.spacehorizons.planet.Planets;
import com.spacehorizons.planet.geometry.CubeGeometry;
import com.spacehorizons.planet.geometry.PlanetGeometries;
import com.spacehorizons.planet.map.PlanetMapService;
import com.spacehorizons.space.SolarSystem;
import com.spacehorizons.space.SpaceClock;
import com.spacehorizons.space.SpaceDimension;
import com.spacehorizons.space.SpaceFrame;
import com.spacehorizons.space.travel.Autopilot;
import com.spacehorizons.space.travel.BodyTransfer;
import com.spacehorizons.space.travel.TravelMath;
import com.spacehorizons.space.travel.TravelTransfers;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.Vec3Argument;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.phys.Vec3;

import org.jspecify.annotations.Nullable;

/**
 * Comandos de teste e de viagem:
 * /spacehorizons goto earth|moon (teleporte direto para a superfície, na face voltada para o outro corpo; vindo do espaço
 * aberto, dentro da zona do corpo, é a travessia contínua no mesmo ponto), /spacehorizons goto io|europa|ganymede|callisto|titan|enceladus
 * [x z] (sem argumentos, o ponto sob o planeta pai no relógio atual, ou o (x, z) dado), /spacehorizons goto mars|venus|mercury|ceres [x z]
 * (comando de dev: teleporte para a superfície, no ponto (0, 0) ou no (x, z) dado; em todos, vindo do espaço aberto e dentro da zona do
 * corpo, a travessia contínua no mesmo ponto),
 * /spacehorizons goto space [x y z] (para a
 * dimensão de espaço aberto: de um planeta, a travessia contínua no mesmo ponto do espaço; com x y z, para esse ponto da
 * dimensão) e /spacehorizons fly earth|moon|stop (piloto automático pelo espaço, com transferência entre dimensões).
 */
final class PlanetCommands {
    private PlanetCommands() {
    }

    static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("spacehorizons")
                .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(Commands.literal("goto")
                        .then(bodyNode("earth", SolarSystem.EARTH, true))
                        .then(bodyNode("moon", SolarSystem.MOON, true))
                        .then(bodyNode("mars", SolarSystem.MARS, false))
                        .then(bodyNode("venus", SolarSystem.VENUS, false))
                        .then(bodyNode("mercury", SolarSystem.MERCURY, false))
                        .then(bodyNode("io", SolarSystem.IO, true))
                        .then(bodyNode("europa", SolarSystem.EUROPA, true))
                        .then(bodyNode("ganymede", SolarSystem.GANYMEDE, true))
                        .then(bodyNode("callisto", SolarSystem.CALLISTO, true))
                        .then(bodyNode("ceres", SolarSystem.CERES, false))
                        .then(bodyNode("titan", SolarSystem.TITAN, true))
                        .then(bodyNode("enceladus", SolarSystem.ENCELADUS, true))
                        .then(Commands.literal("cubetest")
                                .executes(ctx -> gotoSurface(ctx.getSource(), Planets.CUBETEST, 0, 0))
                                .then(Commands.argument("x", IntegerArgumentType.integer())
                                        .then(Commands.argument("z", IntegerArgumentType.integer())
                                                .executes(ctx -> gotoSurface(ctx.getSource(), Planets.CUBETEST,
                                                        IntegerArgumentType.getInteger(ctx, "x"), IntegerArgumentType.getInteger(ctx, "z"))))))
                        .then(Commands.literal("cubetest_earth")
                                .executes(ctx -> gotoSurface(ctx.getSource(), Planets.CUBETEST_EARTH, 0, 0))
                                .then(Commands.argument("x", IntegerArgumentType.integer())
                                        .then(Commands.argument("z", IntegerArgumentType.integer())
                                                .executes(ctx -> gotoSurface(ctx.getSource(), Planets.CUBETEST_EARTH,
                                                        IntegerArgumentType.getInteger(ctx, "x"), IntegerArgumentType.getInteger(ctx, "z"))))))
                        .then(Commands.literal("space")
                                .executes(ctx -> gotoSpace(ctx.getSource(), null))
                                .then(Commands.argument("pos", Vec3Argument.vec3())
                                        .executes(ctx -> gotoSpace(ctx.getSource(), Vec3Argument.getVec3(ctx, "pos"))))))
                .then(Commands.literal("fly")
                        .then(Commands.literal("earth")
                                .executes(ctx -> fly(ctx.getSource(), SolarSystem.EARTH)))
                        .then(Commands.literal("moon")
                                .executes(ctx -> fly(ctx.getSource(), SolarSystem.MOON)))
                        .then(Commands.literal("stop")
                                .executes(ctx -> stopFlying(ctx.getSource())))));
    }

    /**
     * {@code /spacehorizons goto <corpo>}: sem argumentos (Terra: spawn; luas: o ponto voltado para o pai; os demais: o (0, 0)),
     * {@code <x> <z>} (coluna do plano da dimensão), e as formas do cubo-esfera {@code face <0..5> [u v]} (face e coordenadas
     * locais a partir do centro dela), {@code pole north|south} e {@code latlon <lat> <lon>} (graus; vale também no cilindro).
     */
    private static LiteralArgumentBuilder<CommandSourceStack> bodyNode(String name, SolarSystem.Body body, boolean facing) {
        LiteralArgumentBuilder<CommandSourceStack> node = Commands.literal(name)
                .executes(ctx -> facing ? gotoBody(ctx.getSource(), body) : gotoSurface(ctx.getSource(), body, 0, 0))
                .then(Commands.argument("x", IntegerArgumentType.integer())
                        .then(Commands.argument("z", IntegerArgumentType.integer())
                                .executes(ctx -> gotoSurface(ctx.getSource(), body,
                                        IntegerArgumentType.getInteger(ctx, "x"), IntegerArgumentType.getInteger(ctx, "z")))));
        node.then(Commands.literal("face")
                .then(Commands.argument("face", IntegerArgumentType.integer(0, 5))
                        .executes(ctx -> gotoFace(ctx.getSource(), body, IntegerArgumentType.getInteger(ctx, "face"), 0, 0))
                        .then(Commands.argument("u", IntegerArgumentType.integer())
                                .then(Commands.argument("v", IntegerArgumentType.integer())
                                        .executes(ctx -> gotoFace(ctx.getSource(), body, IntegerArgumentType.getInteger(ctx, "face"),
                                                IntegerArgumentType.getInteger(ctx, "u"), IntegerArgumentType.getInteger(ctx, "v")))))));
        node.then(Commands.literal("pole")
                .then(Commands.literal("north").executes(ctx -> gotoLatLon(ctx.getSource(), body, 90.0, 0.0)))
                .then(Commands.literal("south").executes(ctx -> gotoLatLon(ctx.getSource(), body, -90.0, 0.0))));
        node.then(Commands.literal("latlon")
                .then(Commands.argument("lat", DoubleArgumentType.doubleArg(-90.0, 90.0))
                        .then(Commands.argument("lon", DoubleArgumentType.doubleArg(-360.0, 360.0))
                                .executes(ctx -> gotoLatLon(ctx.getSource(), body, DoubleArgumentType.getDouble(ctx, "lat"),
                                        DoubleArgumentType.getDouble(ctx, "lon"))))));
        return node;
    }

    /** O ponto (x, z) do plano de uma face do cubo-esfera a (u, v) blocos do centro dela; {@code null} fora do cubo. */
    static double @Nullable [] facePoint(PlanetDefinition planet, int face, double u, double v) {
        CubeGeometry cube = PlanetGeometries.cubeOf(planet);
        if (cube == null) {
            return null;
        }
        return new double[] {cube.centerX(face) + u, cube.centerZ(face) + v};
    }

    /** O ponto (x, z) do plano de uma latitude e longitude (graus; norte +Y, longitude 0 em +X, leste +Z). */
    static double[] latLonPoint(PlanetDefinition planet, double latitude, double longitude) {
        double lat = Math.toRadians(latitude);
        double lon = Math.toRadians(longitude);
        double[] out = new double[3];
        PlanetGeometries.of(planet).fromDirection(Math.cos(lat) * Math.cos(lon), Math.sin(lat), Math.cos(lat) * Math.sin(lon), out);
        return new double[] {out[1], out[2]};
    }

    private static int gotoFace(CommandSourceStack source, SolarSystem.Body body, int face, int u, int v) throws CommandSyntaxException {
        double[] p = facePoint(body.planet(), face, u, v);
        if (p == null) {
            source.sendFailure(Component.literal("Este mundo é um cilindro (legado): não tem faces; use x z, pole ou latlon"));
            return 0;
        }
        return gotoSurface(source, body, (int) Math.floor(p[0]), (int) Math.floor(p[1]));
    }

    private static int gotoLatLon(CommandSourceStack source, SolarSystem.Body body, double latitude, double longitude)
            throws CommandSyntaxException {
        double[] p = latLonPoint(body.planet(), latitude, longitude);
        return gotoSurface(source, body, (int) Math.floor(p[0]), (int) Math.floor(p[1]));
    }

    /**
     * Leva o operador à superfície do corpo, no ponto voltado para o outro corpo (Terra: spawn; uma lua: sob o planeta pai, ver
     * {@link TravelMath#facingPoint(SolarSystem.Body, double, double[])}). Vindo do
     * espaço aberto e já dentro da zona do corpo (acima da superfície e até a altitude de saída), é a travessia contínua:
     * mesmo ponto do espaço, mesma velocidade e olhar, sem tela de carregamento.
     */
    private static int gotoBody(CommandSourceStack source, SolarSystem.Body body) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        PlanetDefinition planet = body.planet();
        String name = planet.id().getPath();
        if (SpaceDimension.is(player.level()) && TravelTransfers.isReady(player)) {
            double[] space = new double[3];
            SpaceDimension.toSpace(player.getX(), player.getY(), player.getZ(), space);
            double altitude = TravelMath.altitudeOver(body, SpaceClock.ticks(player.level()), space[0], space[1], space[2]);
            if (altitude > 0.0 && altitude <= TravelMath.exitAltitude(body) && TravelTransfers.transferFromSpace(player, body)) {
                source.sendSuccess(() -> Component.literal("De volta a " + name + " no mesmo ponto do espaço (altitude " + Math.round(altitude) + ")"), true);
                return 1;
            }
        }
        // procura pelo tipo de dimensão: com o tipo de mundo "Space Horizons" a Terra é o próprio Overworld
        ServerLevel level = TravelTransfers.findLevel(source.getServer(), planet);
        if (level == null) {
            source.sendFailure(Component.literal("Este mundo não tem a dimensão de " + name
                    + ": crie um mundo com o tipo \"Space Horizons\""));
            return 0;
        }
        double[] facing = new double[2];
        TravelMath.facingPoint(body, SpaceClock.ticks(level), facing);
        // heightmap real do chunk quando carregado, senão o do gerador do nível (nunca o mapa aproximado): fica sobre o chão ou a água
        int y = PlanetMapService.landingY(level, (int) Math.floor(facing[0]), (int) Math.floor(facing[1]));
        player.teleportTo(level, facing[0], y, facing[1], Set.<Relative>of(), player.getYRot(), player.getXRot(), false);
        Identifier dimension = level.dimension().identifier();
        source.sendSuccess(() -> Component.literal("Teleportado para a superfície de " + name + " em " + dimension + " (y=" + y + ")"), true);
        return 1;
    }

    /**
     * Teleporte de dev para a superfície de um planeta do sol (Marte, Vênus e Mercúrio): no chão da coluna (x, z). Vindo do espaço
     * aberto e já dentro da zona do corpo (acima da superfície e até a altitude de saída), é a travessia contínua no mesmo ponto
     * (como em {@link #gotoBody}); senão é o teleporte para a coluna.
     */
    private static int gotoSurface(CommandSourceStack source, SolarSystem.Body body, int x, int z) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        PlanetDefinition planet = body.planet();
        String name = planet.id().getPath();
        if (SpaceDimension.is(player.level()) && TravelTransfers.isReady(player)) {
            double[] space = new double[3];
            SpaceDimension.toSpace(player.getX(), player.getY(), player.getZ(), space);
            double altitude = TravelMath.altitudeOver(body, SpaceClock.ticks(player.level()), space[0], space[1], space[2]);
            if (altitude > 0.0 && altitude <= TravelMath.exitAltitude(body) && TravelTransfers.transferFromSpace(player, body)) {
                source.sendSuccess(() -> Component.literal("De volta a " + name + " no mesmo ponto do espaço (altitude " + Math.round(altitude) + ")"), true);
                return 1;
            }
        }
        ServerLevel level = TravelTransfers.findLevel(source.getServer(), planet);
        if (level == null) {
            source.sendFailure(Component.literal("Este mundo não tem a dimensão de " + name
                    + ": crie um mundo novo com o tipo \"Space Horizons\""));
            return 0;
        }
        // a barreira polar é do cilindro; o cubo-esfera não tem calota (as faces cobrem toda a esfera)
        int limit = PlanetGeometries.isCube(planet) ? Integer.MAX_VALUE : planet.maxLatitudeBlocks() - 2;
        int cz = Math.max(-limit, Math.min(limit, z));
        int y = PlanetMapService.landingY(level, x, cz);
        player.teleportTo(level, x + 0.5, y, cz + 0.5, Set.<Relative>of(), player.getYRot(), player.getXRot(), false);
        Identifier dimension = level.dimension().identifier();
        source.sendSuccess(() -> Component.literal("Teleportado para a superfície de " + name + " em " + dimension + " ("
                + x + ", " + y + ", " + cz + ")"), true);
        return 1;
    }

    /**
     * Teleporte de dev para a superfície de um planeta fora do SolarSystem (o planeta de teste do cubo-esfera): no chão da coluna
     * (x, z), sem travessia pelo espaço.
     */
    private static int gotoSurface(CommandSourceStack source, PlanetDefinition planet, int x, int z) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        String name = planet.id().getPath();
        // com o corpo de teste no sistema (-Dspacehorizons.cubetest=true), vindo do espaço dentro da zona dele é a travessia contínua
        SolarSystem.Body body = SolarSystem.bodyOf(planet).orElse(null);
        if (body != null && SpaceDimension.is(player.level()) && TravelTransfers.isReady(player)) {
            double[] space = new double[3];
            SpaceDimension.toSpace(player.getX(), player.getY(), player.getZ(), space);
            double altitude = TravelMath.altitudeOver(body, SpaceClock.ticks(player.level()), space[0], space[1], space[2]);
            if (altitude > 0.0 && altitude <= TravelMath.exitAltitude(body) && TravelTransfers.transferFromSpace(player, body)) {
                source.sendSuccess(() -> Component.literal("De volta a " + name + " no mesmo ponto do espaço (altitude " + Math.round(altitude) + ")"), true);
                return 1;
            }
        }
        ServerLevel level = TravelTransfers.findLevel(source.getServer(), planet);
        if (level == null) {
            source.sendFailure(Component.literal("Este mundo não tem a dimensão de " + name
                    + ": crie um mundo novo com o tipo \"Space Horizons\""));
            return 0;
        }
        // a barreira polar é do cilindro; o cubo-esfera não tem calota (as faces cobrem toda a esfera)
        int limit = PlanetGeometries.isCube(planet) ? Integer.MAX_VALUE : planet.maxLatitudeBlocks() - 2;
        int cz = Math.max(-limit, Math.min(limit, z));
        int y = PlanetMapService.landingY(level, x, cz);
        player.teleportTo(level, x + 0.5, y, cz + 0.5, Set.<Relative>of(), player.getYRot(), player.getXRot(), false);
        Identifier dimension = level.dimension().identifier();
        source.sendSuccess(() -> Component.literal("Teleportado para a superfície de " + name + " em " + dimension + " ("
                + x + ", " + y + ", " + cz + ")"), true);
        return 1;
    }

    /**
     * Leva o operador à dimensão de espaço aberto. De um planeta e sem coordenadas: a travessia contínua no mesmo ponto do
     * espaço (a posição, a velocidade e o olhar viram os da dimensão de espaço). Com x y z (coordenadas da dimensão de espaço,
     * as do F3 de lá): para esse ponto, parado; do próprio espaço é só um teleporte.
     */
    private static int gotoSpace(CommandSourceStack source, @Nullable Vec3 target) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        ServerLevel space = TravelTransfers.findSpace(source.getServer());
        if (space == null) {
            source.sendFailure(Component.literal("Este mundo não tem a dimensão de espaço: crie um mundo com o tipo \"Space Horizons\""));
            return 0;
        }
        if (SpaceDimension.is(player.level())) {
            if (target == null) {
                source.sendFailure(Component.literal("Você já está no espaço; informe x y z para ir a um ponto dele"));
                return 0;
            }
            if (!SpaceDimension.insideWorldLimit(target.x, target.y, target.z)) {
                return beyondWorldLimit(source, target);
            }
            player.teleportTo(space, target.x, target.y, target.z, Set.<Relative>of(), player.getYRot(), player.getXRot(), true);
            source.sendSuccess(() -> Component.literal("Teleportado no espaço para " + describeSpace(target.x, target.y, target.z)), true);
            return 1;
        }
        SolarSystem.Body from = Planets.forLevel(player.level()).flatMap(SolarSystem::bodyOf).orElse(null);
        if (from == null) {
            source.sendFailure(Component.literal("Este mundo não é um planeta do Space Horizons"));
            return 0;
        }
        if (!TravelTransfers.isReady(player)) {
            source.sendFailure(Component.literal("O jogador ainda está carregando; tente de novo"));
            return 0;
        }
        Vec3 at;
        if (target == null) {
            double[] p = new double[3];
            SpaceFrame.toSpace(from, SpaceClock.ticks(player.level()), player.getX(), player.getY(), player.getZ(), p);
            SpaceDimension.fromSpace(p[0], p[1], p[2], p);
            at = new Vec3(p[0], p[1], p[2]);
        } else {
            at = target;
        }
        if (!SpaceDimension.insideWorldLimit(at.x, at.y, at.z)) {
            return beyondWorldLimit(source, at);
        }
        boolean ok;
        if (target == null) {
            ok = TravelTransfers.transferToSpace(player, from);
        } else {
            ok = TravelTransfers.transfer(player, new BodyTransfer(null, target.x, target.y, target.z, 0.0, 0.0, 0.0,
                    player.getYRot(), player.getXRot()), space);
        }
        if (!ok) {
            source.sendFailure(Component.literal("A transferência para o espaço foi recusada"));
            return 0;
        }
        source.sendSuccess(() -> Component.literal("No espaço em " + describeSpace(at.x, at.y, at.z)), true);
        return 1;
    }

    /** Recusa o {@code goto space} para um ponto que o mundo não aceita ({@link SpaceDimension#insideWorldLimit}). */
    private static int beyondWorldLimit(CommandSourceStack source, Vec3 at) {
        source.sendFailure(Component.literal(String.format(Locale.ROOT,
                "O ponto (%.1f, %.1f, %.1f) fica além do limite do mundo (x e z até ±29.999.984, y até ±20.000.000): só a nave chega lá",
                at.x, at.y, at.z)));
        return 0;
    }

    /** Ponto da dimensão de espaço e o corpo mais próximo dele, para a mensagem do comando. */
    private static String describeSpace(double x, double y, double z) {
        double[] s = new double[3];
        SpaceDimension.toSpace(x, y, z, s);
        // só a Lua se move e só a mensagem usa isto: o relógio 0 basta para dizer "perto de quê"
        SolarSystem.Body nearest = TravelMath.nearestBody(0.0, s[0], s[1], s[2]);
        return String.format("(%.1f, %.1f, %.1f), perto de %s", x, y, z, nearest.planet().id().getPath());
    }

    private static int fly(CommandSourceStack source, SolarSystem.Body target) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        Component error = Autopilot.start(player, target);
        if (error != null) {
            source.sendFailure(error);
            return 0;
        }
        String name = target.planet().id().getPath();
        source.sendSuccess(() -> Component.literal("Piloto automático a caminho de " + name + " (/spacehorizons fly stop cancela)"), true);
        return 1;
    }

    private static int stopFlying(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        if (!Autopilot.stop(player)) {
            source.sendFailure(Component.literal("O piloto automático não está ativo"));
            return 0;
        }
        source.sendSuccess(() -> Component.literal("Piloto automático cancelado"), true);
        return 1;
    }
}
