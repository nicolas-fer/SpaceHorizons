package com.spacehorizons.client.devtest;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CopyOnWriteArrayList;

import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.spacehorizons.SpaceHorizons;
import com.spacehorizons.client.space.SkyObserver;
import com.spacehorizons.client.space.SpaceSun;
import com.spacehorizons.planet.PlanetDefinition;
import com.spacehorizons.planet.PlanetTerrain;
import com.spacehorizons.planet.PlanetTerrains;
import com.spacehorizons.planet.Planets;
import com.spacehorizons.planet.geometry.CubeGeometry;
import com.spacehorizons.planet.geometry.PlanetGeometries;
import com.spacehorizons.rocket.FlightMode;
import com.spacehorizons.rocket.RocketControlPayload;
import com.spacehorizons.rocket.RocketEntity;
import com.spacehorizons.space.SolarSystem;
import com.spacehorizons.space.SpaceClock;
import com.spacehorizons.space.SpaceDimension;
import com.spacehorizons.space.SpaceFrame;
import com.spacehorizons.space.SunModel;
import com.spacehorizons.space.flight.FrameBridge.Local;
import com.spacehorizons.space.travel.BodyTransfer;
import com.spacehorizons.worldgen.FaceCrossing;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Só em dev: os autotestes {@code cubefly} e {@code cubetransfer} da F3 do cubo-esfera ({@code docs/PLANO_CUBO_ESFERA.md}). Rodam com
 * {@code -Dspacehorizons.cubetest=true}, que põe o corpo {@link SolarSystem#CUBETEST} (a dimensão {@code spacehorizons:cubetest}, S = 4.096)
 * no sistema solar: só assim o foguete e as travessias têm física ali.
 *
 * <p><b>cubefly</b>: um foguete de verdade (montado, com o piloto sentado) decola junto da aresta que separa as faces 0 e 1 e segue em
 * cruzeiro (velocidade e rumo no corpo-fixo mantidos pelo teste, sem empuxo) por cima da aresta: o servidor registra a cada tick a posição, a
 * face, o passo no corpo-fixo, a orientação no corpo-fixo, o sol local e se o foguete foi segurado pelo portão de chunks; o cliente registra a
 * cada tick onde o sol cai na câmera do piloto. Os limites são os da F3: sem salto de posição (menos de 1 tick de velocidade), céu a ≤ 6 px no
 * tick do cruzamento, passageiro junto, chunks do destino prontos.
 *
 * <p><b>cubetransfer</b>: a travessia chão ↔ espaço nas 6 faces e nos 8 cantos (conta pura no corpo de verdade: posição ±0,01 bloco, velocidade
 * ±1e-6) e três travessias reais do jogador ({@code goto space}) no centro da face 0, no polo norte e junto de um canto; mais a luz do chão dos
 * dois lados de uma aresta.
 */
final class CubeFlyDevtest {
    private static final String TAG = "[AUTOTEST] CUBEFLY ";
    static final SolarSystem.Body BODY = SolarSystem.CUBETEST;
    static final PlanetDefinition PLANET = Planets.CUBETEST;
    static final CubeGeometry CUBE = PlanetGeometries.cubeOf(PLANET);
    private static final PlanetTerrain TERRAIN = PlanetTerrains.analytic(PLANET);
    private static final double HALF = CUBE.faceSize() / 2.0;

    /** Velocidade horizontal do cruzeiro (blocos por tick): 120 b/s, o voo rápido de verdade, e 1 tick vale 6 blocos. */
    static final double SPEED = 6.0;
    /** Distância (blocos) da plataforma até a aresta. */
    private static final double PAD_TO_EDGE = 120.0;
    private static final double SKY_LIMIT_PX = 6.0;
    private static final double REFERENCE_HEIGHT = 1080.0;

    private static int passed;
    private static int failed;

    private CubeFlyDevtest() {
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

    static String f(double v) {
        return String.format(Locale.ROOT, "%.3f", v);
    }

    private static double sq(double v) {
        return v * v;
    }

    // ------------------------------------------------------------------------------------------------ o percurso

    /** A plataforma e o percurso: onde montar, a altura do cruzeiro e o ponto de partida. */
    record Hop(double padX, double padZ, int padGround, double cruiseY, double pathMax) {
    }

    private static Hop hop;

    /**
     * Escolhe na face 0 o ponto, a {@link #PAD_TO_EDGE} blocos da aresta com a face 1, de onde o caminho para o leste (até 200 blocos além da aresta)
     * passa mais baixo: a altura do cruzeiro é a do ponto mais alto do caminho mais 25, e tem de caber abaixo da altitude de saída.
     */
    static Hop hop() {
        if (hop != null) {
            return hop;
        }
        double exit = com.spacehorizons.space.flight.Zones.exitAltitude(PLANET);
        Hop best = null;
        double bestCost = Double.MAX_VALUE;
        for (double fv = -0.8; fv <= 0.8001; fv += 0.1) {
            double padX = CUBE.centerX(0) + HALF - PAD_TO_EDGE;
            double padZ = CUBE.centerZ(0) + fv * HALF;
            int ground = TERRAIN.surfaceHeight((int) padX, (int) padZ);
            double max = ground;
            for (double x = padX - 6; x <= CUBE.centerX(0) + HALF + 200.0; x += 4.0) {
                for (double dz = -3; dz <= 3; dz += 3) {
                    max = Math.max(max, TERRAIN.surfaceHeight((int) x, (int) (padZ + dz)));
                }
            }
            double cruise = Math.max(max + 25.0, ground + 30.0);
            if (cruise - PLANET.seaLevel() > exit - 15.0) {
                continue;
            }
            double cost = cruise - ground;
            if (cost < bestCost) {
                bestCost = cost;
                best = new Hop(padX, padZ, ground, cruise, max);
            }
        }
        if (best == null) {
            throw new IllegalStateException("nenhum percurso baixo o bastante na aresta 0/1");
        }
        hop = best;
        SpaceHorizons.LOGGER.info(TAG + "percurso escolhido: plataforma ({}, {}) chão {} cruzeiro y={} (ponto mais alto do caminho {}), altitude de saída {}",
                f(best.padX), f(best.padZ), best.padGround, f(best.cruiseY), f(best.pathMax), f(exit));
        return best;
    }

    static String teleportCommand() {
        Hop h = hop();
        return "spacehorizons goto cubetest " + (int) h.padX + " " + (int) h.padZ;
    }

    // ------------------------------------------------------------------------------------------------ servidor

    private static final int STAGE_IDLE = 0;
    private static final int STAGE_LIFTOFF = 1;
    private static final int STAGE_CRUISE = 2;
    private static final int STAGE_DONE = 3;

    /** Um tick do servidor durante o voo. */
    record Sample(long tick, double x, double y, double z, int face, boolean held, double[] bodyFixed, double[] axes, double sunUp, double effective,
            double pilotDistance, boolean pilotRiding, FlightMode mode) {
    }

    private static volatile int stage = STAGE_IDLE;
    private static boolean registered;
    private static final List<Sample> SAMPLES = new CopyOnWriteArrayList<>();
    private static final double[] HEADING = new double[3];
    private static int cruiseTicks;
    private static int afterCrossing;
    private static boolean liftoffSeen;
    private static long liftoffTick = -1;
    private static int heldMax;
    private static int heldNow;
    private static boolean destinationLoadedAtCrossing;
    private static volatile boolean finished;

    /** Monta o foguete na plataforma (o jogador senta) e arma o piloto de teste. Chamado depois do teleporte para a plataforma. */
    static void assemble(Minecraft mc) {
        Hop h = hop();
        FaceCrossing.reset();
        SAMPLES.clear();
        liftoffSeen = false;
        heldMax = 0;
        heldNow = 0;
        cruiseTicks = 0;
        afterCrossing = 0;
        finished = false;
        FlightDevtest.setBase(new BlockPos((int) h.padX, h.padGround + 3, (int) h.padZ));
        FlightDevtest.build(mc, 'B');
        if (!registered) {
            registered = true;
            NeoForge.EVENT_BUS.addListener(ServerTickEvent.Pre.class, e -> pre(e.getServer()));
            NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class, e -> post(e.getServer()));
        }
    }

    /** Solta o foguete: decolagem de verdade (acelerador cheio, na vertical) até a altura do cruzeiro. */
    static void go(Minecraft mc) {
        MinecraftServer server = mc.getSingleplayerServer();
        server.execute(() -> {
            stage = STAGE_LIFTOFF;
            SpaceHorizons.LOGGER.info(TAG + "PARTIDA: decolagem junto da aresta");
        });
    }

    static boolean finished() {
        return finished;
    }

    private static RocketEntity rocketOf(MinecraftServer server) {
        if (server.getPlayerList().getPlayers().isEmpty()) {
            return null;
        }
        return server.getPlayerList().getPlayers().get(0).getVehicle() instanceof RocketEntity r ? r : null;
    }

    private static void pre(MinecraftServer server) {
        int s = stage;
        if (s == STAGE_IDLE || s == STAGE_DONE) {
            return;
        }
        RocketEntity rocket = rocketOf(server);
        if (rocket == null) {
            return;
        }
        Hop h = hop();
        if (s == STAGE_LIFTOFF) {
            rocket.applyControl(new RocketControlPayload(0.0F, 0.0F, 0.0F, 1.0F, (byte) 0));
            if (rocket.flightMode() == FlightMode.FLIGHT && !liftoffSeen) {
                liftoffSeen = true;
                liftoffTick = rocket.level().getGameTime();
            }
            if (liftoffSeen && rocket.getY() >= h.cruiseY - 2.0) {
                startCruise(rocket);
                stage = STAGE_CRUISE;
            }
            return;
        }
        // cruzeiro: sem empuxo; o estado de voo volta à velocidade e ao rumo no corpo-fixo a cada tick
        rocket.applyControl(new RocketControlPayload(0.0F, 0.0F, 0.0F, 0.0F, (byte) 0));
        double[] basis = new double[9];
        SpaceFrame.localBasis(BODY, rocket.getX(), rocket.getZ(), basis);
        // o rumo segue tangente à esfera no ponto novo
        double up = HEADING[0] * basis[3] + HEADING[1] * basis[4] + HEADING[2] * basis[5];
        double hx = HEADING[0] - up * basis[3];
        double hy = HEADING[1] - up * basis[4];
        double hz = HEADING[2] - up * basis[5];
        double n = Math.sqrt(hx * hx + hy * hy + hz * hz);
        HEADING[0] = hx / n;
        HEADING[1] = hy / n;
        HEADING[2] = hz / n;
        double east = HEADING[0] * basis[0] + HEADING[1] * basis[1] + HEADING[2] * basis[2];
        double north = HEADING[0] * basis[6] + HEADING[1] * basis[7] + HEADING[2] * basis[8];
        Local local = new Local(rocket.getX(), h.cruiseY, rocket.getZ(), east * SPEED, 0.0, north * SPEED);
        // a atitude inercial fica a do primeiro tick do cruzeiro (o foguete não gira; o sol na câmera tem de ficar parado)
        rocket.flight().devtestSetBodyState(BODY, local, SpaceClock.ticks(rocket.level()), 1.0, cruiseTicks > 0);
        rocket.setFlightMode(FlightMode.FLIGHT);
        cruiseTicks++;
    }

    private static void startCruise(RocketEntity rocket) {
        double[] basis = new double[9];
        SpaceFrame.localBasis(BODY, rocket.getX(), rocket.getZ(), basis);
        HEADING[0] = basis[0];
        HEADING[1] = basis[1];
        HEADING[2] = basis[2];
        SpaceHorizons.LOGGER.info(TAG + "CRUZEIRO começa em ({}, {}, {}), face {}, a {} blocos da aresta", f(rocket.getX()), f(rocket.getY()), f(rocket.getZ()),
                CUBE.faceOf(rocket.getX(), rocket.getZ()), f(CUBE.edgeDistance(rocket.getX(), rocket.getZ())));
    }

    private static double[] axesInBody(RocketEntity rocket) {
        // os três eixos do foguete (no quadro local do MC: x leste, y cima, z norte) levados ao corpo-fixo: 9 números
        double[] out = new double[9];
        Quaternionf q = new Quaternionf(rocket.attitude());
        Vector3f v = new Vector3f();
        double[] body = new double[3];
        for (int i = 0; i < 3; i++) {
            v.set(i == 0 ? 1 : 0, i == 1 ? 1 : 0, i == 2 ? 1 : 0);
            q.transform(v);
            SpaceFrame.localToBody(BODY, rocket.getX(), rocket.getZ(), v.x, v.y, v.z, body);
            out[i * 3] = body[0];
            out[i * 3 + 1] = body[1];
            out[i * 3 + 2] = body[2];
        }
        return out;
    }

    private static void post(MinecraftServer server) {
        if (stage == STAGE_IDLE || stage == STAGE_DONE) {
            return;
        }
        RocketEntity rocket = rocketOf(server);
        if (rocket == null) {
            return;
        }
        ServerPlayer player = server.getPlayerList().getPlayers().get(0);
        double[] fixed = new double[3];
        SpaceFrame.toBodyFixed(BODY, rocket.getX(), rocket.getY(), rocket.getZ(), fixed);
        double clock = SpaceClock.ticks(rocket.level());
        double[] sun = new double[3];
        SunModel.localDirection(BODY, rocket.getX(), rocket.getZ(), clock, sun);
        double effective = SunModel.effectiveClock(BODY, rocket.getX(), rocket.getZ(), clock);
        boolean held = rocket.isHeld();
        heldNow = held ? heldNow + 1 : 0;
        heldMax = Math.max(heldMax, heldNow);
        SAMPLES.add(new Sample(rocket.level().getGameTime(), rocket.getX(), rocket.getY(), rocket.getZ(), CUBE.faceOf(rocket.getX(), rocket.getZ()), held, fixed,
                axesInBody(rocket), sun[1], effective, player.position().distanceTo(rocket.position()), player.getVehicle() == rocket,
                rocket.flightMode()));
        if (stage == STAGE_CRUISE && !FaceCrossing.rocketEvents().isEmpty()) {
            if (afterCrossing == 0) {
                var e = FaceCrossing.rocketEvents().get(0);
                destinationLoadedAtCrossing = rocket.level().getChunkSource().getChunkNow(((int) Math.floor(e.to().x)) >> 4, ((int) Math.floor(e.to().z)) >> 4) != null;
            }
            if (++afterCrossing > 60) {
                stage = STAGE_DONE;
                // o fim do voo: o piloto desce e o foguete some (a medida está nas amostras)
                player.stopRiding();
                rocket.discard();
                finished = true;
            }
        } else if (cruiseTicks > 900 && stage == STAGE_CRUISE) {
            stage = STAGE_DONE;
            player.stopRiding();
            rocket.discard();
            finished = true;
        }
    }

    // ------------------------------------------------------------------------------------------------ conferências do voo

    static void evaluate(Minecraft mc) {
        List<Sample> samples = new ArrayList<>(SAMPLES);
        List<FaceCrossing.RocketEvent> events = FaceCrossing.rocketEvents();
        check("decolagem_junto_da_aresta", liftoffSeen && !samples.isEmpty(), "decolou=" + liftoffSeen + " amostras=" + samples.size());
        check("cruzamento_do_foguete", events.size() == 1 && events.get(0).fromFace() == 0 && events.get(0).toFace() == 1,
                "travessias=" + events.size() + (events.isEmpty() ? "" : " " + events.get(0).fromFace() + " → " + events.get(0).toFace()));
        if (events.isEmpty() || samples.size() < 5) {
            return;
        }
        var event = events.get(0);
        int crossIndex = -1;
        for (int i = 1; i < samples.size(); i++) {
            if (samples.get(i).face() != samples.get(i - 1).face()) {
                crossIndex = i;
                break;
            }
        }
        check("troca_de_face_no_voo", crossIndex > 0, "índice da amostra=" + crossIndex);
        if (crossIndex <= 0) {
            return;
        }
        // 1) sem salto no espaço: o passo no corpo-fixo (o chão não anda neste referencial) de cada tick do cruzeiro vale no máximo 1 tick de velocidade
        double worstStep = 0;
        double crossStep = 0;
        double worstAxis = 0;
        double crossAxis = 0;
        double worstUp = 0;
        double crossUp = 0;
        double worstEffective = 0;
        double crossEffective = 0;
        for (int i = 1; i < samples.size(); i++) {
            Sample a = samples.get(i - 1);
            Sample b = samples.get(i);
            // só o cruzeiro em altura constante (a decolagem e a troca para o cruzeiro têm o passo e a atitude do empuxo)
            if (a.mode() != FlightMode.FLIGHT || b.mode() != FlightMode.FLIGHT || Math.abs(a.y() - hop().cruiseY) > 0.05 || Math.abs(b.y() - hop().cruiseY) > 0.05) {
                continue;
            }
            double step = Math.sqrt(sq(b.bodyFixed()[0] - a.bodyFixed()[0]) + sq(b.bodyFixed()[1] - a.bodyFixed()[1]) + sq(b.bodyFixed()[2] - a.bodyFixed()[2]));
            double axis = 0;
            for (int k = 0; k < 3; k++) {
                double dot = 0;
                for (int c = 0; c < 3; c++) {
                    dot += a.axes()[k * 3 + c] * b.axes()[k * 3 + c];
                }
                axis = Math.max(axis, Math.toDegrees(Math.acos(Math.max(-1.0, Math.min(1.0, dot)))));
            }
            double dUp = Math.abs(b.sunUp() - a.sunUp());
            double dEff = Math.abs(b.effective() - a.effective());
            if (i == crossIndex) {
                crossStep = step;
                crossAxis = axis;
                crossUp = dUp;
                crossEffective = dEff;
            }
            worstStep = Math.max(worstStep, step);
            worstAxis = Math.max(worstAxis, axis);
            worstUp = Math.max(worstUp, dUp);
            worstEffective = Math.max(worstEffective, dEff);
        }
        check("sem_salto_de_posicao_no_espaco", worstStep <= SPEED * 1.05 + 0.5,
                "maior passo do cruzeiro no corpo-fixo=" + f(worstStep) + " b/tick (limite " + f(SPEED * 1.05 + 0.5) + "); no tick do cruzamento=" + f(crossStep));
        check("orientacao_continua_no_corpo_fixo", worstAxis <= 0.5 && crossAxis <= 0.5,
                "maior giro de um tick=" + f(worstAxis) + " graus; no cruzamento=" + f(crossAxis) + " (limite 0,5)");
        double upLimit = 2.0 * SPEED / PLANET.radius() + 2.0e-3;
        check("sol_continuo_no_cruzamento", crossUp <= upLimit && crossEffective <= 10.0,
                "variação da altura do sol no cruzamento=" + f(crossUp) + " (maior do voo " + f(worstUp) + ", limite " + f(upLimit) + "); relógio efetivo da luz variou "
                        + f(crossEffective) + " ticks (maior " + f(worstEffective) + ", limite 10)");
        check("passageiro_junto", samples.stream().allMatch(Sample::pilotRiding) && samples.stream().mapToDouble(Sample::pilotDistance).max().orElse(99) < 6.0,
                "sempre montado=" + samples.stream().allMatch(Sample::pilotRiding) + " maior distância ao foguete=" + f(samples.stream().mapToDouble(Sample::pilotDistance).max().orElse(-1)));
        check("chunk_do_destino_pronto", destinationLoadedAtCrossing, "chunk de (" + f(event.to().x) + ", " + f(event.to().z) + ") carregado no tick do cruzamento");
        check("portao_de_chunks_nao_prende", heldMax <= 20, "máximo de ticks seguidos segurado=" + heldMax + " (limite 20)");
        double edgeBefore = Math.abs(event.from().x - (CUBE.centerX(0) + HALF));
        check("cruzou_na_aresta", edgeBefore < 20.0, "x antes do salto=" + f(event.from().x) + " (aresta em " + f(CUBE.centerX(0) + HALF) + ")");
    }

    // ------------------------------------------------------------------------------------------------ cliente: o céu do piloto

    private record SkySample(long tick, double[] sunInCamera, boolean valid) {
    }

    private static final List<SkySample> SKY = new CopyOnWriteArrayList<>();
    private static long skyTick;

    static void resetSky() {
        SKY.clear();
        skyTick = 0;
        crossingSeen = -1;
        shotBefore = false;
    }

    /**
     * Um tick do cliente: o sol do céu do planeta (o observador do ponto do foguete) nos eixos da câmera do piloto (a orientação do foguete).
     * O foguete segura a atitude inercial e o sol anda 0,015 grau por tick, então o sol parado na câmera é o esperado; um salto no tick do
     * cruzamento seria o céu e a atitude em quadros diferentes.
     */
    static boolean skyTick(Minecraft mc) {
        skyTick++;
        if (skyTick > 4_000) {
            SpaceHorizons.LOGGER.error(TAG + "tempo esgotado esperando o fim do voo");
            finished = true;
            return true;
        }
        shots(mc);
        if (!(mc.player != null && mc.player.getVehicle() instanceof RocketEntity rocket) || mc.level == null || SpaceDimension.is(mc.level)) {
            return finished;
        }
        double clock = com.spacehorizons.client.space.PilotSky.clock(SpaceSun.clock(mc.level));
        // a pose do quadro que o casco, a câmera e o céu do piloto usam (posição e atitude da MESMA linha do tempo, ver PilotSky)
        com.spacehorizons.ship.deck.DeckFrame frame = rocket.deckFrameAt(0.0F);
        SkyObserver observer = SkyObserver.forPlanet(BODY, clock, frame.cx(), frame.cy(), frame.cz());
        double[] sun = new double[3];
        observer.sun(sun);
        Quaternionf q = new Quaternionf(frame.attitude());
        q.invert();
        Vector3f v = new Vector3f((float) sun[0], (float) sun[1], (float) sun[2]);
        q.transform(v);
        SKY.add(new SkySample(skyTick, new double[] {v.x, v.y, v.z}, true));
        return finished;
    }

    private static long crossingSeen = -1;
    private static boolean shotBefore;

    /** Os prints do voo: perto da aresta (antes), no tick do cruzamento e 40 ticks depois. */
    private static void shots(Minecraft mc) {
        if (mc.player == null || !(mc.player.getVehicle() instanceof RocketEntity rocket)) {
            return;
        }
        if (FaceCrossing.rocketEvents().isEmpty()) {
            double edge = CUBE.centerX(0) + HALF;
            if (!shotBefore && rocket.getY() >= hop().cruiseY - 3.0 && edge - rocket.getX() < 30.0 && edge - rocket.getX() > 0.0) {
                shotBefore = true;
                grab(mc, "cubefly_1_antes");
            }
            return;
        }
        if (crossingSeen < 0) {
            crossingSeen = skyTick;
            grab(mc, "cubefly_2_cruzamento");
        } else if (skyTick == crossingSeen + 40) {
            grab(mc, "cubefly_3_depois");
        }
    }

    private static void grab(Minecraft mc, String name) {
        net.minecraft.client.Screenshot.grab(mc.gameDirectory, "autotest_" + name + ".png", mc.gameRenderer.mainRenderTarget(), 1,
                msg -> SpaceHorizons.LOGGER.info(TAG + "print salvo: {}", msg.getString()));
    }

    static void evaluateSky(Minecraft mc) {
        List<FaceCrossing.RocketEvent> events = FaceCrossing.rocketEvents();
        if (events.isEmpty() || SKY.size() < 10) {
            check("ceu_no_cruzamento", false, "sem travessia ou sem amostras do céu (amostras=" + SKY.size() + ")");
            return;
        }
        double pxPerRad = (mc.getWindow().getHeight() / 2.0) / Math.tan(Math.toRadians(mc.options.fov().get()) / 2.0);
        double scale = REFERENCE_HEIGHT / mc.getWindow().getHeight();
        List<SkySample> samples = new ArrayList<>(SKY);
        double[] steps = new double[samples.size()];
        double worst = 0;
        int worstAt = -1;
        for (int i = 1; i < samples.size(); i++) {
            double[] a = samples.get(i - 1).sunInCamera();
            double[] b = samples.get(i).sunInCamera();
            double dot = a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
            double angle = Math.acos(Math.max(-1.0, Math.min(1.0, dot / Math.sqrt((sq(a[0]) + sq(a[1]) + sq(a[2])) * (sq(b[0]) + sq(b[1]) + sq(b[2]))))));
            steps[i] = angle * pxPerRad * scale;
            if (steps[i] > worst) {
                worst = steps[i];
                worstAt = i;
            }
        }
        // o passo mediano é o andar normal do cruzeiro; o salto do cruzamento é o que passa dele
        double[] sorted = java.util.Arrays.copyOfRange(steps, 1, steps.length);
        java.util.Arrays.sort(sorted);
        double median = sorted[sorted.length / 2];
        check("ceu_no_cruzamento", worst - median <= SKY_LIMIT_PX,
                "maior passo do sol na câmera entre dois ticks=" + f(worst) + " px (amostra " + worstAt + "), mediana " + f(median) + " px; excesso " + f(worst - median)
                        + " px (limite " + f(SKY_LIMIT_PX) + " px em 1080 de altura); " + (samples.size() - 1) + " passos");
    }

    // ------------------------------------------------------------------------------------------------ cubetransfer

    /** Os 14 pontos: o centro de cada face e os 8 cantos (na face de menor índice), como (x, z) do plano. */
    static List<double[]> transferPoints() {
        List<double[]> out = new ArrayList<>();
        for (int face = 0; face < 6; face++) {
            out.add(new double[] {CUBE.centerX(face) + 0.123 * HALF, CUBE.centerZ(face) - 0.071 * HALF});
        }
        double[] plane = new double[3];
        for (int sx = -1; sx <= 1; sx += 2) {
            for (int sy = -1; sy <= 1; sy += 2) {
                for (int sz = -1; sz <= 1; sz += 2) {
                    double n = Math.sqrt(3.0);
                    CUBE.fromDirection(sx / n, sy / n, sz / n, plane);
                    out.add(new double[] {plane[1], plane[2]});
                }
            }
        }
        return out;
    }

    /** Chão → espaço → chão nos 14 pontos, na conta de verdade (a mesma do jogo): posição ±0,01 bloco, velocidade ±1e-6. */
    static void sweep(Minecraft mc) {
        double worstPosition = 0;
        double worstVelocity = 0;
        int n = 0;
        java.util.Random rng = new java.util.Random(7);
        for (double[] p : transferPoints()) {
            for (double clock : new double[] {0.0, 6_000.0, 98_765.0}) {
                double y = PLANET.seaLevel() + 40.0 + rng.nextDouble() * 80.0;
                double vx = rng.nextGaussian() * 2.0;
                double vy = rng.nextGaussian() * 2.0;
                double vz = rng.nextGaussian() * 2.0;
                BodyTransfer up = BodyTransfer.toSpace(BODY, clock, p[0], y, p[1], vx, vy, vz, 30f, 10f);
                BodyTransfer back = BodyTransfer.fromSpace(BODY, clock, up.x(), up.y(), up.z(), up.vx(), up.vy(), up.vz(), up.yRot(), up.xRot());
                worstPosition = Math.max(worstPosition, Math.abs(back.x() - p[0]) + Math.abs(back.y() - y) + Math.abs(back.z() - p[1]));
                worstVelocity = Math.max(worstVelocity, Math.abs(back.vx() - vx) + Math.abs(back.vy() - vy) + Math.abs(back.vz() - vz));
                n++;
            }
        }
        check("travessia_chao_espaco_6_faces_8_cantos_posicao", worstPosition <= 0.01, n + " casos, pior erro de posição=" + f(worstPosition) + " blocos (limite 0,01)");
        check("travessia_chao_espaco_6_faces_8_cantos_velocidade", worstVelocity <= 1.0e-6, n + " casos, pior erro de velocidade=" + String.format(Locale.ROOT, "%.2e", worstVelocity) + " (limite 1e-6)");
    }

    /** O corpo de teste está mesmo no sistema (o servidor foi iniciado com a propriedade) e a geometria é o cubo. */
    static void systemCheck(Minecraft mc) {
        check("corpo_de_teste_no_sistema", SolarSystem.BODIES.contains(BODY) && SolarSystem.bodyOf(PLANET).orElse(null) == BODY, "BODIES=" + SolarSystem.BODIES.size());
        check("geometria_cubo", CUBE != null && CUBE.faceCount() == 6, "faces=" + (CUBE == null ? 0 : CUBE.faceCount()));
    }

    /** A luz do chão dos dois lados de uma aresta (as 12 arestas × 3 posições): o relógio efetivo e o "cima" do sol local não saltam. */
    static void light(Minecraft mc) {
        double worstEffective = 0;
        double worstUp = 0;
        int crossings = 0;
        double[] a = new double[3];
        double[] b = new double[3];
        for (int face = 0; face < 6; face++) {
            for (int side = 0; side < 4; side++) {
                for (double t : new double[] {-0.9, 0.0, 0.9}) {
                    double u = side == 0 ? HALF + 1.0 : side == 1 ? -HALF - 1.0 : t * HALF;
                    double v = side == 2 ? HALF + 1.0 : side == 3 ? -HALF - 1.0 : t * HALF;
                    double x = CUBE.centerX(face) + u;
                    double z = CUBE.centerZ(face) + v;
                    var c = CUBE.crossing(x, z);
                    if (c == null) {
                        continue;
                    }
                    crossings++;
                    for (double clock : new double[] {1_000.0, 6_000.0, 13_500.0, 21_000.0}) {
                        SunModel.localDirection(SolarSystem.skyBodyOf(PLANET), x, z, clock, a);
                        SunModel.localDirection(SolarSystem.skyBodyOf(PLANET), c.x(), c.z(), clock, b);
                        worstUp = Math.max(worstUp, Math.abs(a[1] - b[1]));
                        double e0 = SunModel.effectiveClock(SolarSystem.skyBodyOf(PLANET), x, z, clock);
                        double e1 = SunModel.effectiveClock(SolarSystem.skyBodyOf(PLANET), c.x(), c.z(), clock);
                        double d = Math.abs(e1 - e0);
                        worstEffective = Math.max(worstEffective, Math.min(d, 24_000.0 - d));
                    }
                }
            }
        }
        check("luz_do_chao_continua_nas_arestas", crossings >= 40 && worstUp <= 2.0 / PLANET.radius() && worstEffective <= 10.0,
                crossings + " travessias, maior salto da altura do sol=" + String.format(Locale.ROOT, "%.5f", worstUp) + ", do relógio efetivo da luz=" + f(worstEffective) + " ticks (limite 10)");
    }

    /** O comando que leva ao ponto de cada travessia real: centro da face 0, polo norte (centro da face 4) e junto de um canto (a 30 blocos). */
    static String gotoCommand(int index) {
        double x;
        double z;
        if (index == 0) {
            x = 0.0;
            z = 0.0;
        } else if (index == 1) {
            x = CUBE.centerX(4);
            z = CUBE.centerZ(4);
        } else {
            double[] plane = new double[3];
            double n = Math.sqrt(3.0);
            CUBE.fromDirection(1 / n, 1 / n, 1 / n, plane);
            x = plane[1] - 30.0;
            z = plane[2] - 20.0;
        }
        return "spacehorizons goto cubetest " + (int) x + " " + (int) z;
    }

    /** Posição do jogador (servidor) antes da travessia por comando: guardada para conferir depois. */
    private static double[] before;
    private static double clockBefore;

    static void remember(Minecraft mc) {
        MinecraftServer server = mc.getSingleplayerServer();
        double[] r = new double[5];
        server.submit(() -> {
            ServerPlayer p = server.getPlayerList().getPlayers().get(0);
            r[0] = p.getX();
            r[1] = p.getY();
            r[2] = p.getZ();
            r[3] = SpaceClock.ticks(p.level());
            r[4] = SpaceDimension.is(p.level()) ? 1 : 0;
        }).join();
        before = new double[] {r[0], r[1], r[2]};
        clockBefore = r[3];
    }

    /**
     * O jogador chegou ao espaço no ponto do espaço que o chão de onde ele saiu tinha. Ele chega com a velocidade do espaço (a do chão do corpo, dezenas
     * de blocos por tick) e segue andando até a conferência, então a posição de chegada é recuada pela velocidade (de 0 a 40 ticks) e a distância,
     * medida no corpo-fixo no relógio da saída, é a menor entre os recuos.
     */
    static void checkSpaceArrival(Minecraft mc, String name) {
        MinecraftServer server = mc.getSingleplayerServer();
        double[] r = new double[8];
        server.submit(() -> {
            ServerPlayer p = server.getPlayerList().getPlayers().get(0);
            r[0] = p.getX();
            r[1] = p.getY();
            r[2] = p.getZ();
            r[3] = SpaceClock.ticks(p.level());
            r[4] = SpaceDimension.is(p.level()) ? 1 : 0;
            r[5] = p.getDeltaMovement().x;
            r[6] = p.getDeltaMovement().y;
            r[7] = p.getDeltaMovement().z;
        }).join();
        check("goto_space_" + name + "_chegou_ao_espaco", r[4] == 1.0, "na dimensão de espaço=" + (r[4] == 1.0));
        if (r[4] != 1.0 || before == null) {
            return;
        }
        double[] spaceOut = new double[3];
        SpaceFrame.toSpace(BODY, clockBefore, before[0], before[1], before[2], spaceOut);
        double[] a = new double[3];
        SpaceFrame.spaceToBodyFixed(BODY, clockBefore, spaceOut[0], spaceOut[1], spaceOut[2], a);
        double best = Double.MAX_VALUE;
        double bestBack = 0;
        for (double back = 0.0; back <= 40.0 + 1e-9; back += 0.02) {
            double[] arrival = new double[3];
            SpaceDimension.toSpace(r[0] - r[5] * back, r[1] - r[6] * back, r[2] - r[7] * back, arrival);
            double[] b = new double[3];
            SpaceFrame.spaceToBodyFixed(BODY, clockBefore, arrival[0], arrival[1], arrival[2], b);
            double d = Math.sqrt(sq(a[0] - b[0]) + sq(a[1] - b[1]) + sq(a[2] - b[2]));
            if (d < best) {
                best = d;
                bestBack = back;
            }
        }
        // limite 16 blocos, o das travessias por comando de Vênus e Mercúrio: o tick exato da troca não é conhecido e a velocidade do espaço decai (arrasto do jogador);
        // a exatidão (±0,01 bloco) é a da conta pura, medida em sweep()
        check("goto_space_" + name + "_mesmo_ponto", best <= 16.0, "distância no referencial do corpo=" + f(best) + " blocos recuando a chegada " + f(bestBack)
                + " ticks pela velocidade do espaço (" + f(r[5]) + ", " + f(r[6]) + ", " + f(r[7]) + ") b/t (limite 16); saída (" + f(before[0]) + ", " + f(before[1]) + ", "
                + f(before[2]) + ") posição no espaço (" + f(r[0]) + ", " + f(r[1]) + ", " + f(r[2]) + ")");
    }
}
