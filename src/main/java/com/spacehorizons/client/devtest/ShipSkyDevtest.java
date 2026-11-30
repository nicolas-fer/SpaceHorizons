package com.spacehorizons.client.devtest;

import org.joml.Matrix3d;
import org.joml.Matrix4fc;
import org.joml.Quaterniond;
import org.joml.Vector3d;

import com.spacehorizons.SpaceHorizons;
import com.spacehorizons.client.FrameBob;
import com.spacehorizons.client.space.BodyClient;
import com.spacehorizons.client.space.SkyObserver;
import com.spacehorizons.client.space.SpaceSun;
import com.spacehorizons.space.SolarSystem;

import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;

/**
 * Medida do céu dentro da nave no estaleiro (autoteste {@code -PshOnly=shipsky3p}, bug do disco da Terra "colado" na cabeça): compara, quadro a
 * quadro, a posição do disco da Terra DESENHADA (NDC, do {@code BodyRenderer}) com a esperada pelo olhar real da câmera (a rotação que o vanilla
 * usou no quadro) e pela direção da Terra no referencial da nave. Mede em 1ª e 3ª pessoa, girando yaw e andando 4 blocos.
 */
final class ShipSkyDevtest {
    private static final String TAG = "[AUTOTEST] SKY ";
    /** Erro máximo entre o disco desenhado e o esperado, em pixels. */
    static final double LIMIT_PIXELS = 3.0;
    /** Desvio máximo entre as camadas do céu (corpos x estrelas/halo), em graus: andar 5 blocos não pode mover uma sobre a outra. */
    static final double LAYER_LIMIT_DEGREES = 0.01;

    private static int walkTicks;
    private static double[] walkStart;
    private static double walkMaxDiff;
    private static boolean[] walkKeys;

    private ShipSkyDevtest() {
    }

    /**
     * Chuva forçada no estaleiro (defeito de 30/10/2026: riscos de chuva no céu da nave em órbita). O servidor só manda o clima a quem está no
     * overworld, então o teste força o nível bruto no cliente e exige que o nível que o renderizador lê ({@code level.getRainLevel}, cortado por
     * {@code WeatherLevelMixin}) e o trovão sejam 0, com um print do quadro. Roda no fim do trecho (não perturba as medidas do halo).
     */
    private static void rainCheck(Minecraft mc) {
        mc.player.connection.sendCommand("weather rain 1000000");
        mc.level.setRainLevel(1.0F);
        mc.level.setThunderLevel(1.0F);
        float raw = mc.level.rainLevel;
        float drawn = mc.level.getRainLevel(1.0F);
        float thunder = mc.level.getThunderLevel(1.0F);
        SpaceHorizons.LOGGER.info(TAG + "chuva forçada: nível bruto {}, nível lido pelo renderizador {}, trovão {}", f(raw), f(drawn), f(thunder));
        net.minecraft.client.Screenshot.grab(mc.gameDirectory, "autotest_sky_chuva_estaleiro.png", mc.gameRenderer.mainRenderTarget(), 1, msg -> { });
        check("sem chuva no estaleiro com /weather rain", raw > 0.0F && drawn == 0.0F && thunder == 0.0F,
                "nível bruto " + f(raw) + ", desenhado " + f(drawn) + ", trovão " + f(thunder) + " (esperado bruto > 0 e o resto 0)");
        mc.level.setRainLevel(0.0F);
        mc.level.setThunderLevel(0.0F);
    }

    private static void check(String name, boolean ok, String detail) {
        ShipDevtest.check("SKY " + name, ok, detail);
    }

    private static String f(double v) {
        return String.format(java.util.Locale.ROOT, "%.4f", v);
    }

    /** Direção da Terra nos eixos locais da nave (a mesma do céu desenhado), vista do observador do quadro. */
    static Vec3 earthLocal(Minecraft mc) {
        return earthLocal(mc, SpaceSun.clock(mc.level));
    }

    /** O mesmo, no instante do relógio dado (o do quadro desenhado, para medir o disco sem a deriva da órbita entre o tick e o quadro). */
    static Vec3 earthLocal(Minecraft mc, double clock) {
        SkyObserver observer = SkyObserver.of(mc.level, mc.player.getX(), mc.player.getY(), mc.player.getZ(), clock).orElseThrow();
        var a = observer.apparent(SolarSystem.EARTH);
        return new Vec3(a.x(), a.y(), a.z());
    }

    /** Põe o olhar do jogador em cima da Terra, com {@code offsetYaw} graus de desvio no yaw. */
    static void aimAtEarth(Minecraft mc, float offsetYaw) {
        Vec3 d = earthLocal(mc).normalize();
        mc.player.setYRot(ShipDevtest.yawOf(d) + offsetYaw);
        mc.player.setXRot(ShipDevtest.pitchOf(d));
    }

    /** Liga o diagnóstico do céu no cliente (guarda as vistas de cada quadro). */
    static void enable() {
        BodyClient.diagOn = true;
    }

    /** Maior diferença entre elementos de duas matrizes 3x3 (em ordem de linhas), em radianos: mede o desvio angular entre as duas vistas. */
    private static double viewDiff(double[] a, double[] b) {
        double max = 0.0;
        for (int i = 0; i < 9; i++) {
            max = Math.max(max, Math.abs(a[i] - b[i]));
        }
        return max;
    }

    /** Desvio, em graus, entre a vista dos corpos (Terra, Lua) e a do estágio do vanilla (estrelas, halo da atmosfera) neste quadro. */
    static double layerDiffDegrees() {
        double[] body = BodyClient.diagView();
        double[] stage = BodyClient.diagStageView();
        if (body == null || stage == null) {
            return Double.NaN;
        }
        return Math.toDegrees(viewDiff(body, stage));
    }

    private static long drawBaseFrames;

    static void markDrawBase() {
        drawBaseFrames = BodyClient.diagFrames();
    }

    static boolean diagReady() {
        return BodyClient.diagEarthNdc() != null
            && BodyClient.diagView() != null
            && BodyClient.diagStageView() != null;
    }

    static boolean diagReadyAfterDraw(long minNewFrames) {
        return BodyClient.diagFrames() - drawBaseFrames >= minNewFrames && diagReady();
    }

    /** Uma medida: disco desenhado contra o esperado pela vista do estágio (a que o vanilla usa no céu e no terreno). */
    static void measure(Minecraft mc, String label) {
        double[] ndc = BodyClient.diagEarthNdc();
        double[] view = BodyClient.diagView();
        double[] stage = BodyClient.diagStageView();
        if (ndc == null || view == null || stage == null) {
            check(label + ": Terra desenhada", false, "não foi desenhada neste quadro");
            return;
        }
        double layerDiff = layerDiffDegrees();
        Vec3 l = earthLocal(mc, BodyClient.diagClock());
        // a direção da Terra nos eixos da vista do estágio
        double cx = stage[0] * l.x + stage[1] * l.y + stage[2] * l.z;
        double cy = stage[3] * l.x + stage[4] * l.y + stage[5] * l.z;
        double cz = stage[6] * l.x + stage[7] * l.y + stage[8] * l.z;
        // o balanço de passos e o tranco do dano entram na projeção do vanilla (FrameBob): a esperada leva a mesma matriz
        org.joml.Vector3f v = FrameBob.matrix().transformDirection((float) cx, (float) cy, (float) cz, new org.joml.Vector3f());
        cx = v.x;
        cy = v.y;
        cz = v.z;
        double expX = cx / -cz * BodyClient.diagM00();
        double expY = cy / -cz * BodyClient.diagM11();
        double halfH = mc.getWindow().getScreenHeight() / 2.0;
        double errPx = Math.hypot(ndc[0] - expX, ndc[1] - expY) * halfH;
        SpaceHorizons.LOGGER.info(TAG + "{}: jogador yaw {} pitch {} | pos ({}, {}, {}) | Terra desenhada NDC ({}, {}), esperada ({}, {}), erro {} px | desvio corpos x estágio {} graus",
                label, f(mc.player.getYRot()), f(mc.player.getXRot()), f(mc.player.getX()), f(mc.player.getY()), f(mc.player.getZ()), f(ndc[0]), f(ndc[1]),
                f(expX), f(expY), f(errPx), f(layerDiff));
        check(label + ": corpos e estágio na mesma vista", layerDiff < LAYER_LIMIT_DEGREES, "desvio " + f(layerDiff) + " graus (limite " + f(LAYER_LIMIT_DEGREES) + ")");
        if (Math.abs(ndc[0]) > 1.2 || Math.abs(ndc[1]) > 1.2) {
            // centro da Terra fora da tela (limbo no centro): o céu anda depressa na órbita e a esperada sai do tick, não do quadro; só vale a vista
            return;
        }
        check(label + ": disco da Terra no lugar esperado", errPx <= LIMIT_PIXELS, "erro " + f(errPx) + " px (limite " + f(LIMIT_PIXELS) + ")");
    }

    /** Põe o limbo da Terra no centro da tela (olhar na direção da Terra, desviado pelo raio angular dela). */
    static void aimAtLimb(Minecraft mc) {
        double clock = SpaceSun.clock(mc.level);
        SkyObserver observer = SkyObserver.of(mc.level, mc.player.getX(), mc.player.getY(), mc.player.getZ(), clock).orElseThrow();
        var a = observer.apparent(SolarSystem.EARTH);
        Vec3 d = new Vec3(a.x(), a.y(), a.z()).normalize();
        mc.player.setYRot(ShipDevtest.yawOf(d) + (float) Math.toDegrees(a.angularRadius()));
        mc.player.setXRot(ShipDevtest.pitchOf(d));
    }

    /** Começa a andar de lado ({@code left}/{@code right}: o olhar não gira; false/false anda para a frente); ticks contados em {@link #walked}. */
    static void startWalk(Minecraft mc, boolean left, boolean right) {
        walkStart = new double[] {mc.player.getX(), mc.player.getZ()};
        walkTicks = 0;
        walkMaxDiff = 0.0;
        walkKeys = new boolean[] {left, right};
        mc.options.keyLeft.setDown(left);
        mc.options.keyRight.setDown(right);
        mc.options.keyUp.setDown(!left && !right);
    }

    /**
     * Anda até {@code limit} ticks; true quando para. Mede o desvio entre as camadas do céu a cada tick (o balanço de andar só existe em
     * movimento).
     */
    static boolean walked(Minecraft mc, int limit) {
        walkTicks++;
        double d = layerDiffDegrees();
        if (!Double.isNaN(d)) {
            walkMaxDiff = Math.max(walkMaxDiff, d);
        }
        if (walkTicks < limit) {
            return false;
        }
        mc.options.keyUp.setDown(false);
        mc.options.keyLeft.setDown(false);
        mc.options.keyRight.setDown(false);
        double moved = Math.hypot(mc.player.getX() - walkStart[0], mc.player.getZ() - walkStart[1]);
        SpaceHorizons.LOGGER.info(TAG + "andou {} blocos; desvio máximo entre camadas {} graus", f(moved), f(walkMaxDiff));
        check("andando: corpos e estágio na mesma vista", walkMaxDiff < LAYER_LIMIT_DEGREES,
                "desvio máximo " + f(walkMaxDiff) + " graus (limite " + f(LAYER_LIMIT_DEGREES) + ")");
        return true;
    }

    private static int spinTicks;
    private static long spinFrames;

    /** Começa o giro contínuo do olhar (como o mouse: {@code degPerTick} de yaw por tick, o vanilla interpola por quadro). */
    static void startSpin(Minecraft mc) {
        spinTicks = 0;
        BodyClient.diagResetLayerDiff();
        spinFrames = BodyClient.diagFrames();
    }

    /** Gira até {@code limit} ticks; ao fim exige que, em TODOS os quadros do giro, a vista dos corpos seja a do estágio do vanilla. */
    static boolean spun(Minecraft mc, int limit, double degPerTick, String label) {
        spinTicks++;
        mc.player.setYRot(mc.player.getYRot() + (float) degPerTick);
        if (spinTicks < limit) {
            return false;
        }
        double deg = Math.toDegrees(BodyClient.diagMaxLayerDiff());
        long frames = BodyClient.diagFrames() - spinFrames;
        SpaceHorizons.LOGGER.info(TAG + "{}: giro contínuo {} graus/tick, {} quadros, desvio máximo corpos x estágio {} graus", label, f(degPerTick), frames, f(deg));
        check(label + ": giro contínuo, camadas na mesma vista", deg < LAYER_LIMIT_DEGREES && frames > 10,
                "desvio máximo " + f(deg) + " graus em " + frames + " quadros (limite " + f(LAYER_LIMIT_DEGREES) + ")");
        return true;
    }

    private static int bobTicks;
    private static boolean haloPending;
    private static int haloBase = -1;
    private static int haloMaxDeviation;
    private static int haloSamples;

    /** Um passo da medida do halo: lê o quadro pedido no tick anterior (parado: a referência; andando: o desvio) e pede o próximo. */
    private static void haloStep(Minecraft mc, String name, int mode, boolean more) {
        if (haloPending && ShipSeeDevtest.captured()) {
            haloPending = false;
            int gap = haloGap(ShipSeeDevtest.take());
            SpaceHorizons.LOGGER.info(TAG + "{}: topo do halo a {} px da borda da Terra", name, gap);
            if (mode == 0) {
                haloBase = gap;
            } else if (gap >= 0) {
                haloMaxDeviation = Math.max(haloMaxDeviation, Math.abs(gap - haloBase));
                haloSamples++;
            }
        }
        if (more && !haloPending) {
            ShipSeeDevtest.capture(mc);
            haloPending = true;
        }
    }

    /**
     * Distância, em pixels, do topo do halo à borda do terreno, com a Terra à esquerda e o céu à direita ({@link #aimAtLimb}); a mediana de 5 linhas (uma
     * delas pode passar pela Lua), -1 se nenhuma serve. Vindo da direita: o topo do halo é o primeiro trecho claro de 8 pixels (estrela não chega a isso) e
     * a borda é o primeiro pixel de terra (verde ou areia: mais verde que azul).
     */
    static int haloGap(ShipSeeDevtest.Frame frame) {
        java.util.List<Integer> gaps = new java.util.ArrayList<>();
        for (int i = 0; i < 5; i++) {
            int y = frame.h() * (30 + i * 7) / 100;
            int outer = -1;
            int run = 0;
            // começa antes da beirada da tela: o gelo do traje cobre as bordas e seria lido como halo
            for (int x = frame.w() * 82 / 100; x >= 0 && outer < 0; x--) {
                int p = frame.px()[y * frame.w() + x];
                run = (p & 0xFF) + (p >> 8 & 0xFF) + (p >> 16 & 0xFF) > 60 ? run + 1 : 0;
                if (run >= 8) {
                    outer = x + 7;
                }
            }
            for (int x = outer; x >= 0 && outer >= 0; x--) {
                int p = frame.px()[y * frame.w() + x];
                int g = p >> 8 & 0xFF;
                int b = p >> 16 & 0xFF;
                int sum = (p & 0xFF) + g + b;
                if ((g > b + 8 && g > 40) || sum < 45) {
                    gaps.add(outer - x);
                    break;
                }
            }
        }
        if (gaps.isEmpty()) {
            return -1;
        }
        java.util.Collections.sort(gaps);
        return gaps.get(gaps.size() / 2);
    }

    /**
     * Balanço de passos e tranco de dano (o bug de 28/10/2026): com o limbo da Terra no centro da tela, tira um print por tick (modo 0 parado, 1
     * andando, 2 levando dano) e registra a matriz de balanço do quadro; em 1ª pessoa, mede a distância do halo à borda da Terra parado e andando
     * ({@link #haloGap}). {@code SH_NOBOB=1} reproduz o comportamento de antes da correção.
     */
    static boolean bobShots(Minecraft mc, String tag, int mode, int ticks) {
        FrameBob.disabled = "1".equals(System.getenv("SH_NOBOB"));
        if (bobTicks == 0) {
            if (mode == 1) {
                startWalk(mc, false, true);
            } else if (mode == 2) {
                mc.player.connection.sendCommand("damage @s 1");
            }
        }
        bobTicks++;
        Matrix4fc m = FrameBob.matrix();
        String name = "sky_" + tag + "_" + (mode == 0 ? "parado" : mode == 1 ? "andando" : "dano") + "_" + String.format("%02d", bobTicks);
        SpaceHorizons.LOGGER.info(TAG + "{}: balanço do quadro: translação ({}, {}, {}), roll {} graus, hurtTime {}", name, f(m.m30()), f(m.m31()), f(m.m32()),
                f(Math.toDegrees(Math.atan2(m.m01(), m.m00()))), mc.player.hurtTime);
        net.minecraft.client.Screenshot.grab(mc.gameDirectory, "autotest_" + name + ".png", mc.gameRenderer.mainRenderTarget(), 1, msg -> { });
        if ("1P".equals(tag) && mode <= 1) {
            haloStep(mc, name, mode, bobTicks < ticks);
        }
        if (bobTicks < ticks) {
            return false;
        }
        if ("1P".equals(tag) && mode == 1) {
            // o balanço leva o disco e o halo juntos: a distância entre os dois não muda; o limite é folgado para o ruído dos pixels, não para o halo sair do lugar
            double limit = Math.max(6.0, haloBase * 0.5);
            // referência fora de 5 a 150 px é leitura errada (outra coisa na tela), não um halo: falha em vez de aceitar um limite folgado demais
            check(tag + " órbita: andando, o halo não sai da borda da Terra", haloBase >= 5 && haloBase <= 150 && haloSamples >= 4 && haloMaxDeviation <= limit,
                    "topo do halo a " + haloBase + " px da borda parado; desvio máximo andando " + haloMaxDeviation + " px (limite " + f(limit) + ") em " + haloSamples + " quadros");
        }
        if ("3P".equals(tag) && mode == 2) {
            rainCheck(mc);
        }
        bobTicks = 0;
        mc.options.keyUp.setDown(false);
        mc.options.keyLeft.setDown(false);
        mc.options.keyRight.setDown(false);
        return true;
    }
}
