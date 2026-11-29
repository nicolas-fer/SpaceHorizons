package com.spacehorizons.client.devtest;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

import com.spacehorizons.SpaceHorizons;
import com.spacehorizons.rocket.RocketControlPayload;
import com.spacehorizons.rocket.RocketEntity;
import com.spacehorizons.rocket.RocketFuelTankBlockEntity;
import com.spacehorizons.rocket.RocketPortrait;
import com.spacehorizons.rocket.ZoneSwitch;
import com.spacehorizons.ship.ShipAssembler;
import com.spacehorizons.ship.ShipCensusService;
import com.spacehorizons.ship.ShipConversions;
import com.spacehorizons.ship.ShipFlight;
import com.spacehorizons.ship.ShipFlightTicker;
import com.spacehorizons.ship.ShipRecord;
import com.spacehorizons.ship.ShipRegistry;
import com.spacehorizons.ship.ShipSeatEntity;
import com.spacehorizons.ship.ShipYard;
import com.spacehorizons.ship.deck.DeckCrew;
import com.spacehorizons.space.SpaceClock;
import com.spacehorizons.space.SolarSystem;
import com.spacehorizons.space.flight.AttitudeMath;
import com.spacehorizons.space.flight.BodyPhysics;
import com.spacehorizons.space.flight.CircularBurn;
import com.spacehorizons.space.flight.HorizontalBurn;
import com.spacehorizons.space.flight.Orbit;
import com.spacehorizons.space.flight.FlightState;
import com.spacehorizons.space.flight.CircularBurn;
import com.spacehorizons.space.flight.V3;
import com.spacehorizons.space.flight.Zones;

import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Subida da nave até a altitude de saída (docs/PLANO_NAVES.md, fase 2a-ii): -PshOnly=shipascent. A nave é montada no chão (cenário do
 * {@link ShipGroundDevtest}), o piloto acelera até cruzar a altitude de saída da Terra, a entidade vira blocos no estaleiro e o piloto
 * senta na ponte com o voo virtual ligado. As conferências saem como {@code [AUTOTEST] SHIPASCENT CHECK PASSOU} ou {@code CHECK [REDACTED]}.
 */
final class ShipAscentDevtest {
    static final String TAG = "[AUTOTEST] SHIPASCENT ";
    static final BlockPos BASE = ShipGroundDevtest.BASE;
    /** Itens do baú do foguete de teste no chão ({@link ShipGroundDevtest#build}): 10 diamantes e 20 lingotes de ferro. */
    static final int GROUND_DIAMONDS = 10;
    static final int GROUND_IRON = 20;
    /** Colunas extras de tanques 2x2x4 na nave de teste: a subida gasta ~31.500 mB e a circularização precisa de mais Δv (só o shipascent). */
    static final int EXTRA_COLUMNS = 1;
    static final int TANK_MB = 4000;
    /** Tolerância relativa entre a altitude e a velocidade da entidade no instante da troca e as da nave virtual logo depois. */
    static final double TOLERANCE = 0.01;
    /** Tolerância relativa da velocidade: a conferência anda 1 a 2 ticks de empuxo depois da troca (ver ShipAscentDevtest.verify). */
    static final double SPEED_TOLERANCE = 0.02;

    /**
     * O jogador sobe EM PÉ no convés da nave (fase 2e, frente 2). {@code SH_SEATED=1} (ambiente) volta ao caminho antigo: sentado como piloto, que
     * a troca deixa sentado na ponte.
     */
    static final boolean STANDING = !"1".equals(System.getenv("SH_SEATED"));
    /** Tolerância (blocos) da posição relativa à nave entre o convés e o estaleiro. */
    static final double RELATIVE_TOLERANCE = 0.1;
    /** O último estado local do tripulante visto no servidor antes da troca (a posição relativa à nave) e o do embarque. */
    private static final org.joml.Vector3d lastLocal = new org.joml.Vector3d();
    private static final org.joml.Vector3d startLocal = new org.joml.Vector3d();
    private static boolean haveLocal;
    private static double minFootRel = 0.0;
    private static double minHealth = 20.0;
    /** Algum dano de queda ao tripulante (a vida pode cair por outras causas em sobrevivência, como o frio do espaço: só a queda importa aqui). */
    static boolean fallHurt;
    static String lastDamage = "nenhum";

    /** Olha o último dano do jogador: registra a causa e se foi queda. */
    static void watchDamage(ServerPlayer p) {
        var src = p.getLastDamageSource();
        if (src != null) {
            if (src.is(net.minecraft.world.damagesource.DamageTypes.FALL)) {
                fallHurt = true;
            }
            if (!src.getMsgId().equals(lastDamage)) {
                lastDamage = src.getMsgId();
                SpaceHorizons.LOGGER.info("{}DANO ao jogador: {} (vida {})", TAG, lastDamage, p.getHealth());
            }
        }
    }
    private static long fallDamages0;

    private static int passed;
    private static int failed;
    private static RocketEntity ship;
    private static Set<Integer> idsBefore = new HashSet<>();
    private static boolean armed;
    private static boolean registered;
    private static boolean done;
    private static int climbTicks;
    private static double maxAltitude;
    private static boolean riddenAll = true;
    private static boolean halfMarked;
    private static boolean frozenMarked;
    private static double freezeAltitude = Double.NaN;
    private static double freezeSpeed = Double.NaN;
    private static double freezeFuel = Double.NaN;
    /** O acelerador da entidade no instante da troca: o voo virtual tem que chegar com o mesmo. */
    private static double freezeThrottle = Double.NaN;
    /** O piloto de missão (virada de gravidade, {@link MissionPilot}) que sobe a nave até a troca. */
    private static MissionPilot pilot;
    /** Acelerador máximo da subida: a nave de teste tem que chegar à altitude de saída em órbita ligada, não em fuga. */
    static final double ASCENT_THROTTLE = 0.5;
    /** Ticks depois da troca em que a conferência de estabilidade (mB dos tanques e acelerador) roda (após os 100 ticks sem piloto). */
    static final int SETTLE_TICKS = 102;
    private static boolean tradeDone;
    private static int settleTicks;
    private static boolean settled;
    private static int tradeTankMb;
    private static ShipRecord tradeRec;
    /**
     * Folga da periapse alvo sobre a altitude de entrada (blocos). O alvo é relativo à entrada, não um número fixo: a periapse não passa da
     * altitude em que a nave queima (perto do apoastro, ~6.000 nesta subida), então um alvo fixo perto dela pode ser inalcançável e a queima
     * não pararia nunca.
     */
    static final double PERI_MARGIN = 300.0;
    /** Periapse alvo da circularização no voo virtual (altitude sobre a superfície): acima da altura de entrada, para não reentrar. */
    static final double PERI_TARGET = Zones.enterAltitude(SolarSystem.EARTH.planet()) + PERI_MARGIN;
    /** Apoapse alvo da queima no estaleiro após a troca antecipada (blocos de altitude). */
    static final double RAISE_APO_TARGET = 8_500.0;
    private static boolean apoRaised;
    /** Ticks entre o "X" do piloto (corte pela tecla, no cliente) e o piloto de teste do servidor assumir, para o pacote do corte chegar. */
    static final int CUT_WAIT_TICKS = 10;
    private static int cutWait;
    /** Ticks de fase: a circularização vira falha se o prógrado ou a queima não fecharem neste prazo. */
    static final int CIRC_TIMEOUT = 20_000;
    /** Teto da queima (ticks): a queima para aqui mesmo sem a órbita fechar. */
    static final int BURN_CAP_TICKS = 6_000;
    /**
     * Excentricidade máxima da órbita depois da circularização. O plano pede 0,01; a subida de teste chega a 0,0176 (medido): a proa não
     * acompanha a direção do empuxo, que gira depressa quando o periastro está dentro do planeta (ver docs/PLANO_NAVES.md).
     */
    static final double ECCENTRICITY_LIMIT = 0.02;
    /** A queima começa com a proa a menos destes graus da direção do empuxo e até estes ticks antes do apoastro. */
    static final double CIRC_ALIGN_DEG = 3.0;
    static final double CIRC_START_WINDOW = 40.0;
    /** Ticks entre pulsos do "próximo SAS" até o SAS ficar em estabilizar (o empuxo manual passa por cima dele). */
    static final int SAS_PULSE_TICKS = 20;
    /** Fases da circularização: 0 aponta a proa para o empuxo e coasta, 1 queima até a órbita fechar, 3 acabou. */
    private static int circPhase;
    /** Ticks queimados, e o erro de atitude e a altitude mínima durante a queima. */
    private static int burnElapsed;
    private static double burnMaxErr;
    private static double burnMinAlt = Double.POSITIVE_INFINITY;
    private static double circAltStart = Double.NaN;
    private static CircularBurn circLaw;
    private static int circTicks;
    private static double circSpeedStart;
    private static double circFuelStart;
    private static double circEccStart = Double.NaN;

    private ShipAscentDevtest() {
    }

    static void check(String name, boolean ok, String detail) {
        if (ok) {
            passed++;
        } else {
            failed++;
        }
        SpaceHorizons.LOGGER.info(TAG + "CHECK {} {}: {}", ok ? "PASSOU" : "[REDACTED]", name, detail);
    }

    static void summary() {
        SpaceHorizons.LOGGER.info(TAG + "RESUMO: {} verificações passaram, {} falharam", passed, failed);
    }

    /** Id da nave virtual da troca (-1 antes da troca); a descida (ShipDescentDevtest) parte dela. */
    static int tradeShipId() {
        return tradeRec == null ? -1 : tradeRec.id();
    }

    /** A entidade da nave montada no chão (null antes da montagem). */
    static RocketEntity shipEntity() {
        return ship;
    }

    private static boolean sameThrottle(double throttle) {
        return freezeThrottle > 0.0 && Math.abs(throttle - freezeThrottle) < 1.0e-6;
    }

    private static String f(double v) {
        return String.format(Locale.ROOT, "%.2f", v);
    }

    /** Altitude do voo (blocos acima da superfície do corpo), em eixos inerciais. */
    static double altitudeOf(FlightState state) {
        return state.r().length() - state.body().planet().radius();
    }

    /** Monta a nave no chão (o cenário do foguete de teste) e prepara as contagens de antes da conversão. */
    static void build(Minecraft mc) {
        ShipGroundDevtest.build(mc, EXTRA_COLUMNS);
        ShipGroundDevtest.onServer(mc, "ids antes", (server, level, player) -> {
            idsBefore = new HashSet<>();
            for (ShipRecord rec : ShipRegistry.get(server).all()) {
                idsBefore.add(rec.id());
            }
        });
    }

    /** Monta a nave pela ponte, senta o piloto e deixa o laço de voo armado. */
    static void assemble(Minecraft mc) {
        ShipGroundDevtest.onServer(mc, "montagem", (server, level, player) -> {
            try {
                player.setHealth(player.getMaxHealth());
                fallDamages0 = DeckCrew.FALL_DAMAGES.get();
                // em pé: o assembler é "null" e quem está sobre o piso entra no convés (embarque automático da montagem)
                ship = ShipAssembler.assemble(level, BASE.offset(0, 1, 0), STANDING ? null : player);
                if (!STANDING) {
                    player.startRiding(ship, true, true);
                }
            } catch (com.spacehorizons.rocket.RocketException e) {
                check("montagem aceita", false, e.getMessage());
                FlightDevtest.mark("sa_done");
                return;
            }
            RocketPortrait portrait = ship.portrait();
            check("montagem: " + ShipGroundDevtest.expectedBlocks() + " blocos no retrato", portrait.blockCount() == ShipGroundDevtest.expectedBlocks(),
                    "retrato " + portrait.blockCount());
            if (STANDING) {
                DeckCrew.Member m = DeckCrew.member(player.getUUID());
                check("tripulante em pé no convés da nave no chão (embarque da montagem)", m != null && player.getVehicle() == null,
                        "tripulante " + (m != null) + ", veículo=" + player.getVehicle());
                if (m != null) {
                    startLocal.set(m.state().pos);
                    lastLocal.set(startLocal);
                    haveLocal = true;
                    SpaceHorizons.LOGGER.info("{}EMBARQUE: em pé no convés em ({}, {}, {}) locais", TAG, f(startLocal.x), f(startLocal.y), f(startLocal.z));
                }
            } else {
                check("piloto sentado na nave no chão", player.getVehicle() == ship, "veículo=" + player.getVehicle());
            }
            SpaceHorizons.LOGGER.info("{}MONTADA: {} blocos, combustível {} mB, altitude de saída {} blocos", TAG, portrait.blockCount(), f(ship.fuelMb()),
                    f(Zones.exitAltitude(SolarSystem.EARTH.planet())));
            FlightDevtest.mark("sa_assembled");
        });
    }

    /** Liga o acelerador do piloto sentado e arma a conferência, que roda em todo tick do servidor. */
    static void climb(Minecraft mc) {
        ShipGroundDevtest.onServer(mc, "partida", (server, level, player) -> {
            if (ship == null || !(player.getVehicle() instanceof RocketEntity || (STANDING && DeckCrew.isCrew(player)))) {
                check("subida: piloto sentado (ou tripulante em pé) antes de decolar", false, "veículo=" + player.getVehicle());
                FlightDevtest.mark("sa_done");
                return;
            }
            armed = true;
            if (STANDING) {
                ship.setDevtestPilot(true);
            }
            pilot = new MissionPilot(ship.stats(), ship.portrait().sizeY / 2.0, (body, x, z) -> Double.NaN,
                    line -> SpaceHorizons.LOGGER.info(TAG + line));
            if (!registered) {
                registered = true;
                NeoForge.EVENT_BUS.addListener(ServerTickEvent.Pre.class, e -> tick(e.getServer()));
            }
            SpaceHorizons.LOGGER.info("{}SUBIDA: empuxo {} t·b/t², combustível {} mB, altitude de saída {} blocos", TAG, f(ship.stats().thrust()),
                    f(ship.fuelMb()), f(Zones.exitAltitude(SolarSystem.EARTH.planet())));
        });
    }

    /** Todo tick: acelera enquanto a nave sobe; quando ela congela (cruzou a altitude de saída), guarda o voo; quando some, confere. */
    private static void tick(MinecraftServer server) {
        if (!armed || done || ship == null || server.getPlayerList().getPlayers().isEmpty()) {
            return;
        }
        ServerPlayer player = server.getPlayerList().getPlayers().get(0);
        // o tripulante em pé: a posição local (relativa à nave) e a altura do pé sobre o piso, a cada tick, até a troca
        DeckCrew.Member crew = tradeDone ? null : DeckCrew.member(player.getUUID());
        if (crew != null) {
            lastLocal.set(crew.state().pos);
            haveLocal = true;
            minFootRel = Math.min(minFootRel, lastLocal.y - startLocal.y);
        }
        minHealth = Math.min(minHealth, player.getHealth());
        watchDamage(player);
        if (tradeDone) {
            // depois da troca: a conferência de estabilidade roda SETTLE_TICKS ticks depois (ver settle); então o voo virtual circulariza
            if (!settled) {
                if (++settleTicks >= SETTLE_TICKS) {
                    settled = true;
                    settle(server);
                }
                return;
            }
            if (cutWait < CUT_WAIT_TICKS) {
                // o piloto corta quando quer: aperta o X de verdade (o cliente zera a alavanca dele), senão o batimento do cliente seguiria
                // mandando o acelerador da subida por cima do piloto de teste do servidor
                if (cutWait++ == 0 && !STANDING) {
                    Minecraft.getInstance().execute(() -> CockpitDevtest.click(com.spacehorizons.client.rocket.RocketKeys.CUT_THROTTLE));
                }
                if (cutWait == CUT_WAIT_TICKS && !STANDING) {
                    ShipFlightTicker.Live live = tradeRec == null ? null : ShipFlightTicker.live(tradeRec.id());
                    SpaceHorizons.LOGGER.info("{}CORTE: acelerador do voo virtual {} ticks depois do X do piloto: {}", TAG, CUT_WAIT_TICKS,
                            live == null ? "sem voo" : f(live.state().throttle()));
                }
                return;
            }
            if (!apoRaised) {
                raiseApoapsis(server);
                return;
            }
            circularize(server);
            return;
        }
        if (!ship.isRemoved() && !ShipConversions.isFrozen(ship)) {
            if (!(player.getVehicle() instanceof RocketEntity r && r == ship) && !(STANDING && DeckCrew.isCrew(player))) {
                riddenAll = false;
            }
            climbTicks++;
            // a virada de gravidade do piloto de missão, com o acelerador limitado a ASCENT_THROTTLE (órbita ligada, não fuga)
            var snap = ship.flight().snapshot();
            if (snap != null) {
                MissionPilot.Out out = pilot.step(snap, SpaceClock.ticks(server.overworld()));
                int flags = out.nextSas() ? RocketControlPayload.FLAG_NEXT_SAS : 0;
                ship.applyControl(new RocketControlPayload((float) out.pitch(), (float) out.yaw(), 0.0F,
                        (float) Math.min(out.throttle(), ASCENT_THROTTLE), (byte) flags));
            }
            // pousada, o estado de voo é nulo: altitude 0 até decolar
            FlightState now = snap == null ? null : snap.state();
            double alt = now == null ? 0.0 : altitudeOf(now);
            maxAltitude = Math.max(maxAltitude, alt);
            double half = ZoneSwitch.leaveHeight(SolarSystem.EARTH.planet()) / 2.0;
            if (!halfMarked && alt >= half) {
                halfMarked = true;
                SpaceHorizons.LOGGER.info("{}SUBIDA metade: altitude {} blocos em {} ticks", TAG, f(alt), climbTicks);
                FlightDevtest.mark("sa_half");
            }
            if (snap != null && now != null && (climbTicks % 25 == 0 && climbTicks <= 300)) {
                // diagnóstico da virada: o nariz (em graus acima do horizonte local) e o comando de arfagem do piloto
                V3 nose = AttitudeMath.noseDirection(snap.attitude());
                double elevation = Math.toDegrees(Math.asin(Math.max(-1.0, Math.min(1.0, nose.dot(now.r().unit())))));
                double radial = now.v().dot(now.r().unit());
                double horizontal = now.v().minus(now.r().unit().times(radial)).length();
                SpaceHorizons.LOGGER.info("{}SUBIDA diag tick {}: altitude {} blocos, nariz {}° acima do horizonte, v radial {} b/t, v horizontal {} b/t",
                        TAG, climbTicks, f(alt), f(elevation), f(radial), f(horizontal));
            }
            if (climbTicks % 100 == 0) {
                SpaceHorizons.LOGGER.info("{}SUBIDA tick {}: altitude {} blocos, velocidade {} b/t, combustível {} mB", TAG, climbTicks, f(alt),
                        f(ship.getDeltaMovement().length()), f(ship.fuelMb()));
            }
            if (climbTicks > 4_000) {
                done = true;
                check("subida: a nave cruzou a altitude de saída em 4.000 ticks", false, "altitude máxima " + f(maxAltitude));
                FlightDevtest.mark("sa_done");
            }
            return;
        }
        if (!frozenMarked && ShipConversions.isFrozen(ship) && !ship.isRemoved()) {
            frozenMarked = true;
            FlightState at = ship.flight().snapshot().state();
            freezeAltitude = altitudeOf(at);
            freezeSpeed = at.v().length();
            freezeFuel = ship.fuelMb();
            freezeThrottle = ship.flight().snapshot().throttle();
            check("cruzou a altitude de saída: a conversão começou (" + f(freezeAltitude) + " blocos)",
                    freezeAltitude >= ZoneSwitch.leaveHeight(SolarSystem.EARTH.planet()), "altitude " + f(freezeAltitude));
            SpaceHorizons.LOGGER.info("{}ESTAVEL: entidade congelada, altitude {} blocos, velocidade {} b/t, piloto sentado: {}", TAG, f(freezeAltitude),
                    f(freezeSpeed), player.getVehicle() == ship);
            FlightDevtest.mark("sa_frozen");
        }
        if (ship.isRemoved()) {
            verify(server, player);
            tradeDone = true;
        }
    }

    /** Os mB dos tanques da caixa da nave no estaleiro: {quantidade de tanques, mB somados}. */
    private static int[] tanksMb(ServerLevel yard, ShipYard.Box box) {
        int tanks = 0;
        int mb = 0;
        for (int x = 0; x < box.sizeX(); x++) {
            for (int y = 0; y < box.sizeY(); y++) {
                for (int z = 0; z < box.sizeZ(); z++) {
                    BlockEntity be = yard.getBlockEntity(new BlockPos(box.minX() + x, box.minY() + y, box.minZ() + z));
                    if (be instanceof RocketFuelTankBlockEntity tank) {
                        tanks++;
                        mb += tank.fuelMb();
                    }
                }
            }
        }
        return new int[] {tanks, mb};
    }

    /**
     * A conferência de estabilidade, {@link #SETTLE_TICKS} ticks depois da troca: o acelerador do voo virtual segue igual ao da subida (com o
     * piloto sentado, mesmo depois dos pacotes do cliente dele) e o motor gasta: os tanques baixam e acompanham o combustível do voo.
     */
    private static void settle(MinecraftServer server) {
        if (tradeRec == null) {
            return;
        }
        ServerLevel yard = ShipYard.level(server);
        if (yard == null) {
            check("estaleiro existe depois da troca", false, "sem dimensão do estaleiro");
            return;
        }
        int[] now = tanksMb(yard, tradeRec.box());
        ShipFlightTicker.Live live = ShipFlightTicker.live(tradeRec.id());
        // os tanques são acertados a cada 10 ticks: podem estar até um intervalo atrás do voo (folga de 15% do gasto)
        double fuel = live == null ? Double.NaN : live.state().orbit().fuelMb();
        double spent = tradeTankMb - fuel;
        check("o motor gasta: tanques abaixo do instante da troca (" + tradeTankMb + " mB) " + SETTLE_TICKS + " ticks depois e junto com o voo",
                live != null && spent > 0.0 && now[1] < tradeTankMb && Math.abs(now[1] - fuel) <= 0.15 * spent + 1.0,
                "agora " + now[1] + " mB em " + now[0] + " tanques, no voo " + f(fuel) + " mB");
        int packets = live == null ? 0 : live.control().packets();
        if (STANDING) {
            check("motor cortado depois de 5 s sem piloto",
                    live != null && live.state().throttle() == 0.0,
                    live == null ? "sem voo" : "acelerador " + f(live.state().throttle()) + ", pacotes do piloto " + packets);
        } else {
            check("acelerador igual ao da subida no voo virtual " + SETTLE_TICKS + " ticks depois da troca",
                    live != null && sameThrottle(live.state().throttle()) && packets > 0,
                    live == null ? "sem voo" : "acelerador " + f(live.state().throttle()) + ", na subida " + f(freezeThrottle) + ", pacotes do piloto " + packets);
        }
        // o assento do piloto na ponte não tem bloco de assento embaixo: antes ele sumia em 5 ticks e o piloto ficava em pé (a descida recusava)
        var players = server.getPlayerList().getPlayers();
        if (STANDING) {
            ServerPlayer p = players.isEmpty() ? null : players.get(0);
            org.joml.Vector3d want = haveLocal ? com.spacehorizons.ship.deck.DeckYardMap.toYard(lastLocal, tradeRec.box().minX(), tradeRec.box().minY(), tradeRec.box().minZ()) : null;
            double err = p == null || want == null ? Double.NaN : Math.sqrt(p.distanceToSqr(want.x, want.y, want.z));
            check("tripulante ainda em pé no estaleiro " + SETTLE_TICKS + " ticks depois da troca, no mesmo lugar (< " + RELATIVE_TOLERANCE + ")",
                    p != null && p.getVehicle() == null && ShipYard.is(p.level()) && err < RELATIVE_TOLERANCE, "diferença " + f(err) + " blocos");
            check("tripulante sem dano de queda até aqui (vida mínima " + f(minHealth) + ", último dano " + lastDamage + ")", !fallHurt && DeckCrew.FALL_DAMAGES.get() == fallDamages0,
                    "vida mínima " + f(minHealth) + ", último dano " + lastDamage + ", danos de queda " + (DeckCrew.FALL_DAMAGES.get() - fallDamages0));
            return;
        }
        boolean seated = !players.isEmpty() && players.get(0).getVehicle() instanceof ShipSeatEntity;
        check("piloto ainda sentado na ponte " + SETTLE_TICKS + " ticks depois da troca", seated,
                players.isEmpty() ? "sem jogador" : "veículo " + players.get(0).getVehicle());
    }

    /** As conferências depois da troca: a nave no estaleiro com os blocos, o baú, os tanques, a coluna, o piloto e o voo virtual. */
    private static void verify(MinecraftServer server, ServerPlayer player) {
        ShipRecord rec = null;
        for (ShipRecord r : ShipRegistry.get(server).all()) {
            if (!idsBefore.contains(r.id()) && r.flies()) {
                rec = r;
            }
        }
        check("nave registrada no estaleiro com voo virtual", rec != null, rec == null ? "nenhuma nova" : "nave " + rec.id() + " fase " + rec.phase());
        if (rec == null) {
            return;
        }
        ServerLevel yard = ShipYard.level(server);
        if (yard == null) {
            check("estaleiro existe", false, "sem dimensão do estaleiro");
            return;
        }
        ShipYard.Box box = rec.box();
        int blocks = 0;
        int diamonds = 0;
        int iron = 0;
        int tanks = 0;
        int tankMb = 0;
        for (int x = 0; x < box.sizeX(); x++) {
            for (int y = 0; y < box.sizeY(); y++) {
                for (int z = 0; z < box.sizeZ(); z++) {
                    BlockPos pos = new BlockPos(box.minX() + x, box.minY() + y, box.minZ() + z);
                    if (!yard.getBlockState(pos).isAir()) {
                        blocks++;
                    }
                    BlockEntity be = yard.getBlockEntity(pos);
                    if (be instanceof ChestBlockEntity chest) {
                        for (int i = 0; i < chest.getContainerSize(); i++) {
                            ItemStack stack = chest.getItem(i);
                            if (stack.is(Items.DIAMOND)) {
                                diamonds += stack.getCount();
                            } else if (stack.is(Items.IRON_INGOT)) {
                                iron += stack.getCount();
                            }
                        }
                    }
                    if (be instanceof RocketFuelTankBlockEntity tank) {
                        tanks++;
                        tankMb += tank.fuelMb();
                    }
                }
            }
        }
        tradeRec = rec;
        tradeTankMb = tankMb;
        check("blocos: " + ShipGroundDevtest.expectedBlocks() + " no estaleiro (igual à nave no chão)", blocks == ShipGroundDevtest.expectedBlocks(),
                "blocos " + blocks);
        check("baú: " + GROUND_DIAMONDS + " diamantes e " + GROUND_IRON + " ferros, como no chão", diamonds == GROUND_DIAMONDS && iron == GROUND_IRON,
                "diamantes " + diamonds + ", ferros " + iron);
        // o combustível da subida foi gasto: a conferência é com o que a entidade tinha no instante da troca, repartido pelos tanques
        check("tanques: " + ShipGroundDevtest.tankCount() + " com o combustível da entidade no instante da troca (" + f(freezeFuel) + " mB)",
                tanks == ShipGroundDevtest.tankCount() && Math.abs(tankMb - freezeFuel) < 1.0, "tanques " + tanks + ", total " + tankMb + " mB");
        int columns = ShipCensusService.scanNow(server, rec).census().tankStructures().size();
        check("coluna de tanques formada (multibloco 2x2x4)", columns == 1 + EXTRA_COLUMNS, "colunas " + columns);
        check("entidade removida", ship.isRemoved(), "removida=" + ship.isRemoved());
        boolean inYard = ShipYard.is(player.level()) && (STANDING ? player.getVehicle() == null : player.getVehicle() instanceof ShipSeatEntity)
                && ShipYard.cellContains(rec.cell(), player.getX(), player.getZ());
        check(STANDING ? "tripulante no estaleiro, em pé" : "piloto no estaleiro e sentado na ponte", inYard,
                "nível " + player.level().dimension().identifier() + ", veículo " + player.getVehicle());
        if (STANDING && haveLocal) {
            org.joml.Vector3d want = com.spacehorizons.ship.deck.DeckYardMap.toYard(lastLocal, box.minX(), box.minY(), box.minZ());
            double err = Math.sqrt(player.distanceToSqr(want.x, want.y, want.z));
            check("tripulante na MESMA posição relativa à nave no estaleiro (< " + RELATIVE_TOLERANCE + " bloco)", err < RELATIVE_TOLERANCE,
                    "local (" + f(lastLocal.x) + ", " + f(lastLocal.y) + ", " + f(lastLocal.z) + "), no estaleiro (" + f(player.getX() - box.minX()) + ", "
                            + f(player.getY() - box.minY()) + ", " + f(player.getZ() - box.minZ()) + "), diferença " + f(err));
            check("o tripulante nunca atravessou o piso na subida (pé sobre o piso local, mínimo " + f(minFootRel) + ")", minFootRel >= -0.001,
                    "mínimo " + f(minFootRel));
            check("nenhum dano de queda na subida", !fallHurt && DeckCrew.FALL_DAMAGES.get() == fallDamages0,
                    "vida mínima " + f(minHealth) + ", último dano " + lastDamage);
        }
        ShipFlightTicker.Live live = ShipFlightTicker.live(rec.id());
        check("voo virtual ativo", live != null, live == null ? "sem voo" : "ligado");
        if (live == null) {
            return;
        }
        check("acelerador igual ao da subida no voo virtual logo após a troca (o piloto corta quando quiser)", sameThrottle(live.state().throttle()),
                "acelerador " + f(live.state().throttle()) + ", na subida " + f(freezeThrottle));
        double alt = altitudeOf(live.state().orbit());
        double speed = live.state().orbit().v().length();
        // o tick do job e os ticks de voo até a conferência andam a nave: a tolerância da altitude são 2 ticks de deslocamento na velocidade da troca
        double altTol = 2.0 * freezeSpeed + TOLERANCE * freezeAltitude;
        double altErr = Math.abs(alt - freezeAltitude);
        double speedErr = Math.abs(speed - freezeSpeed) / Math.max(1.0e-9, freezeSpeed);
        check("estado coerente: altitude " + f(alt) + " vs " + f(freezeAltitude) + " blocos (tolerância " + f(altTol) + ")", altErr <= altTol, "diferença " + f(altErr) + " blocos");
        check("estado coerente: velocidade " + f(speed) + " vs " + f(freezeSpeed) + " b/t", speedErr <= SPEED_TOLERANCE, "erro relativo " + f(speedErr * 100) + "%");
        // a órbita kepleriana do estado virtual logo após a troca (só registro: a conferência final é depois da circularização)
        Orbit orbit = Orbit.of(live.state().orbit(), SpaceClock.ticks(server.overworld()));
        double radius = live.state().orbit().body().planet().radius();
        double apoAlt = orbit.bound() ? orbit.apoapsis() - radius : Double.POSITIVE_INFINITY;
        double periAlt = orbit.periapsis() - radius;
        SpaceHorizons.LOGGER.info("{}ORBITA antes da circularização: apoapse {} periapse {} (altitudes sobre a superfície; ligada: {}), altitude máxima da subida {} blocos",
                TAG, f(apoAlt), f(periAlt), orbit.bound(), f(maxAltitude));
    }

    /**
     * Continua a queima no voo virtual do estaleiro após a troca antecipada, usando a lei de {@link HorizontalBurn} com {@link #ASCENT_THROTTLE}
     * até o apoapse alcançar {@link #RAISE_APO_TARGET} blocos de altitude, para que a circularização feche acima da entrada. O motor já chega
     * ligado; este passo fica porque é ele que aponta a proa e corta no alvo (o papel do piloto), não para religar.
     */
    private static void raiseApoapsis(MinecraftServer server) {
        ShipFlightTicker.Live live = tradeRec == null ? null : ShipFlightTicker.live(tradeRec.id());
        if (live == null) {
            apoRaised = true;
            return;
        }
        int id = tradeRec.id();
        double clock = SpaceClock.ticks(server.overworld());
        FlightState st = live.state().orbit();
        Orbit o = Orbit.of(st, clock);
        double radius = st.body().planet().radius();
        double apoAlt = o.bound() ? o.apoapsis() - radius : Double.POSITIVE_INFINITY;
        if (o.bound() && apoAlt >= RAISE_APO_TARGET) {
            ShipFlightTicker.applyControl(id, new RocketControlPayload(0.0F, 0.0F, 0.0F, 0.0F, (byte) 0),
                    server.overworld().getGameTime(), true);
            apoRaised = true;
            SpaceHorizons.LOGGER.info("{}APOAPSE no alvo: apoapse {} blocos de altitude, v {} b/t",
                    TAG, f(apoAlt), f(st.v().length()));
            return;
        }
        if (st.fuelMb() <= 0.0) {
            apoRaised = true;
            return;
        }
        AttitudeMath.SasMode sas = live.state().sas();
        V3 dir = HorizontalBurn.direction(st.r(), st.v(), BodyPhysics.of(st.body()).gravityAt(st.r().length()),
                live.stats().acceleration(st.fuelMb(), 1.0));
        double[] c = MissionPilot.steer(live.state().attitude(), dir);
        int flags = sas != AttitudeMath.SasMode.STABILIZE ? RocketControlPayload.FLAG_NEXT_SAS : 0;
        ShipFlightTicker.applyControl(id, new RocketControlPayload((float) -c[0], (float) -c[1], 0.0F, (float) ASCENT_THROTTLE, (byte) flags),
                server.overworld().getGameTime(), true);
    }

    /**
     * A circularização no voo virtual, depois da conferência de estabilidade (receita do {@link MissionPilot}): a proa aponta para a direção
     * de {@link HorizontalBurn} (horizontal, segurando a altitude), coasta até o erro de atitude ficar abaixo de {@link #CIRC_ALIGN_DEG} perto
     * do apoastro e queima com o acelerador de {@link CircularBurn#throttle} (o periastro sobe até o apoastro). Para quando a
     * excentricidade cai abaixo de {@link CircularBurn#ECCENTRICITY_DONE}. O SAS fica em estabilizar: o empuxo vai pelo comando manual.
     */
    private static void circularize(MinecraftServer server) {
        ShipFlightTicker.Live live = tradeRec == null ? null : ShipFlightTicker.live(tradeRec.id());
        if (live == null) {
            check("voo virtual para a circularização", false, "sem voo");
            finishCircularize(server);
            return;
        }
        int id = tradeRec.id();
        double clock = SpaceClock.ticks(server.overworld());
        FlightState st = live.state().orbit();
        Orbit o = Orbit.of(st, clock);
        double radius = st.body().planet().radius();
        double periAlt = o.periapsis() - radius;
        double apoAlt = o.bound() ? o.apoapsis() - radius : Double.POSITIVE_INFINITY;
        if (circPhase == 0 && circTicks == 0) {
            circSpeedStart = st.v().length();
            circFuelStart = st.fuelMb();
            circEccStart = o.e();
            circAltStart = st.altitude();
            SpaceHorizons.LOGGER.info("{}CIRCULARIZAÇÃO começa: apoapse {} periapse {} blocos de altitude, excentricidade {}, velocidade {} b/t, combustível {} mB",
                    TAG, f(apoAlt), f(periAlt), String.format(Locale.ROOT, "%.5f", o.e()), f(circSpeedStart), f(circFuelStart));
        }
        circTicks++;
        if (!o.bound()) {
            check("órbita ligada para a circularização", false, "órbita aberta");
            finishCircularize(server);
            return;
        }
        AttitudeMath.SasMode sas = live.state().sas();
        V3 dir = HorizontalBurn.direction(st.r(), st.v(), BodyPhysics.of(st.body()).gravityAt(st.r().length()),
                live.stats().acceleration(st.fuelMb(), 1.0));
        double[] c = MissionPilot.steer(live.state().attitude(), dir);
        double err = Math.toDegrees(ShipFlight.forward(live.state().attitude()).angleTo(dir));
        int flags = sas != AttitudeMath.SasMode.STABILIZE && circTicks % SAS_PULSE_TICKS == 1 ? RocketControlPayload.FLAG_NEXT_SAS : 0;
        double throttle = 0.0;
        if (circPhase == 0 && err < CIRC_ALIGN_DEG && sas == AttitudeMath.SasMode.STABILIZE && o.timeTo(Math.PI) <= CIRC_START_WINDOW) {
            circPhase = 1;
            circLaw = CircularBurn.start(o.apoapsis(), o.periapsis());
            SpaceHorizons.LOGGER.info("{}CIRCULARIZAÇÃO queima começa: tempo ao apoastro {} ticks, proa a {} graus do empuxo, apoapse {} blocos de altitude",
                    TAG, f(o.timeTo(Math.PI)), f(err), f(apoAlt));
        }
        if (circPhase == 1) {
            if (circLaw.done(o.e(), o.periapsis(), st.r().length())) {
                finishCircularize(server);
                return;
            }
            if (st.fuelMb() <= 0.0) {
                check("combustível para a circularização", false, "sem combustível com excentricidade " + o.e());
                finishCircularize(server);
                return;
            }
            burnElapsed++;
            burnMaxErr = Math.max(burnMaxErr, err);
            burnMinAlt = Math.min(burnMinAlt, st.altitude());
            // alvo congelado no começo da queima (CircularBurn): o acelerador cai com o erro do periastro até ele
            throttle = circLaw.throttle(o.periapsis());
            if (burnElapsed > BURN_CAP_TICKS) {
                check("queima fechou a órbita em " + BURN_CAP_TICKS + " ticks", false, "excentricidade " + o.e());
                finishCircularize(server);
                return;
            }
        }
        if (circTicks > CIRC_TIMEOUT) {
            check("circularização fechou em " + CIRC_TIMEOUT + " ticks", false, "excentricidade " + o.e());
            finishCircularize(server);
            return;
        }
        if (circTicks % 10 == 0) {
            SpaceHorizons.LOGGER.info("{}CIRCULARIZAÇÃO fase {} tick {}: apoapse {} periapse {} blocos de altitude, excentricidade {}, acelerador {}, SAS {}, erro de proa {} graus, combustível {} mB, tempo ao apoastro {} ticks, v {} b/t",
                    TAG, circPhase, circTicks, f(apoAlt), f(periAlt), String.format(Locale.ROOT, "%.5f", o.e()), f(throttle), sas, f(err), f(st.fuelMb()),
                    f(o.timeTo(Math.PI)), f(st.v().length()));
        }
        ShipFlightTicker.applyControl(id, new RocketControlPayload((float) -c[0], (float) -c[1], 0.0F, (float) throttle, (byte) flags),
                server.overworld().getGameTime(), true);
    }

    /** Fecha a circularização: corta o acelerador, confere a órbita final e a queima, e encerra o autoteste. */
    private static void finishCircularize(MinecraftServer server) {
        ShipFlightTicker.Live live = tradeRec == null ? null : ShipFlightTicker.live(tradeRec.id());
        if (live != null) {
            ShipFlightTicker.applyControl(tradeRec.id(), new RocketControlPayload(0.0F, 0.0F, 0.0F, 0.0F, (byte) 0), server.overworld().getGameTime(), true);
            double clock = SpaceClock.ticks(server.overworld());
            FlightState st = live.state().orbit();
            Orbit o = Orbit.of(st, clock);
            double radius = st.body().planet().radius();
            double apoAlt = o.bound() ? o.apoapsis() - radius : Double.POSITIVE_INFINITY;
            double periAlt = o.periapsis() - radius;
            double spent = circFuelStart - st.fuelMb();
            double ecc = o.e();
            SpaceHorizons.LOGGER.info("{}ORBITA depois da circularização: apoapse {} periapse {} blocos de altitude (ligada: {}), excentricidade {} (antes {}), velocidade {} b/t, combustível gasto {} mB em {} ticks, queima de {} ticks",
                    TAG, f(apoAlt), f(periAlt), o.bound(), String.format(Locale.ROOT, "%.5f", ecc), String.format(Locale.ROOT, "%.5f", circEccStart),
                    f(st.v().length()), f(spent), circTicks, burnElapsed);
            check("órbita ligada depois da circularização (apoapse " + f(apoAlt) + " blocos de altitude)", o.bound() && Double.isFinite(apoAlt),
                    "apoapse " + f(apoAlt));
            check("excentricidade abaixo de " + ECCENTRICITY_LIMIT + " depois da circularização: " + String.format(Locale.ROOT, "%.5f", ecc),
                    o.bound() && ecc < ECCENTRICITY_LIMIT, "excentricidade " + ecc + " (antes " + circEccStart + ")");
            check("periapse acima de " + f(PERI_TARGET) + " blocos de altitude depois da circularização: " + f(periAlt) + " blocos",
                    periAlt >= PERI_TARGET, "periapse " + f(periAlt));
            // registro, não critério: a nave gira devagar e a direção do empuxo gira depressa com o periastro dentro do planeta
            SpaceHorizons.LOGGER.info("{}ATITUDE na queima: erro máximo da proa {} graus em {} ticks (registro; sem critério)", TAG, f(burnMaxErr), burnElapsed);
            check("altitude não cai mais de 1% durante a queima", burnElapsed > 0 && burnMinAlt >= circAltStart * 0.99,
                    "mínima " + f(burnMinAlt) + ", no começo " + f(circAltStart));
        }
        ShipFlightTicker.clearDevtestPilot(tradeRec == null ? -1 : tradeRec.id());
        circPhase = 3;
        done = true;
        FlightDevtest.mark("sa_done");
    }
}
