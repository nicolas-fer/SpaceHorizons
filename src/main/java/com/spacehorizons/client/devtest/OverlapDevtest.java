package com.spacehorizons.client.devtest;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.spacehorizons.SpaceHorizons;
import com.spacehorizons.client.space.SkyObserver;
import com.spacehorizons.rocket.FlightMachine.Snapshot;
import com.spacehorizons.rocket.FlightMode;
import com.spacehorizons.rocket.RocketEntity;
import com.spacehorizons.space.SolarSystem;
import com.spacehorizons.space.SpaceClock;
import com.spacehorizons.space.flight.BodyPhysics;
import com.spacehorizons.space.flight.FlightState;
import com.spacehorizons.space.flight.FrameBridge;
import com.spacehorizons.space.flight.FrameBridge.Local;
import com.spacehorizons.space.flight.V3;

import net.minecraft.client.Minecraft;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Cenário {@code overlap} do autoteste (F1, rodada 5; docs/PLANO_PLANETAS_DISTANTES.md, seção 4.1 e D3): as esferas de influência da Terra e
 * de Vênus se sobrepõem na conjunção, e o corpo dominante de quem está na sobreposição é o de menor {@code r/SOI} (histerese de 5%). A nave
 * (o foguete de teste, sem empuxo) atravessa a fronteira da Terra para Vênus e, depois, de Vênus para a Terra, a velocidade constante sobre a
 * linha que liga os dois, num relógio de conjunção. Mede, a cada tick do servidor, o corpo dominante e a posição e a velocidade ABSOLUTAS
 * (em I): a troca tem de ser única em cada sentido, sem salto (a posição absoluta é contínua) e sem oscilar; e, a cada tick do cliente, a
 * direção aparente do sol, da Terra e de Vênus no céu (sem salto angular).
 */
final class OverlapDevtest {
    private static final String TAG = "[AUTOTEST] OVERLAP ";
    /** Velocidade da nave em I (blocos/tick): cruza os ~330.000 blocos da sobreposição em cerca de 1.100 ticks. */
    static final double SPEED = 300.0;
    /** Distância ao centro da Terra do ponto de partida da ida (dentro da esfera da Terra, antes da fronteira) e da volta (já na região de Vênus). */
    private static final double START_OUT = 450_000.0;
    private static final double START_BACK = 820_000.0;
    /** Ticks que a nave segue depois da troca (para pegar uma oscilação de volta). */
    private static final int TICKS_AFTER_SWAP = 250;
    private static final int MAX_TICKS = 6_000;
    /** Ticks iniciais ignorados (o estado posto à mão pode trocar de corpo uma vez no primeiro tick). */
    private static final int WARMUP = 5;
    /** Salto angular máximo por tick do cliente no céu (graus): 300 b/t a 270.000 blocos de Vênus são 0,06 graus. */
    private static final double MAX_SKY_JUMP_DEG = 0.25;

    private OverlapDevtest() {
    }

    /** Uma troca de corpo observada. */
    record Swap(int tick, SolarSystem.Body from, SolarSystem.Body to, double distEarth, double distVenus) {
        double rhoEarth() {
            return this.distEarth / BodyPhysics.of(SolarSystem.EARTH).soiRadius();
        }

        double rhoVenus() {
            return this.distVenus / BodyPhysics.of(SolarSystem.VENUS).soiRadius();
        }
    }

    // ---- estado de uma perna (ida ou volta)
    private static volatile boolean active;
    private static String leg = "";
    private static int ticks;
    private static int swapTick = -1;
    private static SolarSystem.Body lastBody;
    private static V3 lastAbs;
    private static V3 lastVel;
    private static double maxStep;
    private static double minStep;
    private static double maxVelJump;
    private static final List<Swap> SWAPS = new ArrayList<>();
    private static boolean registered;
    private static Swap outSwap;

    // ---- céu (cliente)
    private static double[][] lastSky;
    private static final double[] MAX_SKY = new double[3];
    private static int skySamples;

    /** O relógio (ticks do Overworld) da conjunção Terra-Vênus mais próxima de {@code from}: onde a distância entre os centros é mínima. */
    static double conjunctionClock(double from) {
        double best = Double.MAX_VALUE;
        double bestClock = from;
        double[] e = new double[3];
        double[] v = new double[3];
        for (double c = from; c < from + 400_000.0; c += 25.0) {
            SolarSystem.EARTH.positionAt(c, e);
            SolarSystem.VENUS.positionAt(c, v);
            double d = Math.sqrt((e[0] - v[0]) * (e[0] - v[0]) + (e[1] - v[1]) * (e[1] - v[1]) + (e[2] - v[2]) * (e[2] - v[2]));
            if (d < best) {
                best = d;
                bestClock = c;
            }
        }
        SpaceHorizons.LOGGER.info("{}conjunção Terra-Vênus no relógio {}: distância entre os centros {} (soma das esferas {})", TAG, f(bestClock), f(best),
                f(BodyPhysics.of(SolarSystem.EARTH).soiRadius() + BodyPhysics.of(SolarSystem.VENUS).soiRadius()));
        return bestClock;
    }

    /**
     * Põe o foguete (já com o jogador) na linha Terra-Vênus, a {@link #START_OUT} ou {@link #START_BACK} do centro da Terra, indo para Vênus
     * ({@code toVenus}) ou para a Terra, a {@link #SPEED}, sem empuxo, e liga a medição da perna {@code name}. Na primeira vez leva o foguete à
     * dimensão de espaço.
     */
    static void start(Minecraft mc, String name, boolean toVenus) {
        MinecraftServer server = mc.getSingleplayerServer();
        if (server == null) {
            return;
        }
        server.execute(() -> {
            ServerPlayer player = server.getPlayerList().getPlayers().get(0);
            RocketEntity rocket = MissionDevtest.rocketOf(player);
            if (rocket == null) {
                SpaceHorizons.LOGGER.error("{}o jogador não está no foguete", TAG);
                FlightDevtest.mark("failed");
                return;
            }
            double clock = SpaceClock.ticks(player.level());
            V3 venus = FrameBridge.absoluteInEarthSystem(SolarSystem.VENUS, clock, V3.ZERO);
            V3 u = venus.unit();
            double distance = toVenus ? START_OUT : START_BACK;
            V3 abs = u.times(distance);
            V3 vel = u.times(toVenus ? SPEED : -SPEED);
            Local local = FrameBridge.toSpaceDimension(SolarSystem.EARTH, clock, 1.0, abs, vel);
            boolean inSpace = com.spacehorizons.space.SpaceDimension.is(rocket.level());
            ServerLevel space = com.spacehorizons.space.travel.TravelTransfers.findSpace(server);
            if (space == null) {
                SpaceHorizons.LOGGER.error("{}o mundo não tem a dimensão de espaço", TAG);
                FlightDevtest.mark("failed");
                return;
            }
            rocket.flight().devtestSetSpaceState(local, clock, 1.0);
            rocket.setFlightMode(FlightMode.FLIGHT);
            Vec3 center = new Vec3(local.x(), local.y(), local.z());
            Vec3 park = com.spacehorizons.rocket.SpaceParking.pointFor(rocket.getUUID());
            rocket.setVirtualSpacePosition(center, clock);
            if (!inSpace) {
                Vec3 seat = rocket.passengerPositionAt(park, rocket.attitude(), player);
                net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(player,
                        new com.spacehorizons.space.travel.TravelTransferPayload(seat.x, seat.y, seat.z, player.getYRot(), player.getXRot()));
                rocket.teleport(new net.minecraft.world.level.portal.TeleportTransition(space, park, Vec3.ZERO, rocket.getYRot(), rocket.getXRot(),
                        net.minecraft.world.level.portal.TeleportTransition.DO_NOTHING));
            }
            leg = name;
            ticks = 0;
            swapTick = -1;
            lastBody = null;
            lastAbs = null;
            lastVel = null;
            maxStep = 0.0;
            minStep = Double.MAX_VALUE;
            maxVelJump = 0.0;
            SWAPS.clear();
            lastSky = null;
            java.util.Arrays.fill(MAX_SKY, 0.0);
            skySamples = 0;
            active = true;
            SpaceHorizons.LOGGER.info("{}perna '{}' começou: relógio {}, a {} blocos da Terra e {} de Vênus, {} b/t {}", TAG, name, f(clock), f(distance),
                    f(venus.length() - distance), f(SPEED), toVenus ? "para Vênus" : "para a Terra");
            if (!registered) {
                registered = true;
                NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class, e -> {
                    try {
                        onTick(e.getServer());
                    } catch (RuntimeException ex) {
                        SpaceHorizons.LOGGER.error(TAG + "medição falhou", ex);
                    }
                });
            }
        });
    }

    private static void onTick(MinecraftServer server) {
        if (!active || server.getPlayerList().getPlayers().isEmpty()) {
            return;
        }
        ServerPlayer player = server.getPlayerList().getPlayers().get(0);
        RocketEntity rocket = MissionDevtest.rocketOf(player);
        Snapshot snap = rocket == null ? null : rocket.flight().snapshot();
        FlightState st = snap == null ? null : snap.state();
        if (st == null) {
            return;
        }
        double clock = SpaceClock.ticks(player.level());
        ticks++;
        V3 abs = FrameBridge.absoluteInEarthSystem(st.body(), clock, st.r());
        V3 vel = FrameBridge.absoluteVelocityInEarthSystem(st.body(), clock, 1.0, st.r(), st.v());
        V3 venus = FrameBridge.absoluteInEarthSystem(SolarSystem.VENUS, clock, V3.ZERO);
        double distEarth = abs.length();
        double distVenus = abs.minus(venus).length();
        if (ticks > WARMUP) {
            if (lastAbs != null) {
                double step = abs.minus(lastAbs).length();
                maxStep = Math.max(maxStep, step);
                minStep = Math.min(minStep, step);
                maxVelJump = Math.max(maxVelJump, vel.minus(lastVel).length());
            }
            if (lastBody != null && st.body() != lastBody) {
                Swap swap = new Swap(ticks, lastBody, st.body(), distEarth, distVenus);
                SWAPS.add(swap);
                if (swapTick < 0) {
                    swapTick = ticks;
                }
                SpaceHorizons.LOGGER.info("{}TROCA no tick {}: {} -> {} a {} da Terra (r/SOI {}) e {} de Vênus (r/SOI {}); passo {} (menor até aqui {})", TAG, ticks,
                        swap.from().planet().id().getPath(), swap.to().planet().id().getPath(), f(distEarth), f(swap.rhoEarth()), f(distVenus), f(swap.rhoVenus()),
                        lastAbs == null ? "?" : f(abs.minus(lastAbs).length()), f(minStep));
            }
            lastBody = st.body();
            lastAbs = abs;
            lastVel = vel;
        }
        if (ticks % 200 == 0) {
            SpaceHorizons.LOGGER.info("{}[{}] t={} corpo={} a {} da Terra e {} de Vênus, v={}", TAG, leg, ticks, st.body().planet().id().getPath(), f(distEarth),
                    f(distVenus), f(vel.length()));
        }
        boolean after = swapTick > 0 && ticks - swapTick >= TICKS_AFTER_SWAP;
        if (after || ticks >= MAX_TICKS) {
            active = false;
            FlightDevtest.mark("overlap_done_" + leg);
        }
    }

    /** Cliente: amostra a direção aparente do sol, da Terra e de Vênus (um tick) e guarda o maior salto angular entre dois ticks. Verdadeiro quando a perna acabou. */
    static boolean sample(Minecraft mc) {
        if (FlightDevtest.reached("overlap_done_" + leg)) {
            return true;
        }
        if (!active || mc.level == null || mc.player == null || !com.spacehorizons.space.SpaceDimension.is(mc.level)) {
            return false;
        }
        double clock = SpaceClock.ticks(mc.level);
        java.util.Optional<SkyObserver> observer = SkyObserver.of(mc.level, mc.player.getX(), mc.player.getY(), mc.player.getZ(), clock);
        if (observer.isEmpty()) {
            return false;
        }
        double[] sun = new double[3];
        observer.get().sun(sun);
        var earth = observer.get().apparent(SolarSystem.EARTH);
        var venus = observer.get().apparent(SolarSystem.VENUS);
        double[][] now = {unit(sun[0], sun[1], sun[2]), unit(earth.x(), earth.y(), earth.z()), unit(venus.x(), venus.y(), venus.z())};
        if (lastSky != null) {
            for (int i = 0; i < 3; i++) {
                double dot = now[i][0] * lastSky[i][0] + now[i][1] * lastSky[i][1] + now[i][2] * lastSky[i][2];
                MAX_SKY[i] = Math.max(MAX_SKY[i], Math.toDegrees(Math.acos(Math.max(-1.0, Math.min(1.0, dot)))));
            }
        }
        lastSky = now;
        skySamples++;
        return false;
    }

    private static double[] unit(double x, double y, double z) {
        double n = Math.sqrt(x * x + y * y + z * z);
        return n == 0.0 ? new double[] {0.0, 0.0, 0.0} : new double[] {x / n, y / n, z / n};
    }

    /** Fim de uma perna: as verificações. {@code toVenus}: a perna foi da Terra para Vênus. */
    static void evaluate(Minecraft mc, String name, boolean toVenus) {
        SolarSystem.Body from = toVenus ? SolarSystem.EARTH : SolarSystem.VENUS;
        SolarSystem.Body to = toVenus ? SolarSystem.VENUS : SolarSystem.EARTH;
        String detail = SWAPS.stream().map(s -> String.format(Locale.ROOT, "tick %d %s->%s a %.0f da Terra e %.0f de Vênus", s.tick(), s.from().planet().id().getPath(),
                s.to().planet().id().getPath(), s.distEarth(), s.distVenus())).toList().toString();
        boolean single = SWAPS.size() == 1 && SWAPS.get(0).from() == from && SWAPS.get(0).to() == to;
        ShipDevtest.check("OVERLAP " + name + ": uma única troca " + from.planet().id().getPath() + " -> " + to.planet().id().getPath() + " (sem oscilar)", single, detail);
        if (!single) {
            return;
        }
        Swap swap = SWAPS.get(0);
        if (toVenus) {
            outSwap = swap;
        }
        // a regra de dominância: a troca acontece quando o r/SOI do corpo novo cai a 95% do r/SOI do atual
        double ratio = toVenus ? swap.rhoVenus() / swap.rhoEarth() : swap.rhoEarth() / swap.rhoVenus();
        ShipDevtest.check("OVERLAP " + name + ": a troca é pela dominância r/SOI (corpo novo a 95% do atual, tolerância de um passo)",
                ratio <= 0.95 + 0.02 && ratio >= 0.95 - 0.02, String.format(Locale.ROOT, "razão %.4f (r/SOI da Terra %.4f, de Vênus %.4f)", ratio, swap.rhoEarth(), swap.rhoVenus()));
        ShipDevtest.check("OVERLAP " + name + ": sem salto de posição (passo absoluto de um tick contra a velocidade de " + f(SPEED) + " b/t, a 25%)",
                maxStep <= SPEED * 1.25 && minStep >= SPEED * 0.75, String.format(Locale.ROOT, "passo de %.2f a %.2f blocos", minStep, maxStep));
        ShipDevtest.check("OVERLAP " + name + ": sem salto de velocidade absoluta (maior variação de um tick)", maxVelJump <= 1.0, String.format(Locale.ROOT, "%.4f b/t", maxVelJump));
        ShipDevtest.check("OVERLAP " + name + ": sem salto no céu (sol, Terra e Vênus: maior salto angular entre dois ticks do cliente)",
                skySamples > 100 && MAX_SKY[0] <= MAX_SKY_JUMP_DEG && MAX_SKY[1] <= MAX_SKY_JUMP_DEG && MAX_SKY[2] <= MAX_SKY_JUMP_DEG,
                String.format(Locale.ROOT, "%d amostras; sol %.4f, Terra %.4f, Vênus %.4f graus", skySamples, MAX_SKY[0], MAX_SKY[1], MAX_SKY[2]));
        if (!toVenus && outSwap != null) {
            ShipDevtest.check("OVERLAP histerese: a troca de volta acontece mais perto da Terra que a de ida (não é o mesmo ponto)",
                    swap.distEarth() < outSwap.distEarth() - 1_000.0, String.format(Locale.ROOT, "ida a %.0f da Terra, volta a %.0f", outSwap.distEarth(), swap.distEarth()));
        }
    }

    private static String f(double v) {
        return String.format(Locale.ROOT, "%.2f", v);
    }
}
