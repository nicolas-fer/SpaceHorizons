package com.spacehorizons.client.devtest;

import java.util.Locale;

import org.jspecify.annotations.Nullable;

import com.spacehorizons.SpaceHorizons;
import com.spacehorizons.planet.PlanetDefinition;
import com.spacehorizons.planet.PlanetTerrains;
import com.spacehorizons.rocket.FlightMachine.Snapshot;
import com.spacehorizons.rocket.RocketControlPayload;
import com.spacehorizons.rocket.RocketEntity;
import com.spacehorizons.space.SolarSystem;
import com.spacehorizons.space.SpaceClock;
import com.spacehorizons.space.flight.BodyPhysics;
import com.spacehorizons.space.flight.FlightState;
import com.spacehorizons.space.flight.FrameBridge;
import com.spacehorizons.space.flight.Planner;
import com.spacehorizons.space.travel.TravelTransfers;

import net.minecraft.client.Minecraft;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Cenário {@code mission} do autoteste: a MISSÃO COMPLETA (Terra → órbita baixa → TLI → captura na Lua → pouso → decolagem → volta →
 * reentrada → pouso) com o foguete de verdade, no servidor. O {@link MissionPilot} faz o que o jogador faria: lê o instantâneo de voo
 * do foguete e manda o comando de controle (como se o cliente mandasse o pacote). A montagem do foguete é do {@link FlightDevtest}
 * (voo {@code M}); aqui ficam o piloto, o acoplamento com o mundo e os marcos ({@code phase_<FASE>}) que o cliente espera para tirar os prints.
 */
final class MissionDevtest {
    private static final String TAG = "[AUTOTEST] MISSION ";

    private static boolean registered;
    private static boolean armed;
    private static @Nullable MissionPilot pilot;
    private static MissionPilot.Phase lastPhase = MissionPilot.Phase.PAD;
    private static MissionPilot.@Nullable Out current;
    private static int ticks;
    private static double lastClock = Double.NaN;
    private static long startNanos;
    private static double msptSum;
    private static double msptMax;
    private static int msptCount;
    private static long tickStartNanos;

    private MissionDevtest() {
    }

    /** Libera o piloto da missão (o foguete já está montado e o jogador sentado). */
    static void go(Minecraft mc) {
        goFrom(mc, null);
    }

    /**
     * O mesmo piloto a partir de uma fase ({@code null} = do começo): a descida da nave (shipdescent) usa {@code EARTH_LANDING} com a nave já
     * na atmosfera. O foguete (ou a nave) já está no ar ou no chão e o jogador sentado.
     */
    static void goFrom(Minecraft mc, MissionPilot.@Nullable Phase from) {
        goFrom(mc, from, false);
    }

    /** O piloto da viagem a Marte (cenário {@code marstrip}): depois da órbita baixa segue as fases {@code MARS_*}. */
    static void goMars(Minecraft mc) {
        goFrom(mc, null, true);
    }

    /** O piloto da decolagem de Marte, órbita e descida de volta (cenário {@code marsorbit}); fica {@code orbitTicks} ticks em órbita. */
    static void goMarsLaunch(Minecraft mc, int orbitTicks) {
        marsLaunchTicks = orbitTicks;
        goFrom(mc, null, false);
    }

    private static int marsLaunchTicks = -1;
    /** Decolagem e pouso numa lua de Júpiter (F3, {@code moonsland}): o par de pouso e os ticks em órbita; null = sem. */
    private static @Nullable Planner moonPlanner;

    /** O piloto da decolagem de uma lua de Júpiter, órbita, descida e pouso (cenário {@code moonsland}); as conferências saem ao fim da missão. */
    static void goMoonLaunch(Minecraft mc, Planner landing, int orbitTicks) {
        moonPlanner = landing;
        marsLaunchTicks = orbitTicks;
        moonChecks = true;
        goFrom(mc, null, false);
    }

    private static boolean moonChecks;
    /** Prefixo das verificações de missão perdida: o destino ({@code ioland: }, {@code venustrip: }); vazio nas missões sem destino. */
    private static String label = "";
    /** O tempo esgotado desta missão já virou verificação (um só por missão). */
    private static boolean timeoutReported;

    /** Viagem a um destino interno sem pouso (cenário {@code venustrip}): o par do {@link Planner}, a altitude da órbita e quanto ficar nela. */
    private static @Nullable Planner tripPlanner;
    private static double tripAltitude;
    private static double tripPsiMin = Double.NaN;
    private static double tripPsiMax = Double.NaN;
    private static int tripOrbitTicks;
    /** O cenário pediu as conferências da viagem ao fim (cada uma vai ao log como {@code CHECK PASSOU/FALHOU}). */
    private static boolean tripChecks;
    /** A viagem termina com o pouso no destino (F2: {@code venusland}, {@code mercuryland}), não na órbita capturada. */
    private static boolean tripLand;

    /**
     * O piloto da viagem Terra → órbita baixa → janela → injeção → voo → captura em órbita do destino de {@code planner} (Vênus), sem pouso
     * (é da F2). No fim da missão confere os números contra o próprio {@link Planner} e escreve as {@code CHECK} no log.
     */
    static void goPlanet(Minecraft mc, Planner planner, double orbitAltitude, int orbitTicks) {
        goPlanet(mc, planner, orbitAltitude, orbitTicks, Double.NaN, Double.NaN);
    }

    /** Como {@link #goPlanet(Minecraft, Planner, double, int)}, com a queima restrita ao trecho de ψ pedido ({@link MissionPilot#burnPsiRange}); NaN = o arco todo. */
    static void goPlanet(Minecraft mc, Planner planner, double orbitAltitude, int orbitTicks, double psiMinDeg, double psiMaxDeg) {
        tripPsiMin = psiMinDeg;
        tripPsiMax = psiMaxDeg;
        tripPlanner = planner;
        tripAltitude = orbitAltitude;
        tripOrbitTicks = orbitTicks;
        tripChecks = true;
        goFrom(mc, null, true);
    }

    /**
     * Como {@link #goPlanet(Minecraft, Planner, double, int, double, double)}, mas a missão segue até o POUSO no destino (F2 dos planetas
     * distantes): freia na órbita, desce (com o paraquedas onde há ar, só no motor onde não há) e pousa. As conferências incluem o toque abaixo de
     * 1,0 b/t (o limite do pouso suave, {@code FlightConstants.LANDING_MAX_VERTICAL}).
     */
    static void goPlanetLand(Minecraft mc, Planner planner, double orbitAltitude, int orbitTicks, double psiMinDeg, double psiMaxDeg) {
        tripLand = true;
        goPlanet(mc, planner, orbitAltitude, orbitTicks, psiMinDeg, psiMaxDeg);
    }

    /** Altitude (sobre o nível do mar da lua) da órbita de captura do cruzeiro Júpiter → lua: acima da zona de espaço de todas as luas. */
    static final double MOON_CAPTURE_ALTITUDE = 3_400.0;
    /** Altitude da órbita baixa de Júpiter de onde o cruzeiro parte (a mesma de captura da viagem do {@code jupitertrip}). */
    static final double JUPITER_PARKING_ALTITUDE = 5_000.0;

    /**
     * O CRUZEIRO Júpiter → lua (F3, parte 2; cenário {@code jupitermoon}): põe o foguete (já com o jogador, abastecido) em órbita circular baixa do
     * pai da lua, por teleporte, e o piloto espera a janela, injeta, corrige o meio do curso e captura na lua de {@code moonLeg}
     * ({@link Planner#moonLeg}), com {@code orbitTicks} ticks na órbita final. As conferências saem ao fim (ver {@link #tripConferences}).
     */
    static void goMoonCruise(Minecraft mc, Planner moonLeg, int orbitTicks) {
        MinecraftServer server = mc.getSingleplayerServer();
        if (server == null) {
            SpaceHorizons.LOGGER.warn("{}sem servidor integrado", TAG);
            return;
        }
        SolarSystem.Body parent = moonLeg.destination().parent();
        server.execute(() -> {
            try {
                placeInCircularOrbit(server, parent, JUPITER_PARKING_ALTITUDE);
            } catch (RuntimeException e) {
                SpaceHorizons.LOGGER.error(TAG + "pôr em órbita falhou", e);
                FlightDevtest.mark("failed");
            }
        });
        tripPlanner = moonLeg;
        tripAltitude = MOON_CAPTURE_ALTITUDE;
        tripOrbitTicks = orbitTicks;
        tripChecks = true;
        goFrom(mc, MissionPilot.Phase.MARS_LEO_WAIT, true);
    }

    /** Põe o foguete do jogador (abastecido) em órbita circular baixa de {@code body}, por teleporte; o autoteste do painel parte dali. */
    static void parkInOrbit(Minecraft mc, SolarSystem.Body body, double altitude) {
        MinecraftServer server = mc.getSingleplayerServer();
        if (server == null) {
            SpaceHorizons.LOGGER.warn("{}sem servidor integrado", TAG);
            return;
        }
        server.execute(() -> {
            try {
                placeInCircularOrbit(server, body, altitude);
            } catch (RuntimeException e) {
                SpaceHorizons.LOGGER.error(TAG + "pôr em órbita falhou", e);
                FlightDevtest.mark("failed");
            }
        });
    }

    /**
     * Teleporta o foguete do jogador para uma órbita circular prógrada de {@code altitude} em volta de {@code body}, no ponto +X de J (eixos de
     * H) e com o tanque cheio, levando-o à dimensão de espaço na primeira vez (como o {@code overlap}).
     */
    private static void placeInCircularOrbit(MinecraftServer server, SolarSystem.Body body, double altitude) {
        ServerPlayer player = server.getPlayerList().getPlayers().get(0);
        RocketEntity rocket = rocketOf(player);
        if (rocket == null) {
            SpaceHorizons.LOGGER.error("{}o jogador não está no foguete", TAG);
            FlightDevtest.mark("failed");
            return;
        }
        double clock = SpaceClock.ticks(player.level());
        BodyPhysics bp = BodyPhysics.of(body);
        double r = bp.radius() + altitude;
        com.spacehorizons.space.flight.V3 pos = new com.spacehorizons.space.flight.V3(r, 0.0, 0.0);
        com.spacehorizons.space.flight.V3 vel = new com.spacehorizons.space.flight.V3(0.0, 0.0, bp.circularSpeed(r));
        FrameBridge.Local local = FrameBridge.toSpaceDimension(body, clock, 1.0, pos, vel);
        boolean inSpace = com.spacehorizons.space.SpaceDimension.is(rocket.level());
        ServerLevel space = TravelTransfers.findSpace(server);
        if (space == null) {
            SpaceHorizons.LOGGER.error("{}o mundo não tem a dimensão de espaço", TAG);
            FlightDevtest.mark("failed");
            return;
        }
        double fuel = rocket.stats().fuelCapacityMb();
        rocket.setFuelMb(fuel);
        rocket.flight().devtestSetSpaceStateIn(body, local, clock, 1.0, fuel);
        rocket.setFlightMode(com.spacehorizons.rocket.FlightMode.FLIGHT);
        net.minecraft.world.phys.Vec3 center = new net.minecraft.world.phys.Vec3(local.x(), local.y(), local.z());
        net.minecraft.world.phys.Vec3 park = com.spacehorizons.rocket.SpaceParking.pointFor(rocket.getUUID());
        rocket.setVirtualSpacePosition(center, clock);
        if (!inSpace) {
            net.minecraft.world.phys.Vec3 seat = rocket.passengerPositionAt(park, rocket.attitude(), player);
            net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(player,
                    new com.spacehorizons.space.travel.TravelTransferPayload(seat.x, seat.y, seat.z, player.getYRot(), player.getXRot()));
            rocket.teleport(new net.minecraft.world.level.portal.TeleportTransition(space, park, net.minecraft.world.phys.Vec3.ZERO, rocket.getYRot(),
                    rocket.getXRot(), net.minecraft.world.level.portal.TeleportTransition.DO_NOTHING));
        }
        SpaceHorizons.LOGGER.info("{}FOGUETE EM ÓRBITA de {}: altitude {} (raio {}), v circular {} b/t, relógio {}, combustível {} mB", TAG, body.planet().id().getPath(),
                fmt(altitude), fmt(r), fmt(bp.circularSpeed(r)), fmt(clock), fmt(fuel));
    }

    private static void goFrom(Minecraft mc, MissionPilot.@Nullable Phase from, boolean mars) {
        MinecraftServer server = mc.getSingleplayerServer();
        if (server == null) {
            SpaceHorizons.LOGGER.warn("{}sem servidor integrado", TAG);
            return;
        }
        server.execute(() -> {
            ServerPlayer player = server.getPlayerList().getPlayers().get(0);
            RocketEntity rocket = rocketOf(player);
            label = moonPlanner != null ? moonPlanner.destination().planet().id().getPath() + "land: "
                    : tripPlanner != null ? tripPlanner.destination().planet().id().getPath() + "trip: " : "";
            if (rocket == null) {
                SpaceHorizons.LOGGER.error("{}o jogador não está no foguete", TAG);
                check(false, label + "missão perdida", "não começou: o jogador não está no foguete");
                dropConferences();
                FlightDevtest.mark("failed");
                return;
            }
            if (!(player.getVehicle() instanceof RocketEntity)) {
                // tripulante em pé no convés (fase 2e, frente 2): ninguém sentado, então a nave obedece ao comando do teste mesmo assim
                rocket.setDevtestPilot(true);
            }
            double hy = rocket.portrait().sizeY / 2.0;
            pilot = new MissionPilot(rocket.stats(), hy, MissionDevtest::surfaceY, line -> SpaceHorizons.LOGGER.info(TAG + line));
            if (tripPlanner != null) {
                pilot.toPlanet(tripPlanner, tripAltitude, tripOrbitTicks);
                if (!Double.isNaN(tripPsiMin)) {
                    pilot.burnPsiRange(tripPsiMin, tripPsiMax);
                }
                if (tripLand) {
                    pilot.landAtDestination();
                }
                tripPlanner = null;
            } else if (mars) {
                pilot.toMars();
            }
            if (marsLaunchTicks >= 0) {
                if (moonPlanner != null) {
                    pilot.moonLaunch(moonPlanner, marsLaunchTicks);
                } else {
                    pilot.marsLaunch(marsLaunchTicks);
                }
                marsLaunchTicks = -1;
            }
            if (from != null) {
                pilot.forcePhase(from);
            }
            ticks = 0;
            lastClock = Double.NaN;
            lastFlight = "sem voo medido";
            lastPhase = from != null ? from : MissionPilot.Phase.PAD;
            current = null;
            timeoutReported = false;
            startNanos = System.nanoTime();
            SpaceHorizons.LOGGER.info("{}PARTIDA: relógio={} massa seca={} t, Δv cheio={} b/t, empuxo={}, altura da caixa={}", TAG, SpaceClock.ticks(player.level()),
                    String.format(Locale.ROOT, "%.2f", rocket.stats().dryMassT()), String.format(Locale.ROOT, "%.2f", rocket.stats().deltaV(rocket.fuelMb())),
                    rocket.stats().thrust(), hy * 2.0);
            armed = true;
            if (!registered) {
                registered = true;
                NeoForge.EVENT_BUS.addListener(ServerTickEvent.Pre.class, e -> {
                    tickStartNanos = System.nanoTime();
                    apply(e.getServer());
                });
                NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class, e -> {
                    try {
                        onTick(e.getServer());
                    } catch (RuntimeException ex) {
                        SpaceHorizons.LOGGER.error(TAG + "piloto de teste falhou", ex);
                    }
                });
            }
        });
    }

    /** Antes do passo: o comando do piloto volta a valer (o cliente real também manda o pacote dele, com o acelerador que ele guarda). */
    private static void apply(MinecraftServer server) {
        MissionPilot.Out out = current;
        if (!armed || out == null || server.getPlayerList().getPlayers().isEmpty()) {
            return;
        }
        RocketEntity rocket = rocketOf(server.getPlayerList().getPlayers().get(0));
        if (rocket != null) {
            int flags = (out.parachute() ? RocketControlPayload.FLAG_PARACHUTE : 0) | (out.nextSas() ? RocketControlPayload.FLAG_NEXT_SAS : 0);
            rocket.applyControl(new RocketControlPayload((float) out.pitch(), (float) out.yaw(), 0.0F, (float) out.throttle(), (byte) flags));
            if (out.nextSas()) {
                // uma borda só: o bit cai no pacote seguinte
                current = new MissionPilot.Out(out.pitch(), out.yaw(), out.throttle(), out.parachute(), false);
            }
        }
    }

    /** O foguete do jogador: aquele em que está sentado ou, em pé no convés (fase 2e, frente 2), aquele de que é tripulante. */
    static @Nullable RocketEntity rocketOf(ServerPlayer player) {
        if (player.getVehicle() instanceof RocketEntity r) {
            return r;
        }
        com.spacehorizons.ship.deck.DeckCrew.Member m = com.spacehorizons.ship.deck.DeckCrew.member(player.getUUID());
        return m != null && player.level() instanceof ServerLevel level && level.getEntity(m.rocketUuid()) instanceof RocketEntity r ? r : null;
    }

    /** Corpo e velocidade do último tick de voo: a linha da missão perdida os diz mesmo depois de o foguete sumir. */
    private static String lastFlight = "sem voo medido";

    private static void onTick(MinecraftServer server) {
        MissionPilot p = pilot;
        if (!armed || p == null || server.getPlayerList().getPlayers().isEmpty()) {
            return;
        }
        double ms = (System.nanoTime() - tickStartNanos) / 1.0e6;
        msptSum += ms;
        msptMax = Math.max(msptMax, ms);
        ServerPlayer player = server.getPlayerList().getPlayers().get(0);
        RocketEntity rocket = rocketOf(player);
        if (rocket == null) {
            if (p.phase() != MissionPilot.Phase.DONE && p.phase() != MissionPilot.Phase.FAILED && ticks > 5) {
                SpaceHorizons.LOGGER.error("{}o jogador não está mais montado no foguete (fase {}, veículo={}): missão perdida", TAG, p.phase(), player.getVehicle());
                check(false, label + "missão perdida", "o foguete sumiu na fase " + p.phase() + " (batida?), " + lastFlight + ", última velocidade ao chão na descida vv="
                        + fmt(p.landing().vertical()) + " vh=" + fmt(p.landing().horizontal()));
                dropConferences();
                FlightDevtest.mark("failed");
                FlightDevtest.mark("end");
                armed = false;
            }
            return;
        }
        Snapshot snap = rocket.flight().snapshot();
        if (snap == null) {
            return;
        }
        ticks++;
        FlightState flight = snap.state();
        if (flight != null) {
            lastFlight = String.format(Locale.ROOT, "corpo=%s, v=%.2f b/t, altitude=%.0f", flight.body().planet().id().getPath(), flight.v().length(),
                    flight.altitude());
        }
        if (snap.mode() == com.spacehorizons.rocket.FlightMode.PARACHUTE) {
            FlightDevtest.mark("parachute");
        }
        double clock = SpaceClock.ticks(player.level());
        // a taxa do relógio como o voo a mede (0 com o relógio pausado): o pouso no motor usa a velocidade relativa ao chão
        double rate = Double.isNaN(lastClock) ? 1.0 : clock - lastClock;
        lastClock = clock;
        p.clockRate(rate >= 0.0 && rate <= 4.0 ? rate : 1.0);
        current = p.step(snap, clock);
        if (p.phase() != lastPhase) {
            lastPhase = p.phase();
            FlightDevtest.mark("phase_" + lastPhase);
            SpaceHorizons.LOGGER.info("{}MARCO fase {} no tick {} (relógio {}), foguete em {} ({}, {}, {})", TAG, lastPhase, ticks, String.format(Locale.ROOT, "%.0f", clock),
                    rocket.level().dimension().identifier(), fmt(rocket.getX()), fmt(rocket.getY()), fmt(rocket.getZ()));
        }
        if (p.finished()) {
            // o acelerador da entidade fica no último comando: zera, senão um veículo com empuxo de sobra (a nave) decola de novo do chão
            current = null;
            rocket.applyControl(new RocketControlPayload(0.0F, 0.0F, 0.0F, 0.0F, (byte) 0));
            if (p.phase() == MissionPilot.Phase.FAILED) {
                check(false, label + "missão perdida", "o piloto desistiu: " + p.failure());
                FlightDevtest.mark("failed");
            }
            if (tripChecks) {
                tripChecks = false;
                tripConferences(p, rocket);
            }
            if (moonChecks) {
                moonChecks = false;
                SolarSystem.Body moon = p.planner().destination();
                moonPlanner = null;
                check(p.phase() == MissionPilot.Phase.DONE, moon.planet().id().getPath() + "land: decolou, entrou em órbita e pousou (sem falha)", "fase " + p.phase());
                landConferences(p, rocket, moon);
            }
            FlightDevtest.mark("end");
            SpaceHorizons.LOGGER.info("{}FIM da missão: fase {}, {} ticks, combustível restante {} mB, calor máximo {}, tempo de relógio real {} s", TAG, p.phase(), ticks,
                    fmt(rocket.fuelMb()), fmt(p.maxHeat()), (System.nanoTime() - startNanos) / 1_000_000_000L);
            armed = false;
            return;
        }
        // na descida da Terra (o pouso da nave começa nela) a posição vai ao log mais vezes: a fase é curta e é onde o pouso se decide
        if (ticks % (p.phase() == MissionPilot.Phase.EARTH_LANDING ? 20 : 500) == 0) {
            FlightState st = snap.state();
            SpaceHorizons.LOGGER.info("{}[{}] t={} dim={} modo={} pos=({}, {}, {}) segurado={} comb={} mB {} MSPT média={} ms máx={} ms", TAG, p.phase(), ticks,
                    rocket.level().dimension().identifier(), snap.mode(), fmt(rocket.getX()), fmt(rocket.getY()), fmt(rocket.getZ()), rocket.isHeld(), fmt(rocket.fuelMb()),
                    st == null ? "pousado" : String.format(Locale.ROOT, "corpo=%s alt=%.0f v=%.2f", st.body().planet().id().getPath(), st.altitude(), st.v().length()),
                    fmt(msptSum / 500.0), fmt(msptMax));
            msptSum = 0.0;
            msptMax = 0.0;
        }
    }

    /**
     * O roteiro desistiu de esperar o marco {@code marker}: com uma missão ainda em voo, o placar acusa (uma vez por missão). Sem missão em voo
     * não faz nada (os roteiros usam as mesmas esperas para outras coisas).
     */
    static void timedOut(String marker) {
        MissionPilot p = pilot;
        if (!armed || p == null || timeoutReported) {
            return;
        }
        timeoutReported = true;
        check(false, label + "missão dentro do tempo", "tempo esgotado esperando o marco '" + marker + "' na fase " + p.phase());
    }

    /** A missão perdida não tem o que conferir ao fim: os pedidos de conferência não podem vazar para a missão seguinte. */
    private static void dropConferences() {
        tripChecks = false;
        tripLand = false;
        tripPlanner = null;
        moonChecks = false;
        moonPlanner = null;
        marsLaunchTicks = -1;
    }

    private static int passed;
    private static int failed;

    private static synchronized void check(boolean ok, String name, String detail) {
        if (ok) {
            passed++;
        } else {
            failed++;
        }
        SpaceHorizons.LOGGER.info(TAG + "CHECK {} {}: {}", ok ? "PASSOU" : "FALHOU", name, detail);
    }

    /** A linha RESUMO das conferências da viagem (as {@code CHECK} acima); a regressão conta as {@code CHECK}, não esta linha. */
    static void summary() {
        SpaceHorizons.LOGGER.info(TAG + "RESUMO: {} verificações passaram, {} falharam", passed, failed);
    }

    private static boolean near(double value, double expected, double fraction) {
        return !Double.isNaN(value) && !Double.isNaN(expected) && Math.abs(value - expected) <= fraction * Math.abs(expected);
    }

    /**
     * As conferências da viagem a um destino interno, no fim da missão: injeção, chegada à esfera, periastro de chegada, captura, Δv e tempo
     * reais contra o {@link Planner} (a janela e o Δv que o painel mostra ao jogador). Os números são os que o piloto mediu em voo
     * ({@link MissionPilot#report}); o combustível e a posição vêm da nave de verdade.
     */
    private static void tripConferences(MissionPilot p, RocketEntity rocket) {
        MissionPilot.Report r = p.report();
        Planner planner = p.planner();
        SolarSystem.Body dest = planner.destination();
        boolean cruise = dest.parent() == SolarSystem.JUPITER;
        String name = dest.planet().id().getPath() + (cruise ? "cruise: " : "trip: ");
        BodyPhysics bp = BodyPhysics.of(dest);
        boolean flew = p.phase() == MissionPilot.Phase.DONE;
        check(flew, name + "missão completa (sem falha)", "fase " + p.phase());
        check(r.injectionTick() > 0 && !Double.isNaN(r.injectionSpentDv()) && r.injectionSpentDv() > 20.0, name + "injeção interplanetária feita",
                String.format(Locale.ROOT, "tick %d, relógio %.0f, gastou %.3f b/t", r.injectionTick(), r.injectionClock(), r.injectionSpentDv()));
        check(r.entryTick() > 0, name + "a nave entra na esfera de " + dest.planet().id().getPath(),
                String.format(Locale.ROOT, "tick %d, v relativa %.2f b/t", r.entryTick(), r.entryRelativeSpeed()));
        double tolerance = Planner.AIM_TOLERANCE * (bp.radius() + r.destAltitude());
        check(!Double.isNaN(r.entryPeriapsis()) && Math.abs(r.entryPeriapsis() - r.destAltitude()) <= tolerance, name + "periastro de chegada perto do alvo",
                String.format(Locale.ROOT, "periastro %.0f de altitude, alvo %.0f (tolerância %.0f)", r.entryPeriapsis(), r.destAltitude(), tolerance));
        check(r.orbitBody() == dest && r.orbitBound() && r.orbitPeriapsis() > 0.0, name + "captura: órbita ligada ao destino",
                String.format(Locale.ROOT, "corpo %s, ligada=%s, Ap=%.0f Pe=%.0f", r.orbitBody() == null ? "?" : r.orbitBody().planet().id().getPath(), r.orbitBound(),
                        r.orbitApoapsis(), r.orbitPeriapsis()));
        check(near(r.injectionSpentDv(), r.injectionSolvedDv(), 0.05), name + "Δv da injeção gasto contra o solver (±5%)",
                String.format(Locale.ROOT, "gasto %.3f, solver %.3f", r.injectionSpentDv(), r.injectionSolvedDv()));
        check(near(r.injectionSolvedDv(), r.injectionPlannedDv(), 0.10), name + "Δv da injeção contra o Planner (±10%)",
                String.format(Locale.ROOT, "solver %.3f, plano %.3f", r.injectionSolvedDv(), r.injectionPlannedDv()));
        // a estimativa do Planner é a do cruzamento da órbita do destino a partir do ponto da queima; o solver da injeção acha o encontro com o
        // destino mais tarde e com v∞ menor (Mercúrio: voo 24% mais longo, captura 32% mais barata), então a estimativa é o teto da captura
        check(r.captureSpentDv() <= 1.25 * r.plannedCaptureDv() && r.captureSpentDv() >= 0.5 * r.plannedCaptureDv(),
                name + "Δv da captura contra o Planner (de 50% a 125% da estimativa, que é o teto)",
                String.format(Locale.ROOT, "gasto %.3f, estimativa %.3f (%.0f%%)", r.captureSpentDv(), r.plannedCaptureDv(),
                        100.0 * r.captureSpentDv() / r.plannedCaptureDv()));
        double flight = r.captureTick() - r.injectionTick();
        // Mercúrio tem dois encontros possíveis (~82 mil e ~107 mil ticks nas medidas) e o plano do painel (79,5 a 89,7 mil no trecho de ψ do cenário)
        // não diz qual o solver vai pegar: o teto sobe para +36% (107.591 sobre 79.499) e, em troca, a entrada na esfera tem de sair na hora que o
        // solver previu para a trajetória em voo (±1%). Medidas e causa em docs/MERCURYLAND_TEMPO_20261126.md
        boolean mercury = dest == SolarSystem.MERCURY;
        double upper = mercury ? 0.36 : 0.25;
        double planned = r.plannedTransferTicks();
        double coast = r.entryTick() - r.injectionTick();
        double predictedCoast = r.predictedEntryTick() > 0 ? r.predictedEntryTick() - r.injectionTick() : Double.NaN;
        boolean onTime = !mercury || near(coast, predictedCoast, 0.01);
        check(flight >= 0.75 * planned && flight <= (1.0 + upper) * planned && onTime,
                name + "tempo da injeção à captura contra o Planner (" + (mercury ? "-25% a +36%, entrada na hora que o solver previu ±1%" : "±25%") + ")",
                String.format(Locale.ROOT, "real %.0f ticks, plano %.0f (%+.1f%%); entrada em %.0f ticks, solver previa %.0f", flight, planned,
                        100.0 * (flight / planned - 1.0), coast, predictedCoast));
        if (cruise) {
            // critério da F3, parte 2 (plano, seção 2.2): Δv de saída da órbita baixa de Júpiter Io 32,2; Europa 37,6; Ganimedes 41,4; Calisto 44,4 b/t, ±3
            double planDv = dest == SolarSystem.IO ? 32.2 : dest == SolarSystem.EUROPA ? 37.6 : dest == SolarSystem.GANYMEDE ? 41.4 : 44.4;
            check(Math.abs(r.injectionSpentDv() - planDv) <= 3.0, name + "Δv de saída da órbita de Júpiter dentro de ±3 b/t do plano",
                    String.format(Locale.ROOT, "gasto %.3f b/t, plano %.1f b/t (desvio %.3f)", r.injectionSpentDv(), planDv, r.injectionSpentDv() - planDv));
            check(r.entryTick() > 0 && r.orbitBody() == dest && r.orbitBound(), name + "entrou na esfera da lua e foi capturada",
                    String.format(Locale.ROOT, "entrada no tick %d, v relativa %.2f b/t, órbita Ap %.0f Pe %.0f de altitude", r.entryTick(), r.entryRelativeSpeed(),
                            r.orbitApoapsis(), r.orbitPeriapsis()));
        }
        if (dest == SolarSystem.JUPITER) {
            // critério da F3 (fechado pelo usuário em 01/11/2026, D18): o plano (seção 2.2) estimou 49,6 b/t de captura com a transferência de Hohmann (v∞ de chegada ~14 b/t). A física do jogo
            // (ω×r do referencial I, F1 rodada 3) dá v∞ de saída de 40,9 e de chegada ~47 b/t, então a captura sai perto de 55 b/t: o que se confere é
            // ±3 b/t da estimativa do Planner (a medida e o número do plano ficam no log, a decisão é do usuário)
            check(!Double.isNaN(r.captureSpentDv()) && Math.abs(r.captureSpentDv() - r.plannedCaptureDv()) <= 3.0,
                    name + "Δv de captura em Júpiter dentro de ±3 b/t da estimativa do Planner",
                    String.format(Locale.ROOT, "gasto %.3f b/t, estimativa %.3f b/t", r.captureSpentDv(), r.plannedCaptureDv()));
            SpaceHorizons.LOGGER.info("{}Δv de captura em Júpiter: medido {} b/t contra os 49,6 do plano de Hohmann (desvio {} b/t; o critério fechado pelo usuário, D18, é ±3 b/t da estimativa do Planner)", TAG,
                    fmt(r.captureSpentDv()), fmt(r.captureSpentDv() - 49.6));
            double soiJ = BodyPhysics.of(SolarSystem.JUPITER).soiRadius();
            boolean contained = true;
            StringBuilder moons = new StringBuilder();
            for (SolarSystem.Body moon : SolarSystem.childrenOf(SolarSystem.JUPITER)) {
                double reach = moon.referencePose().x() + BodyPhysics.of(moon).soiRadius();
                contained &= reach <= soiJ;
                moons.append(String.format(Locale.ROOT, " %s %.0f", moon.planet().id().getPath(), reach));
            }
            check(contained, name + "a esfera de cada lua está contida na de Júpiter", String.format(Locale.ROOT, "esfera de Júpiter %.0f; alcance das luas:%s", soiJ, moons));
        }
        SpaceHorizons.LOGGER.info("{}VIAGEM {}: Δv injeção {} + captura {} b/t, voo {} ticks, combustível restante {} mB", TAG, dest.planet().id().getPath(),
                fmt(r.injectionSpentDv()), fmt(r.captureSpentDv()), (long) flight, fmt(rocket.fuelMb()));
        if (tripLand) {
            tripLand = false;
            landConferences(p, rocket, dest);
        }
    }

    /**
     * As conferências do POUSO no destino (F2): o foguete pousou suave abaixo de 1,0 b/t (a velocidade ao chão do último tick de voo; o limite do
     * pouso suave é o mesmo), de pé na dimensão do destino, com o paraquedas em Vênus (atmosfera densa) e só com o motor em Mercúrio (sem ar).
     */
    private static void landConferences(MissionPilot p, RocketEntity rocket, SolarSystem.Body dest) {
        MissionPilot.Landing l = p.landing();
        String name = dest.planet().id().getPath() + "land: ";
        boolean air = com.spacehorizons.planet.Planets.spec(dest.planet()).atmosphere().present();
        double speed = Math.hypot(l.vertical(), l.horizontal());
        check(l.touched() && p.phase() == MissionPilot.Phase.DONE && !rocket.isRemoved(), name + "o foguete pousou inteiro (pouso suave, sem batida)",
                "tocou=" + l.touched() + " fase " + p.phase() + " removido=" + rocket.isRemoved());
        check(l.touched() && speed < 1.0, name + "toque abaixo de 1,0 b/t",
                String.format(Locale.ROOT, "vertical %.3f, horizontal %.3f, total %.3f b/t (velocidade ao chão no último tick de voo)", l.vertical(), l.horizontal(), speed));
        check(com.spacehorizons.planet.Planets.forLevel(rocket.level()).filter(dest.planet()::equals).isPresent(), name + "pousado na dimensão do destino",
                "dimensão " + rocket.level().dimension().identifier());
        if (air) {
            check(l.parachute(), name + "paraquedas abriu na atmosfera densa", "paraquedas visto em voo: " + l.parachute());
        } else {
            check(!l.parachute() && l.descentDv() > 0.5, name + "sem ar: pousou só com o motor (sem paraquedas)",
                    String.format(Locale.ROOT, "paraquedas=%s, Δv da descida %.2f b/t", l.parachute(), l.descentDv()));
        }
        check(rocket.fuelMb() > 0.0, name + "sobrou combustível",
                String.format(Locale.ROOT, "%.0f mB; Δv da frenagem na órbita %.2f b/t, da descida %.2f b/t; calor máximo %.2f", rocket.fuelMb(), l.brakeDv(), l.descentDv(), l.maxHeat()));
    }

    /**
     * Superfície do terreno (y da face de cima) no ponto (x, z) da dimensão do corpo: o mapa de alturas do chunk, se carregado; senão o terreno
     * analítico (a Lua é toda analítica); NaN na Terra sem chunk (o piloto usa então a altitude).
     */
    static double surfaceY(SolarSystem.Body body, double x, double z) {
        PlanetDefinition planet = body.planet();
        MinecraftServer server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        int bx = (int) Math.floor(x);
        int bz = (int) Math.floor(z);
        if (server != null) {
            ServerLevel level = TravelTransfers.findLevel(server, planet);
            if (level != null && level.hasChunk(bx >> 4, bz >> 4)) {
                return level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, bx, bz);
            }
        }
        if (planet.hasOcean()) {
            return Double.NaN;
        }
        return PlanetTerrains.get(planet).surfaceHeight(bx, bz) + 1.0;
    }

    private static String fmt(double v) {
        return String.format(Locale.ROOT, "%.2f", v);
    }
}
