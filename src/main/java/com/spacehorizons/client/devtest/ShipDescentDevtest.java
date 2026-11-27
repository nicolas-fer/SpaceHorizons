package com.spacehorizons.client.devtest;

import java.io.IOException;
import java.nio.file.Path;
import com.spacehorizons.SpaceHorizons;
import com.spacehorizons.rocket.FlightMode;
import com.spacehorizons.rocket.PortraitGrid;
import com.spacehorizons.rocket.RocketEntity;
import com.spacehorizons.rocket.RocketControlPayload;
import com.spacehorizons.rocket.RocketException;
import com.spacehorizons.rocket.RocketFuelTankBlockEntity;
import com.spacehorizons.rocket.RocketLanding;
import com.spacehorizons.rocket.RocketPortrait;
import com.spacehorizons.rocket.ZoneSwitch;
import com.spacehorizons.ship.ShipDescent;
import com.spacehorizons.ship.ShipFlight;
import com.spacehorizons.ship.ShipFlightTicker;
import com.spacehorizons.ship.ShipRecord;
import com.spacehorizons.ship.ShipRegistry;
import com.spacehorizons.ship.ShipYard;
import com.spacehorizons.ship.deck.DeckCrew;
import com.spacehorizons.ship.deck.DeckState;
import com.spacehorizons.ship.deck.DeckYardMap;
import com.spacehorizons.space.SpaceClock;
import com.spacehorizons.space.flight.AttitudeMath;
import com.spacehorizons.space.flight.BodyPhysics;
import com.spacehorizons.space.flight.FlightState;
import com.spacehorizons.space.flight.Orbit;
import com.spacehorizons.space.flight.ProportionalBurn;
import com.spacehorizons.space.flight.V3;
import com.spacehorizons.space.flight.Zones;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Autoteste da descida (fase 2b, parte 2): -PshOnly=shipdescent. Depois da circularização do shipascent, a nave está numa órbita fechada
 * (circular, no apoastro da subida). Ela gira para o retrógrado (SAS, devagar), queima retrógrada com o corte proporcional até o momento
 * angular que faz a entrada na atmosfera (periastro em {@link #DEORBIT_PERI_FRACTION} da altitude de entrada), coasta e cai. Quando a altitude de
 * entrada e o critério do foguete deixam ({@link com.spacehorizons.ship.ShipDescent}), a nave vira entidade na Terra e segue o pouso e a
 * desmontagem de sempre (o piloto da missão, no motor). Antes (parte 1) a descida partia de um estado posto a 1.000 blocos.
 *
 * <p>A foto da nave no chão ({@link #photo}) é guardada em memória e em {@link #PHOTO_FILE} (NBT do retrato: blocos, entidades de bloco
 * como o baú, mB dos tanques) para a próxima execução comparar com a nave que volta da descida.
 */
final class ShipDescentDevtest {
    /** Distância máxima, em blocos (horizontal), entre o ponto esperado da entidade e o ponto onde ela apareceu. */
    static final double POSITION_TOLERANCE = 300.0;
    /** Ticks do servidor até desistir da descida (a queda de uma órbita de ~6.000 blocos leva milhares de ticks do voo; ver tick rate). */
    static final int WAIT_TICKS = 20_000;
    static final Path PHOTO_FILE = Path.of("shipdescent-foto.nbt");
    /**
     * A velocidade horizontal (em relação ao chão, blocos/tick) com que a nave deve cruzar a altitude de entrada: 80% do limite do foguete
     * ({@link ZoneSwitch#ENTER_MAX_HORIZONTAL}), com folga para o chão girar sob a nave. Dela sai o momento angular da queima.
     */
    static final double DEORBIT_PERI_FRACTION = 0.8;
    /** Desvio máximo (graus) entre o nariz e o retrógrado para a queima começar ou continuar. */
    static final double RETRO_ALIGN_DEG = 3.0;
    /** Ticks até desistir do retrógrado ou da queima (a nave gira devagar: ~180 graus a 0,25 grau por tick). */
    static final int DEORBIT_TIMEOUT = 12_000;

    private static RocketPortrait photo;
    private static int shipId = -1;
    private static ShipYard.Box yardBox;
    /** Itens que a nave de teste leva no baú (os mesmos do shipascent). */
    static final int PHOTO_CHEST_ITEMS = ShipAscentDevtest.GROUND_DIAMONDS + ShipAscentDevtest.GROUND_IRON;
    /** Combustível da nave virtual no começo da descida (a subida gastou parte do que a foto do chão tinha). */
    private static double descentFuelMb;
    private static double expectedX;
    private static double expectedY;
    private static double expectedZ;
    /** A posição relativa à nave do tripulante em pé no estaleiro, no começo da descida (a mesma deve valer no convés da entidade). */
    private static org.joml.Vector3d yardLocal;
    private static double minFootRel;
    private static double maxDriftXz;
    private static boolean watching;
    private static boolean armed;
    private static boolean registered;
    private static boolean started;
    private static boolean done;
    private static int ticks;
    /** A desorbitação: -1 antes, 0 gira para o retrógrado, 1 queima, 2 cai (a partir daqui a descida do voo decide). */
    private static int deorbitPhase = -1;
    private static int deorbitTicks;
    private static double deorbitH0;
    private static double deorbitHTarget;
    private static double deorbitFuel0;
    private static double deorbitFuelEnd;
    private static double deorbitPeri0;
    private static double deorbitPeri1;
    private static double deorbitEcc0;
    private static double deorbitEcc1;
    private static double deorbitClockEnd = Double.NaN;
    private static double deorbitClockDescent = Double.NaN;
    private static int deorbitBurnTicks;
    private static boolean deorbitMarked;

    private ShipDescentDevtest() {
    }

    /** Depois da montagem: guarda a foto da nave no chão (em memória e no arquivo para a próxima execução). */
    static void photo(Minecraft mc) {
        ShipGroundDevtest.onServer(mc, "foto da nave no chão", (server, level, player) -> {
            RocketEntity s = ShipAscentDevtest.shipEntity();
            if (s == null) {
                ShipAscentDevtest.check("foto: nave montada no chão", false, "sem nave");
                return;
            }
            photo = s.portrait();
            try {
                NbtIo.writeCompressed(photo.save(), PHOTO_FILE);
            } catch (IOException e) {
                SpaceHorizons.LOGGER.warn("[AUTOTEST] SHIPDESCENT foto não gravada em {}: {}", PHOTO_FILE, e.toString());
            }
            ShipAscentDevtest.check("foto: retrato com blocos", photo.blockCount() > 0, "blocos " + photo.blockCount() + ", mB " + photo.fuelInTanksMb());
        });
    }

    /**
     * Depois do sa_done (nave em órbita circular): arma a desorbitação, que roda em todo tick do servidor até a nave cair e virar entidade.
     * Não mexe no estado da nave: a órbita é a que a circularização deixou.
     */
    static void deorbit(Minecraft mc) {
        ShipGroundDevtest.onServer(mc, "desorbitação", (server, level, player) -> {
            shipId = ShipAscentDevtest.tradeShipId();
            ShipFlightTicker.Live live = shipId < 0 ? null : ShipFlightTicker.live(shipId);
            ShipRecord rec = shipId < 0 ? null : ShipRegistry.get(server).byId(shipId);
            if (live == null || rec == null) {
                ShipAscentDevtest.check("descida: nave virtual da troca existe", false, "id " + shipId);
                done = true;
                FlightDevtest.mark("sd_done");
                return;
            }
            yardBox = rec.box();
            if (ShipAscentDevtest.STANDING) {
                yardLocal = DeckYardMap.toLocal(player.getX(), player.getY(), player.getZ(), yardBox.minX(), yardBox.minY(), yardBox.minZ());
                SpaceHorizons.LOGGER.info("[AUTOTEST] SHIPDESCENT tripulante em pé no estaleiro em ({}, {}, {}) relativos à nave; vida {}", yardLocal.x, yardLocal.y, yardLocal.z,
                        player.getHealth());
            }
            // reabastecida em órbita, como um jogador faria (só no teste): o tanque cheio cobre a queima e a descida
            double capacity = live.stats().fuelCapacityMb();
            ShipFlightTicker.devtestSetState(shipId, live.state().withOrbit(live.state().orbit().withFuel(capacity)));
            SpaceHorizons.LOGGER.info("[AUTOTEST] SHIPDESCENT reabastecida em órbita: {} mB (como um jogador faria)", f(capacity));
            FlightState o = live.state().orbit();
            double clock = SpaceClock.ticks(server.overworld());
            Orbit orbit = Orbit.of(o, clock);
            double radius = o.body().planet().radius();
            deorbitEcc0 = orbit.e();
            deorbitPeri0 = orbit.periapsis() - radius;
            deorbitFuel0 = o.fuelMb();
            ShipAscentDevtest.check("desorbitação: órbita fechada antes da queima (excentricidade " + String.format(java.util.Locale.ROOT, "%.5f", orbit.e()) + ")",
                    orbit.bound() && orbit.e() < ShipAscentDevtest.ECCENTRICITY_LIMIT, "excentricidade " + orbit.e());
            deorbitPhase = 0;
            deorbitTicks = 0;
            armed = true;
            if (!registered) {
                registered = true;
                NeoForge.EVENT_BUS.addListener(ServerTickEvent.Pre.class, e -> tick(e.getServer()));
            }
            SpaceHorizons.LOGGER.info("[AUTOTEST] SHIPDESCENT desorbitação: nave {} em órbita fechada a {} blocos de altitude (periapse {}), excentricidade {}, combustível {} mB; gira para o retrógrado",
                    shipId, f(ShipAscentDevtest.altitudeOf(o)), f(deorbitPeri0), String.format(java.util.Locale.ROOT, "%.5f", deorbitEcc0), f(deorbitFuel0));
        });
    }

    /** Raio do periastro que a desorbitação quer: {@link #DEORBIT_PERI_FRACTION} da altitude de entrada, sobre a superfície. */
    static double periapsisTarget(FlightState o) {
        return o.body().planet().radius() + DEORBIT_PERI_FRACTION * ZoneSwitch.enterHeight(o.body().planet());
    }

    /** Momento angular (h = r·v) da órbita com o periastro no alvo e o apoastro corrente: h = sqrt(2 mu ra rp / (ra + rp)). */
    static double momentumTarget(FlightState o, double clock) {
        double rp = periapsisTarget(o);
        double ra = Orbit.of(o, clock).apoapsis();
        return Math.sqrt(2.0 * BodyPhysics.of(o.body()).mu() * ra * rp / (ra + rp));
    }

    private static String f2(double v) {
        return String.format(java.util.Locale.ROOT, "%.2f", v);
    }

    /**
     * A desorbitação, um tick: fase 0 pulsa o "próximo SAS" até o retrógrado e espera o nariz alinhar; fase 1 queima com o corte proporcional
     * até o momento angular da entrada (periastro abaixo da altitude de entrada); fase 2 coasta e só confere o ponto da descida.
     */
    private static void deorbitTick(MinecraftServer server) {
        ShipFlightTicker.Live live = ShipFlightTicker.live(shipId);
        if (live == null) {
            return;
        }
        deorbitTicks++;
        ShipFlight.State s = live.state();
        FlightState o = s.orbit();
        double clock = SpaceClock.ticks(server.overworld());
        V3 retro = o.v().unit().negate();
        double misalign = Math.toDegrees(ShipFlight.forward(s.attitude()).angleTo(retro));
        if (deorbitPhase == 0) {
            if (deorbitTicks > DEORBIT_TIMEOUT) {
                ShipAscentDevtest.check("desorbitação: nariz no retrógrado em " + DEORBIT_TIMEOUT + " ticks", false, "desvio " + f2(misalign) + " graus");
                done = true;
                FlightDevtest.mark("sd_done");
                return;
            }
            // a cadeia do SAS é desligado -> estabilizar -> prógrado -> retrógrado: um pulso a cada SAS_PULSE_TICKS até o retrógrado
            int flags = s.sas() != AttitudeMath.SasMode.RETROGRADE && deorbitTicks % ShipAscentDevtest.SAS_PULSE_TICKS == 1
                    ? RocketControlPayload.FLAG_NEXT_SAS : 0;
            if (s.sas() == AttitudeMath.SasMode.RETROGRADE && misalign < RETRO_ALIGN_DEG) {
                double radius = o.body().planet().radius();
                double entryRadius = radius + ZoneSwitch.enterHeight(o.body().planet());
                deorbitH0 = o.r().cross(o.v()).length();
                // o momento angular da órbita com o periastro em 80% da altitude de entrada, mantido o apoastro atual (a queima retrógrada no
                // apoastro só baixa o periastro): h = sqrt(2 mu ra rp / (ra + rp))
                deorbitHTarget = momentumTarget(o, clock);
                deorbitPhase = 1;
                deorbitBurnTicks = 0;
                SpaceHorizons.LOGGER.info("[AUTOTEST] SHIPDESCENT retrógrado alinhado em {} ticks (desvio {} graus): momento angular {} -> {} (entrada a {} b/t na altitude de entrada)",
                        deorbitTicks, f2(misalign), f2(deorbitH0), f2(deorbitHTarget), f2(DEORBIT_PERI_FRACTION * ZoneSwitch.enterHeight(o.body().planet())));
                ShipAscentDevtest.check("desorbitação: momento angular de entrada abaixo do atual", deorbitHTarget < deorbitH0,
                        "atual " + f2(deorbitH0) + ", alvo " + f2(deorbitHTarget));
                return;
            }
            ShipFlightTicker.applyControl(shipId, new RocketControlPayload(0.0F, 0.0F, 0.0F, 0.0F, (byte) flags), server.overworld().getGameTime(), true);
            return;
        }
        if (deorbitPhase == 1) {
            // o Δv que falta: a queda no momento angular (h = r·v_horizontal, o que o corte da entrada mede); a queima é sempre no retrógrado
            double r = o.r().length();
            // o alvo é recalculado com o apoastro corrente: a queima começa longe do apoastro (o alvo do começo não fecha o periastro)
            double remaining = (o.r().cross(o.v()).length() - momentumTarget(o, clock)) / r;
            double accel = live.stats().acceleration(o.fuelMb(), 1.0);
            double throttle = misalign < RETRO_ALIGN_DEG ? ProportionalBurn.throttle(remaining, accel, ProportionalBurn.FOLGA_TICKS) : 0.0;
            deorbitBurnTicks++;
            boolean periapsisIn = Orbit.of(o, clock).periapsis() <= periapsisTarget(o);
            if (periapsisIn || remaining <= ProportionalBurn.STOP_DV || o.fuelMb() <= 0.0 || deorbitBurnTicks > DEORBIT_TIMEOUT) {
                deorbitPhase = 2;
                deorbitClockEnd = clock;
                deorbitFuelEnd = o.fuelMb();
                Orbit after = Orbit.of(o, clock);
                deorbitPeri1 = after.periapsis() - o.body().planet().radius();
                deorbitEcc1 = after.e();
                descentFuelMb = o.fuelMb();
                ShipAscentDevtest.check("desorbitação: queima retrógrada fechou o momento angular de entrada em " + DEORBIT_TIMEOUT + " ticks ou menos",
                        remaining <= ProportionalBurn.STOP_DV && deorbitBurnTicks <= DEORBIT_TIMEOUT && o.fuelMb() > 0.0,
                        "restante " + f2(remaining) + " b/t, combustível " + f2(o.fuelMb()) + " mB, ticks " + deorbitBurnTicks);
                ShipAscentDevtest.check("desorbitação: periapse abaixo da altitude de entrada (" + f2(ZoneSwitch.enterHeight(o.body().planet())) + " blocos)",
                        deorbitPeri1 < Zones.enterAltitude(o.body().planet()), "periapse " + f2(deorbitPeri1) + " blocos");
                ShipAscentDevtest.check("desorbitação: queima gastou combustível", deorbitFuel0 - deorbitFuelEnd > 0.0,
                        "gasto " + f2(deorbitFuel0 - deorbitFuelEnd) + " mB");
                SpaceHorizons.LOGGER.info("[AUTOTEST] SHIPDESCENT DESORBITAÇÃO feita em {} ticks: periapse {} -> {} blocos de altitude, excentricidade {} -> {}, combustível gasto {} mB (de {} para {} mB), restante {} b/t",
                        deorbitBurnTicks, f2(deorbitPeri0), f2(deorbitPeri1), String.format(java.util.Locale.ROOT, "%.5f", deorbitEcc0),
                        String.format(java.util.Locale.ROOT, "%.5f", deorbitEcc1), f2(deorbitFuel0 - deorbitFuelEnd), f2(deorbitFuel0), f2(deorbitFuelEnd), f2(remaining));
                FlightDevtest.mark("sd_burned");
                ShipFlightTicker.applyControl(shipId, new RocketControlPayload(0.0F, 0.0F, 0.0F, 0.0F, (byte) 0), server.overworld().getGameTime(), true);
                return;
            }
            ShipFlightTicker.applyControl(shipId, new RocketControlPayload(0.0F, 0.0F, 0.0F, (float) throttle, (byte) 0), server.overworld().getGameTime(), true);
            if (deorbitBurnTicks % 50 == 0) {
                SpaceHorizons.LOGGER.info("[AUTOTEST] SHIPDESCENT queima tick {}: periapse {} blocos, momento angular {} de {}, acelerador {}, combustível {} mB",
                        deorbitBurnTicks, f2(Orbit.of(o, clock).periapsis() - o.body().planet().radius()), f2(o.r().cross(o.v()).length()), f2(deorbitHTarget),
                        f2(throttle), f2(o.fuelMb()));
            }
            return;
        }
        // fase 2: a queda. A nave é conferida pelo ponto onde a descida do voo a tira do registro (ver finish)
        var expected = ShipDescent.local(o, clock, live.rate());
        expectedX = expected.x();
        expectedY = expected.y();
        expectedZ = expected.z();
        if (!Double.isNaN(deorbitClockEnd) && Double.isNaN(deorbitClockDescent) && started) {
            deorbitClockDescent = clock;
        }
    }

    /** Todo tick do servidor: espera a nave sair do ShipRegistry e aparecer como entidade na overworld, ou desiste no prazo. */
    private static void tick(MinecraftServer server) {
        if (!armed || done || shipId < 0) {
            return;
        }
        ticks++;
        if (ShipFlightTicker.devtestDescentStarted(shipId)) {
            started = true;
        }
        if (deorbitPhase >= 0 && !done) {
            deorbitTick(server);
            if (done) {
                return;
            }
        }
        // a nave aparece na overworld ANTES de sair do registro (cai em ~60 ticks e some antes da saída): o piloto da descida pega a primeira
        // vez que a nave aparece, e não depois da saída do registro
        if (started && !pilotStarted) {
            RocketEntity found = findShip(server);
            if (found != null) {
                pilotStarted = true;
                SpaceHorizons.LOGGER.info("[AUTOTEST] SHIPDESCENT nave vista na overworld em {} antes da saída do registro: piloto da descida começa", found.position());
                startPilot(server, found);
            }
        }
        boolean gone = ShipRegistry.get(server).byId(shipId) == null;
        RocketEntity entity = gone ? findShip(server) : null;
        if (ticks % 20 == 0) {
            int rockets = 0;
            int ships = 0;
            for (var e : server.overworld().getAllEntities()) {
                if (e instanceof RocketEntity r) {
                    rockets++;
                    ships += r.isShip() ? 1 : 0;
                }
            }
            SpaceHorizons.LOGGER.info("[AUTOTEST] SHIPDESCENT espera tick {}: fora do registro {}, foguetes na overworld {}, naves {}", ticks, gone, rockets, ships);
        }
        if (gone && ticks % 5 == 0 && ticks < 4_000) {
            // diagnóstico: onde estão as entidades de foguete em todas as dimensões, depois da saída do registro
            for (var level : server.getAllLevels()) {
                for (var any : level.getAllEntities()) {
                    if (any instanceof RocketEntity r) {
                        SpaceHorizons.LOGGER.info("[AUTOTEST] SHIPDESCENT diag tick {}: foguete em {} pos ({}, {}, {}) nave {} removido {} modo {}",
                                ticks, level.dimension().identifier(), f(r.getX()), f(r.getY()), f(r.getZ()), r.isShip(), r.isRemoved(), r.flight().mode());
                    }
                }
            }
        }
        if (entity != null) {
            finish(server, entity);
        } else if (ticks > WAIT_TICKS) {
            finish(server, null);
        }
    }

    /** Depois da descida: o tripulante entrou no convés da entidade (servidor e cliente). */
    static boolean crewOnEntity(Minecraft mc) {
        MinecraftServer server = mc.getSingleplayerServer();
        boolean serverSide = server != null && DeckCrew.isCrew(server.getPlayerList().getPlayers().get(0));
        return serverSide && com.spacehorizons.client.ship.DeckClient.isAboard() && com.spacehorizons.client.ship.DeckClient.rocket() != null;
    }

    /** O tripulante está na MESMA posição relativa à nave no convés da entidade que tinha no estaleiro; liga o vigia do piso e do desvio até o pouso. */
    static void checkCrewOnEntity(Minecraft mc) {
        ShipGroundDevtest.onServer(mc, "tripulante na entidade", (server, level, player) -> {
            DeckCrew.Member m = DeckCrew.member(player.getUUID());
            ShipAscentDevtest.check("descida: tripulante em pé no convés da entidade", m != null && yardLocal != null, "tripulante " + (m != null));
            if (m == null || yardLocal == null) {
                return;
            }
            DeckState s = m.state();
            double err = s.pos.distance(yardLocal);
            ShipAscentDevtest.check("descida: mesma posição relativa à nave que no estaleiro (< " + ShipAscentDevtest.RELATIVE_TOLERANCE + " bloco)",
                    err < ShipAscentDevtest.RELATIVE_TOLERANCE, "estaleiro (" + f(yardLocal.x) + ", " + f(yardLocal.y) + ", " + f(yardLocal.z) + "), convés (" + f(s.pos.x)
                            + ", " + f(s.pos.y) + ", " + f(s.pos.z) + "), diferença " + f(err));
            ShipAscentDevtest.check("descida: nenhum dano de queda", !ShipAscentDevtest.fallHurt, "vida " + f(player.getHealth()) + ", último dano " + ShipAscentDevtest.lastDamage);
            minFootRel = 0.0;
            maxDriftXz = 0.0;
            watching = true;
            NeoForge.EVENT_BUS.addListener(ServerTickEvent.Pre.class, e -> {
                if (!watching) {
                    return;
                }
                ServerPlayer p = e.getServer().getPlayerList().getPlayers().get(0);
                ShipAscentDevtest.watchDamage(p);
                DeckCrew.Member mm = DeckCrew.member(p.getUUID());
                if (mm != null) {
                    DeckState st = mm.state();
                    minFootRel = Math.min(minFootRel, st.pos.y - yardLocal.y);
                    maxDriftXz = Math.max(maxDriftXz, Math.hypot(st.pos.x - yardLocal.x, st.pos.z - yardLocal.z));
                }
            });
        });
    }

    private static String f(double v) {
        return String.format(java.util.Locale.ROOT, "%.3f", v);
    }

    /** O foguete do jogador: sentado nele ou, em pé, de que é tripulante. */
    private static RocketEntity shipOf(ServerPlayer player) {
        return MissionDevtest.rocketOf(player);
    }

    /** A entidade de nave na overworld mais perto do ponto esperado. */
    private static RocketEntity findShip(MinecraftServer server) {
        // todas as entidades carregadas: a caixa gigante do getEntitiesOfClass não achava a nave (a 43 mil blocos do spawn)
        RocketEntity best = null;
        double bestDistance = Double.MAX_VALUE;
        for (var any : server.overworld().getAllEntities()) {
            if (!(any instanceof RocketEntity e) || !e.isShip()) {
                continue;
            }
            double d = Math.hypot(e.getX() - expectedX, e.getZ() - expectedZ);
            if (d < bestDistance) {
                bestDistance = d;
                best = e;
            }
        }
        return best;
    }

    /** Confere a descida: uma vez, fora do registro, entidade na overworld, piloto sentado, caixa vazia e retrato igual à foto. */
    /** O piloto da descida (fase EARTH_ENTRY da missão): aponta o motor contra a velocidade da superfície e pousa a nave no motor. */
    private static MissionPilot descentPilot;

    /** Alcance do chão olhado pelo piloto: em x (a linha do voo, onde ele ainda anda perto do chão) e em z (a pegada da nave e folga). */
    private static final int GROUND_REACH_X = 48;
    private static final int GROUND_REACH_Z = 16;
    /** Sem o chunk só se sabe o terreno do gerador, sem as árvores: folga para a copa mais alta. */
    private static final int UNLOADED_MARGIN = 32;
    /** Passo (blocos) das amostras do gerador onde o chunk não chegou, e a memória delas (o ruído é caro). */
    private static final int GENERATOR_STEP = 8;
    private static final java.util.Map<Long, Integer> generatorHeights = new java.util.HashMap<>();

    /**
     * A altura do chão para o piloto da descida: o topo mais alto de TODAS as colunas até {@value #GROUND_REACH_X} blocos em x e
     * {@value #GROUND_REACH_Z} em z, contando as folhas (o casco bate na copa como em pedra; a altura "sem folhas", amostrada só na linha
     * do z da nave, deixava o piloto enganado e a nave batia). Onde o chunk ainda não chegou vale o gerador de terreno mais
     * {@value #UNLOADED_MARGIN}. Errar para cima é seguro: o piloto só termina a descida mais
     * devagar e gasta mais combustível.
     */
    private static double groundY(com.spacehorizons.space.SolarSystem.Body body, double x, double z) {
        MinecraftServer server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        ServerLevel level = server == null ? null : com.spacehorizons.space.travel.TravelTransfers.findLevel(server, body.planet());
        if (level == null) {
            return MissionDevtest.surfaceY(body, x, z);
        }
        var type = net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING;
        int cx = (int) Math.floor(x);
        int cz = (int) Math.floor(z);
        int highest = level.getMinY();
        for (int bx = cx - GROUND_REACH_X; bx <= cx + GROUND_REACH_X; bx++) {
            for (int bz = cz - GROUND_REACH_Z; bz <= cz + GROUND_REACH_Z; bz++) {
                if (level.hasChunk(bx >> 4, bz >> 4)) {
                    highest = Math.max(highest, level.getHeight(type, bx, bz));
                } else {
                    int gx = Math.floorDiv(bx, GENERATOR_STEP) * GENERATOR_STEP;
                    int gz = Math.floorDiv(bz, GENERATOR_STEP) * GENERATOR_STEP;
                    highest = Math.max(highest, UNLOADED_MARGIN + generatorHeights.computeIfAbsent(((long) gx << 32) ^ (gz & 0xFFFFFFFFL),
                            key -> level.getChunkSource().getGenerator().getBaseHeight(gx, gz, type, level, level.getChunkSource().randomState())));
                }
            }
        }
        return highest;
    }

    private static RocketEntity pilotShip;
    private static boolean pilotRegistered;
    private static boolean pilotStarted;
    private static double firstSeenDeviation = Double.NaN;
    private static double firstSeenY;
    private static double pilotLastClock = Double.NaN;
    private static net.minecraft.world.phys.Vec3 pilotLastPos;
    private static double pilotLastAlt = Double.NaN;
    private static double pilotLastSpeed = Double.NaN;

    private static void startPilot(MinecraftServer server, RocketEntity ship) {
        if (descentPilot != null || pilotShip == ship) {
            return;
        }
        pilotShip = ship;
        // quem está em pé no convés não é piloto sentado: a nave obedece ao comando do teste mesmo assim
        ship.setDevtestPilot(true);
        firstSeenDeviation = Math.hypot(ship.getX() - expectedX, ship.getZ() - expectedZ);
        firstSeenY = ship.getY();
        pilotLastClock = Double.NaN;
        descentPilot = MissionPilot.earthEntry(ship.stats(), ship.portrait().sizeY / 2.0, ShipDescentDevtest::groundY,
                line -> SpaceHorizons.LOGGER.info("[AUTOTEST] SHIPDESCENT piloto: {}", line));
        if (!pilotRegistered) {
            pilotRegistered = true;
            NeoForge.EVENT_BUS.addListener(ServerTickEvent.Pre.class, e -> drivePilot(e.getServer()));
        }
    }

    /** Todo tick do servidor: o piloto da descida comanda a nave até a fase DONE (pouso ou batida). */
    private static void drivePilot(MinecraftServer server) {
        if (descentPilot == null || pilotShip == null) {
            return;
        }
        if (pilotShip.isRemoved()) {
            ShipAscentDevtest.check("a nave foi destruída na descida", false,
                    "última posição " + pilotLastPos + ", altura " + f(pilotLastAlt) + ", velocidade " + f(pilotLastSpeed));
            descentPilot = null;
            pilotShip = null;
            FlightDevtest.mark("end");
            return;
        }
        var snap = pilotShip.flight().snapshot();
        if (snap == null) {
            return;
        }
        pilotLastPos = pilotShip.position();
        if (snap.state() != null) {
            pilotLastAlt = snap.state().altitude();
            pilotLastSpeed = snap.state().v().length();
        }
        double clock = SpaceClock.ticks(server.overworld());
        double rate = Double.isNaN(pilotLastClock) ? 1.0 : clock - pilotLastClock;
        pilotLastClock = clock;
        descentPilot.clockRate(rate >= 0.0 && rate <= 4.0 ? rate : 1.0);
        MissionPilot.Out out = descentPilot.step(snap, clock);
        int flags = out.nextSas() ? RocketControlPayload.FLAG_NEXT_SAS : 0;
        pilotShip.applyControl(new RocketControlPayload((float) out.pitch(), (float) out.yaw(), 0.0F, (float) out.throttle(), (byte) flags));
        if (descentPilot.finished()) {
            // o acelerador fica no último comando: zera, senão a nave com empuxo de sobra decola de novo do chão
            pilotShip.applyControl(new RocketControlPayload(0.0F, 0.0F, 0.0F, 0.0F, (byte) 0));
            SpaceHorizons.LOGGER.info("[AUTOTEST] SHIPDESCENT piloto terminou na fase {} em {} ticks, nave em {} modo {}", descentPilot.phase(), descentPilot.ticks(),
                    pilotShip.position(), pilotShip.flight().mode());
            descentPilot = null;
            FlightDevtest.mark("end");
        }
    }



    private static void finish(MinecraftServer server, RocketEntity entity) {
        done = true;
        ShipAscentDevtest.check("descida disparou (uma vez)", started, "começou " + started);
        ShipAscentDevtest.check("nave saiu do ShipRegistry", ShipRegistry.get(server).byId(shipId) == null, "registro " + ShipRegistry.get(server).byId(shipId));
        if (entity == null) {
            ShipAscentDevtest.check("RocketEntity com isShip() na overworld", false, "nenhuma após " + ticks + " ticks");
            FlightDevtest.mark("sd_done");
            return;
        }
        startPilot(server, entity);
        // o desvio é o da primeira vez que a nave apareceu: a conversão leva ~100 ticks e o piloto já a moveu desde então
        double horizontal = Double.isNaN(firstSeenDeviation) ? Math.hypot(entity.getX() - expectedX, entity.getZ() - expectedZ) : firstSeenDeviation;
        ShipAscentDevtest.check("RocketEntity com isShip() na overworld perto do ponto esperado", horizontal <= POSITION_TOLERANCE,
                String.format("desvio horizontal %.1f, altura %.1f (esperada %.1f)", horizontal, entity.getY(), expectedY));
        ServerPlayer player = server.getPlayerList().getPlayers().get(0);
        if (ShipAscentDevtest.STANDING) {
            // o tripulante entra no convés da entidade um ou dois ticks depois (espera o jogador chegar à dimensão): a conferência é em crewOnEntity
            ShipAscentDevtest.check("descida sem recusa com o tripulante em pé (a nave virou entidade)", player.getVehicle() == null, "veículo=" + player.getVehicle());
        } else {
            ShipAscentDevtest.check("piloto sentado na nave na Terra", player.getVehicle() == entity, "veículo=" + player.getVehicle());
        }
        ShipAscentDevtest.check("caixa do estaleiro sem blocos", yardEmpty(server), "caixa " + yardBox);
        if (photo != null) {
            RocketPortrait after = entity.portrait();
            ShipAscentDevtest.check("retrato: mesma contagem de blocos da foto", after.blockCount() == photo.blockCount(),
                    "foto " + photo.blockCount() + ", depois " + after.blockCount());
            ShipAscentDevtest.check("retrato: mesma grade de blocos", sameGrid(photo, after), "tamanho " + after.sizeX + "x" + after.sizeY + "x" + after.sizeZ);
            ShipAscentDevtest.check("retrato: mesmas entidades de bloco (NBT do baú)", sameBlockEntities(photo, after),
                    "foto " + photo.blockEntities().size() + ", depois " + after.blockEntities().size());
            // a carga é a do começo da descida (a subida gastou parte da foto do chão); o acelerador está em 0, então nada queima no caminho
            ShipAscentDevtest.check("retrato: mB dos tanques (soma) iguais ao combustível da nave no começo da descida",
                    Math.abs(after.fuelInTanksMb() - descentFuelMb) < 1.0, "começo da descida " + descentFuelMb + " mB, depois " + after.fuelInTanksMb()
                            + " mB (no chão eram " + photo.fuelInTanksMb() + ")");
        }
        SpaceHorizons.LOGGER.info("[AUTOTEST] SHIPDESCENT entidade na Terra: {}, altura {}, {} ticks", entity.position(), entity.getY(), ticks);
        FlightDevtest.mark("sd_done");
    }

    /**
     * Depois do pouso pelo piloto da missão (fase EARTH_LANDING): confere a nave pousada inteira, desmonta com {@link RocketLanding#land} e
     * confere os blocos no chão contra a foto do chão (girada como a desmontagem gira), o baú, os mB, nenhum item solto e nenhuma nave fantasma.
     */
    static void landAndCheck(Minecraft mc) {
        ShipGroundDevtest.onServer(mc, "pouso", (server, level, player) -> {
            RocketEntity ship = shipOf(player);
            if (ship == null || !ship.isShip()) {
                ShipAscentDevtest.check("nave pousada com o piloto sentado (ou o tripulante em pé)", false, "veículo " + player.getVehicle());
                FlightDevtest.mark("sd_landed");
                return;
            }
            ServerLevel ground = (ServerLevel) ship.level();
            ShipAscentDevtest.check("pouso suave: nave em LANDED, inteira", ship.flight().mode() == FlightMode.LANDED && ship.portrait().blockCount() == photo.blockCount(),
                    "modo " + ship.flight().mode() + ", blocos " + ship.portrait().blockCount() + ", em " + ship.position());
            int turns = PortraitGrid.quarterTurnsFromYaw(ship.yawDegrees());
            RocketPortrait rotated = ship.portrait().rotated(turns);
            RocketPortrait photoRotated = photo.rotated(turns);
            BlockPos origin = RocketLanding.originFor(ship.position(), rotated.sizeX, rotated.sizeY, rotated.sizeZ);
            int fuel = (int) Math.floor(ship.fuelMb());
            DeckCrew.Member crewBefore = DeckCrew.member(player.getUUID());
            DeckState before = crewBefore == null ? null : crewBefore.state();
            watching = false;
            ShipAscentDevtest.watchDamage(player);
            if (before != null) {
                ShipAscentDevtest.check("pouso: o tripulante não atravessou o piso na descida (pé sobre o piso local, mínimo " + f(minFootRel) + ")", minFootRel >= -0.001,
                        "mínimo " + f(minFootRel));
                ShipAscentDevtest.check("pouso: o tripulante ficou parado na nave (desvio máximo " + f(maxDriftXz) + " bloco)", maxDriftXz < 0.1, "desvio " + f(maxDriftXz));
            }
            try {
                RocketLanding.land(ground, ship);
            } catch (RocketException e) {
                ShipAscentDevtest.check("desmontagem no chão", false, e.getMessage());
                FlightDevtest.mark("sd_landed");
                return;
            }
            int blocks = 0;
            int mismatches = 0;
            int tankMb = 0;
            int chestItems = 0;
            for (int x = 0; x < rotated.sizeX; x++) {
                for (int y = 0; y < rotated.sizeY; y++) {
                    for (int z = 0; z < rotated.sizeZ; z++) {
                        BlockState expected = photoRotated.get(x, y, z);
                        if (expected.isAir()) {
                            continue;
                        }
                        BlockPos pos = origin.offset(x, y, z);
                        BlockState actual = ground.getBlockState(pos);
                        blocks += actual.isAir() ? 0 : 1;
                        mismatches += actual.equals(expected) ? 0 : 1;
                        BlockEntity be = ground.getBlockEntity(pos);
                        if (be instanceof RocketFuelTankBlockEntity tank) {
                            tankMb += tank.fuelMb();
                        } else if (be instanceof Container container) {
                            for (int i = 0; i < container.getContainerSize(); i++) {
                                chestItems += container.getItem(i).getCount();
                            }
                        }
                    }
                }
            }
            ShipAscentDevtest.check("chão: os " + photo.blockCount() + " blocos da foto de volta", blocks == photo.blockCount(), "blocos " + blocks);
            ShipAscentDevtest.check("chão: cada bloco igual à foto (girada " + turns + " quarto(s))", mismatches == 0, "diferentes " + mismatches);
            ShipAscentDevtest.check("chão: itens do baú iguais à foto (" + PHOTO_CHEST_ITEMS + ")", chestItems == PHOTO_CHEST_ITEMS, "itens " + chestItems);
            ShipAscentDevtest.check("chão: mB dos tanques iguais ao combustível da nave no pouso", tankMb == fuel, "tanques " + tankMb + " mB, nave " + fuel + " mB");
            AABB around = new AABB(origin).expandTowards(rotated.sizeX, rotated.sizeY, rotated.sizeZ).inflate(8.0);
            int drops = ground.getEntitiesOfClass(ItemEntity.class, around).size();
            ShipAscentDevtest.check("chão: nenhum item solto em volta", drops == 0, "itens soltos " + drops);
            int ghosts = ShipRegistry.get(server).all().size();
            ShipAscentDevtest.check("nenhuma nave fantasma no registro", ghosts == 0, "naves " + ghosts);
            if (before != null) {
                org.joml.Vector3d want = DeckYardMap.landed(before.pos, turns, photo.sizeX, photo.sizeZ, origin.getX(), origin.getY(), origin.getZ());
                double err = Math.sqrt(player.distanceToSqr(want.x, want.y, want.z));
                boolean solidBelow = !ground.getBlockState(BlockPos.containing(player.getX(), player.getY() - 0.2, player.getZ())).getCollisionShape(ground, BlockPos.containing(player.getX(),
                        player.getY() - 0.2, player.getZ())).isEmpty();
                boolean inside = ground.getBlockState(BlockPos.containing(player.getX(), player.getY() + 0.1, player.getZ())).getCollisionShape(ground, BlockPos.containing(player.getX(),
                        player.getY() + 0.1, player.getZ())).isEmpty();
                ShipAscentDevtest.check("pouso e desmontagem: o jogador fica em pé no chão no lugar relativo certo (< 0,1 bloco)", err < 0.1,
                        "esperado (" + f(want.x) + ", " + f(want.y) + ", " + f(want.z) + "), está em (" + f(player.getX()) + ", " + f(player.getY()) + ", " + f(player.getZ()) + "), diferença " + f(err));
                ShipAscentDevtest.check("pouso e desmontagem: sobre um bloco sólido e sem estar dentro de um", solidBelow && inside, "sólido embaixo " + solidBelow + ", livre nos pés " + inside);
                ShipAscentDevtest.check("pouso e desmontagem: fora do convés, sem dano de queda e sem sentar", !DeckCrew.isCrew(player) && player.getVehicle() == null && !ShipAscentDevtest.fallHurt
                        && player.fallDistance == 0.0, "tripulante " + DeckCrew.isCrew(player) + ", vida " + f(player.getHealth()) + ", último dano " + ShipAscentDevtest.lastDamage
                        + ", queda " + player.fallDistance);
            }
            SpaceHorizons.LOGGER.info("[AUTOTEST] SHIPDESCENT desmontada em {}: {} blocos, giro {}, {} mB", origin.toShortString(), blocks, turns, tankMb);
            FlightDevtest.mark("sd_landed");
        });
    }

    private static boolean yardEmpty(MinecraftServer server) {
        ServerLevel yard = ShipYard.level(server);
        if (yard == null || yardBox == null) {
            return false;
        }
        int blocks = 0;
        for (int x = 0; x < yardBox.sizeX(); x++) {
            for (int y = 0; y < yardBox.sizeY(); y++) {
                for (int z = 0; z < yardBox.sizeZ(); z++) {
                    if (!yard.getBlockState(new BlockPos(yardBox.minX() + x, yardBox.minY() + y, yardBox.minZ() + z)).isAir()) {
                        blocks++;
                    }
                }
            }
        }
        return blocks == 0;
    }

    private static boolean sameGrid(RocketPortrait a, RocketPortrait b) {
        if (a.sizeX != b.sizeX || a.sizeY != b.sizeY || a.sizeZ != b.sizeZ) {
            return false;
        }
        for (int x = 0; x < a.sizeX; x++) {
            for (int y = 0; y < a.sizeY; y++) {
                for (int z = 0; z < a.sizeZ; z++) {
                    if (!a.get(x, y, z).equals(b.get(x, y, z))) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    /**
     * Mesmas entidades de bloco nas mesmas posições, com o mesmo NBT tirando o combustível dos tanques: a subida e a circularização gastam
     * combustível, e a carga dos tanques é conferida à parte (pela soma, contra o combustível da nave no começo da descida).
     */
    private static boolean sameBlockEntities(RocketPortrait a, RocketPortrait b) {
        if (a.blockEntities().size() != b.blockEntities().size()) {
            return false;
        }
        for (var e : a.blockEntities().long2ObjectEntrySet()) {
            var other = b.blockEntities().get(e.getLongKey());
            if (other == null || !withoutFuel(e.getValue()).equals(withoutFuel(other))) {
                return false;
            }
        }
        return true;
    }

    private static net.minecraft.nbt.CompoundTag withoutFuel(net.minecraft.nbt.CompoundTag tag) {
        var copy = tag.copy();
        copy.remove(RocketFuelTankBlockEntity.FUEL_KEY);
        return copy;
    }
}
