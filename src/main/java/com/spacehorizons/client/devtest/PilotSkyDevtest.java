package com.spacehorizons.client.devtest;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CopyOnWriteArrayList;

import org.joml.Quaternionf;

import com.spacehorizons.SpaceHorizons;
import com.spacehorizons.client.space.BodyClient;
import com.spacehorizons.rocket.RocketEntity;
import com.spacehorizons.space.InertialFrame;
import com.spacehorizons.space.SpaceDimension;

import net.minecraft.client.Minecraft;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Medida do tremor do céu ao pilotar o foguete no espaço (autoteste {@code pilotsky}; bug de 31/10/2026). O piloto sentado, em voo rápido no
 * espaço com o SAS em Stabilize, tem de ver as estrelas, a Terra e a Lua PARADAS em relação ao foguete (o SAS segura a atitude inercial; a
 * atitude no referencial da Terra gira com o relógio, e o céu gira com ele, então os dois se cancelam). O bug: o servidor integrado engasga e
 * recupera os ticks de uma vez, o relógio do mundo do cliente é corrigido para trás e para a frente e a atitude chega aos trancos, cada um num
 * tempo diferente, e o que devia estar parado tremia 2 a 3 pixels, com idas e voltas.
 *
 * <p>A medida é a do vídeo do usuário: por QUADRO (a ~30 por segundo), onde cai na tela uma estrela fixa no espaço (uma direção inercial, levada ao
 * referencial da Terra com o relógio do quadro, aos eixos da dimensão e à vista que o céu usou, {@link BodyClient#diagStageView}). O andar
 * esperado é nulo (ou contínuo, se o foguete girar); o que sobra de uma reta por trechos de 2 s é o tremor. Três séries separam a causa: a completa
 * (vista e relógio do quadro), só a vista (relógio do primeiro quadro) e só o relógio (vista do primeiro quadro).
 *
 * <p>Fases: a Terra (câmera contra o casco desenhado, com o foguete andando a 85 blocos por tick de verdade), o espaço sem carga, e o espaço com o
 * servidor engasgando de propósito ({@link #setServerStalls}), em 3ª e 1ª pessoa.
 *
 * <p>Critérios (pixels de uma janela de 1080 de altura; escalados pela altura real): tremor máximo {@value #LIMIT_MAX_PX} px, p99
 * {@value #LIMIT_P99_PX} px e passo entre quadros {@value #LIMIT_STEP_PX} px. O usuário mediu 2 a 3 px, e o foguete anda menos de 1 px por quadro na
 * tela: abaixo de 1 px o céu não passa o movimento do próprio foguete e ninguém vê tremor. O limite do passo é um pouco menor que o do máximo porque
 * o passo mede o salto de um quadro para o outro (o que o olho pega), e o p99 mais apertado separa um ruído constante de um tranco isolado. O piso
 * medido hoje na primeira pessoa e na terceira sem carga é de até ~0,5 px (a rotação da câmera do vanilla anda em degraus de ~0,5 px mesmo com os
 * ângulos de entrada contínuos, pendência registrada em {@code docs/PLANO_NAVES.md}); o bug pré-correção dava 5 a 8 px.
 */
final class PilotSkyDevtest {
    private static final String TAG = "[AUTOTEST] PILOTSKY ";
    static final double LIMIT_MAX_PX = 1.0;
    static final double LIMIT_P99_PX = 0.5;
    static final double LIMIT_STEP_PX = 0.8;
    /** Altura de referência da janela dos critérios (pixels). */
    private static final double REFERENCE_HEIGHT = 1080.0;
    /** Intervalo mínimo entre quadros medidos (30 quadros por segundo, como o vídeo). */
    private static final long FRAME_NANOS = 33_000_000L;
    /** Trecho (ticks do cliente) da reta do andar contínuo. */
    private static final double SEGMENT_TICKS = 40.0;

    private record Frame(double tick, double clock, double[] view, double m11, double height, double vanilla, double smooth, double tau, Quaternionf attitude, int flags, double[] camera, Quaternionf camRot, double camYaw) {
    }

    /** Engasgo do servidor (ms) e a cada quantos ticks ele vem; 0 = desligado. */
    private static volatile int stallMs;
    private static volatile int stallEvery = 60;
    private static int stallCounter;
    private static boolean stallInstalled;

    /**
     * Liga (ms &gt; 0) ou desliga (0) os engasgos do servidor integrado: a cada {@code everyTicks} ticks o servidor dorme {@code ms} milissegundos e depois
     * recupera os ticks atrasados de uma vez. É o que o jogo real faz sob carga (geração de terreno): os pacotes da atitude chegam
     * parados e depois em rajada, e o tempo do mundo do cliente é corrigido para trás e para a frente.
     */
    static void setServerStalls(int ms, int everyTicks) {
        stallMs = ms;
        stallEvery = Math.max(1, everyTicks);
        if (ms > 0 && !stallInstalled) {
            stallInstalled = true;
            NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class, e -> {
                int stall = stallMs;
                if (stall > 0 && ++stallCounter % stallEvery == 0) {
                    try {
                        Thread.sleep(stall);
                    } catch (InterruptedException ex) {
                        Thread.currentThread().interrupt();
                    }
                }
            });
        }
        SpaceHorizons.LOGGER.info(TAG + "servidor com engasgo de {} ms a cada {} ticks", ms, everyTicks);
    }

    private static final List<Frame> FRAMES = new CopyOnWriteArrayList<>();
    private static final List<double[]> SERVER = new CopyOnWriteArrayList<>();
    private static final List<double[]> CLIENT = new CopyOnWriteArrayList<>();
    private static volatile boolean active;
    private static boolean installed;
    private static long lastFrameNanos;
    private static long lastDiagFrames;
    private static Quaternionf prevServer;
    private static double prevClock;
    private static Quaternionf prevTarget;

    private PilotSkyDevtest() {
    }

    private static String f(double v) {
        return String.format(Locale.ROOT, "%.3f", v);
    }

    private static void check(String name, boolean ok, String detail) {
        ShipDevtest.check("PILOTSKY " + name, ok, detail);
    }

    private static final java.util.ArrayDeque<Double> CLOCKS = new java.util.ArrayDeque<>();
    private static int stableTicks;
    private static int stableWaited;

    /**
     * Espera a linha do tempo do foguete assentar: depois de uma travessia de dimensão o servidor passa dezenas de ticks atrasado (gera terreno) e o
     * cliente só liga a linha do tempo quando os pacotes voltam, corrigindo de uma vez o céu que estava desenhado pelo relógio do mundo; isso acontece
     * uma vez, na chegada, e não é o tremor de quem pilota. A medição só começa com a linha do tempo ligada, sem mistura por
     * {@value #STABLE_TICKS} ticks seguidos (ou depois de {@value #STABLE_PATIENCE} ticks, com aviso).
     */
    static boolean stable(Minecraft mc) {
        RocketEntity rocket = rocketOf(mc);
        double tick = rocket == null ? 0.0 : rocket.clientTickAt(0.0F);
        boolean ok = rocket != null && (NO_LINE || rocket.smoothSky(tick) != null) && !rocket.poseBlending(tick);
        // o servidor não pode estar recuperando ticks atrasados: o relógio do último pacote anda ~1 por tick do cliente (média de 20 ticks)
        double latest = rocket == null ? Double.NaN : rocket.latestPoseClock();
        CLOCKS.addLast(latest);
        if (CLOCKS.size() > 21) {
            CLOCKS.removeFirst();
        }
        if (CLOCKS.size() == 21) {
            double rate = (CLOCKS.getLast() - CLOCKS.getFirst()) / 20.0;
            ok &= stallMs > 0 || (rate > 0.9 && rate < 1.1);   // com engasgos de propósito o ritmo oscila de propósito
        } else {
            ok = false;
        }
        stableTicks = ok ? stableTicks + 1 : 0;
        if (stableTicks >= STABLE_TICKS) {
            stableTicks = 0;
            stableWaited = 0;
            CLOCKS.clear();
            return true;
        }
        if (++stableWaited > STABLE_PATIENCE) {
            SpaceHorizons.LOGGER.warn(TAG + "a linha do tempo do foguete não assentou em {} ticks; medindo assim mesmo", STABLE_PATIENCE);
            stableTicks = 0;
            stableWaited = 0;
            return true;
        }
        return false;
    }

    /** {@code SH_NOPILOTLINE=1}: a linha do tempo do piloto está desligada de propósito (medida de antes da correção); não há o que esperar dela. */
    private static final boolean NO_LINE = System.getenv("SH_NOPILOTLINE") != null;
    private static final int STABLE_TICKS = 40;
    private static final int STABLE_PATIENCE = 1_200;

    /** Liga a medição (limpa as amostras). */
    static void start(Minecraft mc) {
        lookAtStart = mc.player == null ? null : new float[] {mc.player.getYRot(), mc.player.getXRot()};
        FRAMES.clear();
        SERVER.clear();
        CLIENT.clear();
        prevServer = null;
        prevTarget = null;
        lastFrameNanos = 0L;
        lastDiagFrames = BodyClient.diagFrames();
        BodyClient.diagOn = true;
        install();
        SAMPLES.clear();
        RocketEntity.sampleProbe = row -> {
            if (active) {
                SAMPLES.add(row);
            }
        };
        active = true;
    }

    /** As amostras que chegaram à linha do tempo na janela: tick, chegada, atitude e relógio. */
    private static final List<Object[]> SAMPLES = new CopyOnWriteArrayList<>();

    /** O que chegou à linha do tempo: o avanço da atitude de uma amostra à seguinte contra o esperado pelo tick (a atitude de cada amostra é a do tick dela?). */
    private static String sampleReport() {
        List<Object[]> rows = new ArrayList<>(SAMPLES);
        if (rows.size() < 3) {
            return "sem amostras";
        }
        double perTick = 0.0;
        int pairs = 0;
        for (int i = 1; i < rows.size(); i++) {
            int ds = (Integer) rows.get(i)[0] - (Integer) rows.get(i - 1)[0];
            if (ds > 0) {
                perTick += angleDegrees((Quaternionf) rows.get(i - 1)[2], (Quaternionf) rows.get(i)[2]) / ds;
                pairs++;
            }
        }
        perTick /= Math.max(1, pairs);
        int gaps = 0;
        int stale = 0;
        StringBuilder sb = new StringBuilder();
        for (int i = 1; i < rows.size(); i++) {
            int ds = (Integer) rows.get(i)[0] - (Integer) rows.get(i - 1)[0];
            double ang = angleDegrees((Quaternionf) rows.get(i - 1)[2], (Quaternionf) rows.get(i)[2]);
            if (ds != 1) {
                gaps++;
            }
            if (Math.abs(ang - perTick * ds) > 0.5 * perTick) {
                stale++;
                if (stale <= 6) {
                    sb.append(" [stamp ").append(rows.get(i)[0]).append(": +").append(ds).append(" ticks, atitude +").append(f(ang)).append(" graus (esperado ").append(f(perTick * ds)).append(")]");
                }
            }
        }
        return rows.size() + " amostras, " + gaps + " saltos de tick, " + stale + " com avanço de atitude diferente do esperado:" + sb;
    }

    private static void install() {
        if (!installed) {
            installed = true;
            NeoForge.EVENT_BUS.addListener(RenderFrameEvent.Post.class, e -> onFrame(Minecraft.getInstance()));
            NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, e -> onClientTick(Minecraft.getInstance()));
            NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class, e -> onServerTick(e.getServer()));
            NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST, net.neoforged.neoforge.client.event.ViewportEvent.ComputeCameraAngles.class,
                    e -> onCameraAngles(e));
        }
    }

    /** Diagnóstico: o que a câmera recebeu e o que ficou depois de todos os ouvintes (a última chamada do quadro vale). */
    private static volatile double[] lastCamera;
    private static int eventCount;

    private static void onCameraAngles(net.neoforged.neoforge.client.event.ViewportEvent.ComputeCameraAngles e) {
        RocketEntity rocket = rocketOf(Minecraft.getInstance());
        if (rocket == null) {
            return;
        }
        Quaternionf att = new Quaternionf();
        rocket.orientation((float) e.getPartialTick(), att);
        eventCount++;
        lastCamera = new double[] {e.getYaw(), e.getPitch(), e.getRoll(), att.x, att.y, att.z, att.w, e.getPartialTick(), eventCount, e.getCamera() == Minecraft.getInstance().gameRenderer.mainCamera() ? 1 : 0};
    }

    /** Distância (blocos) da câmera ao centro do casco desenhado, por quadro. */
    private static final List<Double> HULL = new CopyOnWriteArrayList<>();
    private static volatile boolean hullActive;
    /** Quanto a distância câmera-casco pode variar num voo (blocos): ela é constante (o assento e o recuo giram com o casco). */
    static final double LIMIT_HULL_BLOCKS = 0.1;

    /** Liga a medição da câmera contra o casco desenhado (o foguete anda a ~85 blocos por tick na Terra). */
    static void startHull() {
        HULL.clear();
        install();
        hullActive = true;
    }

    /**
     * Fim da medição da câmera contra o casco: a distância entre a câmera e o centro do casco desenhado tem de ser a mesma em todos os quadros. Com o
     * casco numa linha do tempo e a câmera noutra, a 85 blocos por tick a diferença são dezenas de blocos e o foguete anda na tela.
     */
    static void evaluateHull(String label) {
        hullActive = false;
        List<Double> d = new ArrayList<>(HULL);
        check(label + ": quadros suficientes", d.size() > 100, d.size() + " quadros");
        if (d.size() <= 100) {
            return;
        }
        double min = d.stream().mapToDouble(Double::doubleValue).min().orElse(0.0);
        double max = d.stream().mapToDouble(Double::doubleValue).max().orElse(0.0);
        SpaceHorizons.LOGGER.info(TAG + "{}: distância da câmera ao centro do casco desenhado: mín {} máx {} blocos", label, f(min), f(max));
        check(label + ": câmera e casco na mesma pose", max - min <= LIMIT_HULL_BLOCKS, "variação " + f(max - min) + " blocos (limite " + f(LIMIT_HULL_BLOCKS) + ")");
    }

    private static RocketEntity rocketOf(Minecraft mc) {
        return mc.player != null && mc.player.getVehicle() instanceof RocketEntity r ? r : null;
    }

    private static void onFrame(Minecraft mc) {
        if (hullActive && mc.level != null && mc.player != null && rocketOf(mc) != null) {
            RocketEntity rocket = rocketOf(mc);
            float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
            var frame = rocket.deckFrameAt(partial);
            var cam = mc.gameRenderer.mainCamera().position();
            HULL.add(Math.sqrt((cam.x - frame.cx()) * (cam.x - frame.cx()) + (cam.y - frame.cy()) * (cam.y - frame.cy()) + (cam.z - frame.cz()) * (cam.z - frame.cz())));
        }
        if (!active || mc.level == null || mc.player == null) {
            return;
        }
        long frames = BodyClient.diagFrames();
        double[] view = BodyClient.diagStageView();
        RocketEntity rocket = rocketOf(mc);
        long now = System.nanoTime();
        if (frames == lastDiagFrames || view == null || rocket == null || now - lastFrameNanos < FRAME_NANOS) {
            return;
        }
        lastDiagFrames = frames;
        lastFrameNanos = now;
        float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        FRAMES.add(new Frame(rocket.clientTickAt(partial), BodyClient.diagClock(), view.clone(), BodyClient.diagM11(), mc.getWindow().getScreenHeight(),
                com.spacehorizons.client.space.PilotSky.diagVanilla, com.spacehorizons.client.space.PilotSky.diagSmooth, rocket.smoothServerTimeAt(rocket.clientTickAt(partial)), orientationOf(rocket, partial),
                (rocket.smoothStarved(rocket.clientTickAt(partial)) ? 1 : 0) | (rocket.poseBlending(rocket.clientTickAt(partial)) ? 2 : 0),
                lastCamera == null ? new double[10] : lastCamera.clone(), new Quaternionf(mc.gameRenderer.mainCamera().rotation()), mc.gameRenderer.mainCamera().yRot()));
    }

    /** O ângulo (graus) entre duas atitudes, estável para rotações minúsculas (o w de um float perde a rotação de menos de ~0,04 grau). */
    private static double angleDegrees(Quaternionf a, Quaternionf b) {
        org.joml.Quaterniond d = new org.joml.Quaterniond(a.x, a.y, a.z, a.w).normalize().conjugate().mul(new org.joml.Quaterniond(b.x, b.y, b.z, b.w).normalize());
        return Math.toDegrees(2.0 * Math.atan2(Math.sqrt(d.x * d.x + d.y * d.y + d.z * d.z), Math.abs(d.w)));
    }

    private static Quaternionf orientationOf(RocketEntity rocket, float partial) {
        Quaternionf q = new Quaternionf();
        rocket.orientation(partial, q);
        return q;
    }

    /** Ângulo (graus) da rotação entre duas vistas 3x3 em ordem de linhas. */
    private static double viewAngleDegrees(double[] a, double[] b) {
        double trace = 0.0;
        for (int i = 0; i < 3; i++) {
            for (int j = 0; j < 3; j++) {
                trace += a[j * 3 + i] * b[j * 3 + i];   // tr(Aᵀ·B)
            }
        }
        return Math.toDegrees(Math.acos(Math.max(-1.0, Math.min(1.0, (trace - 1.0) / 2.0))));
    }

    /** Por tick do cliente: quanto a atitude sincronizada andou desde o tick anterior (graus). */
    private static void onClientTick(Minecraft mc) {
        RocketEntity rocket = rocketOf(mc);
        if (!active || rocket == null) {
            return;
        }
        Quaternionf target = new Quaternionf(rocket.attitude());
        if (prevTarget != null) {
            CLIENT.add(new double[] {angleDegrees(prevTarget, target)});
        }
        prevTarget = target;
    }

    /** Por tick do servidor: quanto a atitude do servidor andou desde o tick anterior (graus). */
    private static void onServerTick(MinecraftServer server) {
        if (!active || server.getPlayerList().getPlayers().isEmpty()) {
            return;
        }
        ServerPlayer player = server.getPlayerList().getPlayers().get(0);
        if (!(player.getVehicle() instanceof RocketEntity rocket)) {
            return;
        }
        Quaternionf q = new Quaternionf(rocket.attitude());
        double clock = com.spacehorizons.space.SpaceClock.ticks(player.level());
        if (prevServer != null) {
            SERVER.add(new double[] {angleDegrees(prevServer, q), clock - prevClock, player.level().getGameTime(), rocket.flight().poseClock()});
        }
        prevClock = clock;
        prevServer = q;
    }

    /** Onde uma direção E (eixos do mundo, no relógio {@code clock}) cai na tela com a vista {@code m}: pixels (x, y) a partir do centro. */
    private static double[] project(double[] m, double[] dir, double m11, double height) {
        double vx = m[0] * dir[0] + m[1] * dir[1] + m[2] * dir[2];
        double vy = m[3] * dir[0] + m[4] * dir[1] + m[5] * dir[2];
        double vz = m[6] * dir[0] + m[7] * dir[1] + m[8] * dir[2];
        double scale = m11 * height / 2.0;
        return new double[] {vx / -vz * scale, vy / -vz * scale};
    }

    /** A estrela fixa: a direção inercial que, no primeiro quadro, cai {@code offX}, {@code offY} (em tangente) do centro da tela. */
    private static double[] starInertial(Frame first, double offX, double offY) {
        double[] m = first.view();
        double[] v = {offX, offY, -1.0};
        double len = Math.sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]);
        double[] local = new double[3];
        for (int j = 0; j < 3; j++) {
            local[j] = (m[j] * v[0] + m[3 + j] * v[1] + m[6 + j] * v[2]) / len;   // Mᵀ·v: da vista aos eixos da dimensão
        }
        double[] space = new double[3];
        for (int i = 0; i < 3; i++) {
            space[i] = SpaceDimension.LOCAL_TO_SPACE[i * 3] * local[0] + SpaceDimension.LOCAL_TO_SPACE[i * 3 + 1] * local[1]
                    + SpaceDimension.LOCAL_TO_SPACE[i * 3 + 2] * local[2];   // espaço = M · local
        }
        double[] inertial = new double[3];
        InertialFrame.toInertial(first.clock(), space[0], space[1], space[2], inertial);
        return inertial;
    }

    /** Posição na tela da estrela, com a vista do quadro {@code viewFrame} e o relógio do quadro {@code clockFrame}. */
    private static double[] starAt(double[] inertial, Frame viewFrame, Frame clockFrame) {
        double[] space = new double[3];
        InertialFrame.toEarthFixed(clockFrame.clock(), inertial[0], inertial[1], inertial[2], space);
        // dos eixos do espaço (E) aos da dimensão (o céu é desenhado neles): local = Mᵀ · espaço
        double[] l = SpaceDimension.LOCAL_TO_SPACE;
        double[] local = {l[0] * space[0] + l[3] * space[1] + l[6] * space[2], l[1] * space[0] + l[4] * space[1] + l[7] * space[2],
                l[2] * space[0] + l[5] * space[1] + l[8] * space[2]};
        return project(viewFrame.view(), local, viewFrame.m11(), viewFrame.height());
    }

    /** Resultado de uma série: tremor (resíduo da reta por trechos), maior, p99 e passos para trás (px, na altura de referência). */
    private record Series(double max, double p99, double back, double drift) {
    }

    /** Analisa uma série de posições (x, y) no tempo {@code t}: o resíduo é medido por trechos de {@link #SEGMENT_TICKS}. */
    private static Series analyse(double[] t, double[] x, double[] y, double heightScale) {
        int n = t.length;
        double[] rx = new double[n];
        double[] ry = new double[n];
        int i = 0;
        while (i < n) {
            int j = i;
            while (j < n && t[j] - t[i] < SEGMENT_TICKS) {
                j++;
            }
            fit(t, x, rx, i, j);
            fit(t, y, ry, i, j);
            i = j;
        }
        double[] mag = new double[n];
        double max = 0.0;
        for (int k = 0; k < n; k++) {
            mag[k] = Math.hypot(rx[k], ry[k]) * heightScale;
            max = Math.max(max, mag[k]);
        }
        double[] sorted = mag.clone();
        Arrays.sort(sorted);
        double p99 = n == 0 ? 0.0 : sorted[Math.min(n - 1, (int) Math.floor(0.99 * n))];
        // passo para trás: o passo da série de resíduos contra o sentido do andar do trecho (a reta ajustada sobe no sentido do andar)
        double back = 0.0;
        for (int k = 1; k < n; k++) {
            double dx = (rx[k] - rx[k - 1]) * heightScale;
            double dy = (ry[k] - ry[k - 1]) * heightScale;
            back = Math.max(back, Math.hypot(dx, dy));
        }
        double drift = n < 2 ? 0.0 : Math.hypot(x[n - 1] - x[0], y[n - 1] - y[0]) / Math.max(1.0, t[n - 1] - t[0]) * heightScale;
        return new Series(max, p99, back, drift);
    }

    /** Resíduo de uma reta de mínimos quadrados sobre {@code [from, to)}. */
    private static void fit(double[] t, double[] v, double[] residual, int from, int to) {
        int n = to - from;
        if (n < 3) {
            return;
        }
        double mt = 0.0;
        double mv = 0.0;
        for (int k = from; k < to; k++) {
            mt += t[k];
            mv += v[k];
        }
        mt /= n;
        mv /= n;
        double num = 0.0;
        double den = 0.0;
        for (int k = from; k < to; k++) {
            num += (t[k] - mt) * (v[k] - mv);
            den += (t[k] - mt) * (t[k] - mt);
        }
        double slope = den == 0.0 ? 0.0 : num / den;
        for (int k = from; k < to; k++) {
            residual[k] = v[k] - (mv + slope * (t[k] - mt));
        }
    }

    /** Os passos da atitude do servidor que passam de 3 vezes a média (tick, passo em graus, avanço do relógio): a prova de uma atitude irregular no servidor. */
    private static String outliers(List<double[]> rows) {
        double mean = rows.stream().mapToDouble(r -> r[0]).average().orElse(0.0);
        StringBuilder sb = new StringBuilder();
        int shown = 0;
        int total = 0;
        for (double[] r : rows) {
            if (r[0] > 3.0 * mean) {
                total++;
                if (shown++ < 6) {
                    sb.append(" [tick ").append((long) r[2]).append(": ").append(f(r[0])).append(" graus, relógio +").append(f(r[1])).append(']');
                }
            }
        }
        return total + " passos acima de 3x a média:" + sb;
    }

    private static String stats(List<double[]> rows) {
        if (rows.isEmpty()) {
            return "sem amostras";
        }
        double[] v = rows.stream().mapToDouble(r -> r[0]).sorted().toArray();
        double mean = Arrays.stream(v).average().orElse(0.0);
        return "n=" + v.length + " média " + f(mean) + " mín " + f(v[0]) + " máx " + f(v[v.length - 1]) + " graus por tick";
    }

    /** O olhar livre do jogador (yaw, pitch) no começo da medição: se mudar, a vista girou por causa do olhar, não do foguete. */
    private static float @org.jspecify.annotations.Nullable [] lookAtStart;

    /** Fim da medição de uma câmera ({@code label}: "1p" ou "3p"): analisa, registra e confere. */
    static void evaluate(Minecraft mc, String label) {
        active = false;
        if (lookAtStart != null && mc.player != null) {
            SpaceHorizons.LOGGER.info(TAG + "{}: olhar livre do jogador: yaw {} -> {}, pitch {} -> {}", label, f(lookAtStart[0]), f(mc.player.getYRot()), f(lookAtStart[1]), f(mc.player.getXRot()));
        }
        List<Frame> frames = new ArrayList<>(FRAMES);
        int n = frames.size();
        SpaceHorizons.LOGGER.info(TAG + "{}: {} quadros medidos a ~30/s; atitude do servidor: {}; atitude recebida pelo cliente: {}", label, n, stats(SERVER), stats(CLIENT));
        SpaceHorizons.LOGGER.info(TAG + "{}: servidor, {}", label, outliers(new ArrayList<>(SERVER)));
        SpaceHorizons.LOGGER.info(TAG + "{}: amostras da linha do tempo, {}", label, sampleReport());
        Frame f0 = frames.get(0);
        Frame fn = frames.get(n - 1);
        SpaceHorizons.LOGGER.info(TAG + "{}: rotação do primeiro ao último quadro: atitude desenhada {} graus, vista da câmera {} graus, giro da Terra pelo relógio {} graus (em {} ticks)", label,
                f(angleDegrees(f0.attitude(), fn.attitude())), f(viewAngleDegrees(f0.view(), fn.view())),
                f(Math.toDegrees(InertialFrame.angle(fn.clock()) - InertialFrame.angle(f0.clock()))), f(fn.tick() - f0.tick()));
        check(label + ": quadros suficientes", n > 300, n + " quadros medidos");
        if (n < 300) {
            return;
        }
        double[] t = new double[n];
        double[][] offsets = {{0.0, 0.0}, {0.6, 0.4}};
        Frame first = frames.get(0);
        double heightScale = REFERENCE_HEIGHT / first.height();
        // a escala de pixels já vem em pixels da janela real: ela é levada à janela de referência
        for (int k = 0; k < n; k++) {
            t[k] = frames.get(k).tick();
        }
        Series worst = new Series(0, 0, 0, 0);
        Series worstView = new Series(0, 0, 0, 0);
        Series worstClock = new Series(0, 0, 0, 0);
        StringBuilder csv = new StringBuilder("tick,clock,x_full,y_full,x_view,y_view,x_clock,y_clock,vanilla,smooth,tau,flags,yaw,pitch,roll,qx,qy,qz,qw,evpartial,evcount,evmain,x_cam,y_cam,camyaw\n");
        for (int s = 0; s < offsets.length; s++) {
            double[] star = starInertial(first, offsets[s][0], offsets[s][1]);
            double[][] full = new double[2][n];
            double[][] viewOnly = new double[2][n];
            double[][] clockOnly = new double[2][n];
            for (int k = 0; k < n; k++) {
                Frame fr = frames.get(k);
                double[] a = starAt(star, fr, fr);
                double[] b = starAt(star, fr, first);
                double[] c = starAt(star, first, fr);
                full[0][k] = a[0];
                full[1][k] = a[1];
                viewOnly[0][k] = b[0];
                viewOnly[1][k] = b[1];
                clockOnly[0][k] = c[0];
                clockOnly[1][k] = c[1];
                if (s == 0) {
                    csv.append(f(t[k])).append(',').append(f(fr.clock())).append(',').append(f(a[0])).append(',').append(f(a[1])).append(',').append(f(b[0]))
                            .append(',').append(f(b[1])).append(',').append(f(c[0])).append(',').append(f(c[1])).append(',').append(f(fr.vanilla())).append(',').append(f(fr.smooth()))
                            .append(',').append(f(fr.tau())).append(',').append(fr.flags());
                    for (double v : fr.camera()) {
                        csv.append(',').append(v);
                    }
                    // a mesma estrela vista pela rotação da câmera do vanilla (mainCamera().rotation()), para separar a câmera da vista do estágio
                    Quaternionf c0 = first.camRot();
                    Quaternionf ck = fr.camRot();
                    org.joml.Vector3f d0 = c0.transform(new org.joml.Vector3f(0, 0, -1));
                    org.joml.Vector3f vk = new Quaternionf(ck).invert().transform(d0);
                    double scale = fr.m11() * fr.height() / 2.0 * heightScale;
                    csv.append(',').append(vk.x / -vk.z * scale).append(',').append(vk.y / -vk.z * scale).append(',').append(fr.camYaw());
                    csv.append('\n');
                }
            }
            Series sf = analyse(t, full[0], full[1], heightScale);
            Series sv = analyse(t, viewOnly[0], viewOnly[1], heightScale);
            Series sc = analyse(t, clockOnly[0], clockOnly[1], heightScale);
            if (sf.max() > worst.max()) {
                worst = sf;
            }
            if (sv.max() > worstView.max()) {
                worstView = sv;
            }
            if (sc.max() > worstClock.max()) {
                worstClock = sc;
            }
        }
        SpaceHorizons.LOGGER.info(TAG + "{}: andar do céu {} px por tick; tremor (px em {}): completo máx {} p99 {} passo {} | só a vista (atitude) máx {} p99 {} | só o relógio máx {} p99 {}",
                label, f(worst.drift()), (int) REFERENCE_HEIGHT, f(worst.max()), f(worst.p99()), f(worst.back()), f(worstView.max()), f(worstView.p99()),
                f(worstClock.max()), f(worstClock.p99()));
        try {
            Path file = mc.gameDirectory.toPath().resolve("pilotsky_" + label + ".csv");
            Files.writeString(file, csv.toString(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            SpaceHorizons.LOGGER.warn(TAG + "não consegui gravar o CSV", e);
        }
        check(label + ": tremor máximo do céu", worst.max() <= LIMIT_MAX_PX, f(worst.max()) + " px (limite " + f(LIMIT_MAX_PX) + ")");
        check(label + ": tremor p99 do céu", worst.p99() <= LIMIT_P99_PX, f(worst.p99()) + " px (limite " + f(LIMIT_P99_PX) + ")");
        check(label + ": sem trancos nem idas e voltas entre quadros", worst.back() <= LIMIT_STEP_PX, "maior passo de tremor entre quadros " + f(worst.back()) + " px (limite "
                + f(LIMIT_STEP_PX) + ")");
    }
}
