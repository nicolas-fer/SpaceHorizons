package com.spacehorizons.client.devtest;

import org.joml.Matrix3d;
import org.joml.Quaterniond;
import org.joml.Vector3d;

import com.spacehorizons.SpaceHorizons;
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

    private static void check(String name, boolean ok, String detail) {
        ShipDevtest.check("SKY " + name, ok, detail);
    }

    private static String f(double v) {
        return String.format(java.util.Locale.ROOT, "%.4f", v);
    }

    /** Direção da Terra nos eixos locais da nave (a mesma do céu desenhado), vista do observador do quadro. */
    static Vec3 earthLocal(Minecraft mc) {
        double clock = SpaceSun.clock(mc.level);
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
        Vec3 l = earthLocal(mc);
        // a direção da Terra nos eixos da vista do estágio
        double cx = stage[0] * l.x + stage[1] * l.y + stage[2] * l.z;
        double cy = stage[3] * l.x + stage[4] * l.y + stage[5] * l.z;
        double cz = stage[6] * l.x + stage[7] * l.y + stage[8] * l.z;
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
}
