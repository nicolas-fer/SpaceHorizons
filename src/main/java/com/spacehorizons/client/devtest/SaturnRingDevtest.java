package com.spacehorizons.client.devtest;

import com.spacehorizons.SpaceHorizons;
import com.spacehorizons.client.space.BodySky;
import com.spacehorizons.client.space.RingMesh;
import com.spacehorizons.client.space.RingRenderer;
import com.spacehorizons.client.space.SkyObserver;
import com.spacehorizons.planet.Planets;
import com.spacehorizons.space.SolarSystem;
import com.spacehorizons.space.SpaceClock;
import com.spacehorizons.space.SpaceDimension;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;

import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.Locale;

public final class SaturnRingDevtest {
    private SaturnRingDevtest() {
    }

    public static void checkConstants() {
        if (Math.abs(RingMesh.INNER_RATIO - 1.24) >= 1e-6) {
            throw new AssertionError("saturnring: inner ratio != 1.24");
        }
        if (Math.abs(RingMesh.OUTER_RATIO - 2.27) >= 1e-6) {
            throw new AssertionError("saturnring: outer ratio != 2.27");
        }
        if (Math.abs(RingRenderer.TILT_DEGREES - 26.7) >= 1e-6) {
            throw new AssertionError("saturnring: tilt != 26.7 deg");
        }
        if (RingMesh.SEGMENTS < 128) {
            throw new AssertionError("saturnring: segments < 128");
        }
    }

    public static String gotoNearSaturnCommand(Minecraft mc, double distRadii, double yRadii) {
        return gotoNearBodyCommand(mc, SolarSystem.SATURN, distRadii, yRadii);
    }

    public static String gotoNearBodyCommand(Minecraft mc, SolarSystem.Body body, double distRadii) {
        return gotoNearBodyCommand(mc, body, distRadii, 0.5);
    }

    private static String gotoNearBodyCommand(Minecraft mc, SolarSystem.Body body, double distRadii, double yRadii) {
        double clock = mc.level.getGameTime();
        double[] center = new double[3];
        body.positionAt(clock, center);
        double r = body.planet().radius();
        double x = center[0] + distRadii * r;
        double y = center[1] + yRadii * r + SpaceDimension.Y_BIAS;
        double z = center[2];
        return String.format(Locale.ROOT, "spacehorizons goto space %.1f %.1f %.1f", x, y, z);
    }

    /** Depois de um {@code goto space} além do limite do mundo: o comando é recusado e o jogador continua em Titã. */
    public static void checkStillOnTitan(Minecraft mc, String command) {
        boolean titan = mc.level != null && Planets.forLevel(mc.level).filter(SolarSystem.TITAN.planet()::equals).isPresent();
        ShipDevtest.check("SATURNRING " + command + " recusado, jogador continua em Titã", titan,
                "dimensão=" + (mc.level == null ? "nenhuma" : mc.level.dimension().identifier()));
    }

    public static void evaluateView(String name, ShipSeeDevtest.Frame before, ShipSeeDevtest.Frame after) {
        int changed = 0;
        int n = Math.min(before.px().length, after.px().length);
        for (int i = 0; i < n; i++) {
            if (differs(before.px()[i], after.px()[i])) {
                changed++;
            }
        }
        SpaceHorizons.LOGGER.info("[AutoTest] SATURNRING {}: {} pixels alterados", name, changed);
        ShipDevtest.check("SATURNRING " + name + " visível", changed > 0, "pixels=" + changed);
    }

    private static boolean differs(int a, int b) {
        int dr = Math.abs(((a >> 16) & 0xFF) - ((b >> 16) & 0xFF));
        int dg = Math.abs(((a >> 8) & 0xFF) - ((b >> 8) & 0xFF));
        int db = Math.abs((a & 0xFF) - (b & 0xFF));
        return dr + dg + db > 18;
    }

    // ---------------------------------------------------------------- anéis de perto (fim do saturntrip)

    /** Uma visada da varredura: a câmera e os desvios (graus) em relação à mira no centro de Saturno. */
    record Direction(CameraType camera, int yaw, int pitch) {
    }

    private static Direction best;
    private static int bestPixels = -1;
    private static int bestTotal;
    private static Direction brightest;
    private static int brightestPixels;

    /** Máximo canal acima disto: pixel de anel claramente visível no print (na sombra de Saturno eles ficam quase pretos). */
    private static final int LIT_LEVEL = 60;
    private static final int DAY_WAIT_LIMIT = 24_000;
    private static int dayWait;

    static java.util.List<Direction> sweepDirections() {
        java.util.List<Direction> directions = new java.util.ArrayList<>();
        for (CameraType camera : new CameraType[] {CameraType.FIRST_PERSON, CameraType.THIRD_PERSON_BACK}) {
            for (int yaw = -150; yaw <= 180; yaw += 30) {
                for (int pitch = -60; pitch <= 60; pitch += 30) {
                    directions.add(new Direction(camera, yaw, pitch));
                }
            }
        }
        return directions;
    }

    static Direction best() {
        return best;
    }

    /** A visada com mais pixels de anel iluminados (a de {@link #best} quando nenhuma tem). */
    static Direction brightest() {
        return brightest == null ? best : brightest;
    }

    /** Cosseno entre o sol e a nave vista do centro de Saturno: 1 no ponto subsolar, negativo no lado da noite. */
    private static double daySide(Minecraft mc) {
        SkyObserver observer = observer(mc);
        double[] sun = new double[3];
        observer.sunFor(SolarSystem.SATURN, sun);
        BodySky.Apparent a = observer.apparent(SolarSystem.SATURN);
        return -(sun[0] * a.x() + sun[1] * a.y() + sun[2] * a.z()) / Math.sqrt(a.x() * a.x() + a.y() * a.y() + a.z() * a.z());
    }

    /** Espera a órbita levar a nave para o lado iluminado (com limite de ticks do cliente, para o cenário não travar). */
    static boolean onDaySide(Minecraft mc) {
        double cos = daySide(mc);
        if (cos < 0.7 && ++dayWait < DAY_WAIT_LIMIT) {
            return false;
        }
        SpaceHorizons.LOGGER.info("[AutoTest] SATURNRING perto: cosseno sol-nave={} depois de {} ticks do cliente",
                String.format(Locale.ROOT, "%.3f", cos), dayWait);
        return true;
    }

    private static SkyObserver observer(Minecraft mc) {
        return SkyObserver.of(mc.level, mc.player.getX(), mc.player.getY(), mc.player.getZ(), SpaceClock.ticks(mc.level)).orElseThrow();
    }

    static void aim(Minecraft mc, Direction d) {
        mc.options.setCameraType(d.camera());
        BodySky.Apparent a = observer(mc).apparent(SolarSystem.SATURN);
        ShipSeeDevtest.aim(mc, new double[] {a.x(), a.y(), a.z()}, d.yaw(), d.pitch());
    }

    static void logWhere(Minecraft mc) {
        SkyObserver observer = observer(mc);
        BodySky.Apparent a = observer.apparent(SolarSystem.SATURN);
        double radius = SolarSystem.SATURN.planet().radius();
        SpaceHorizons.LOGGER.info("[AutoTest] SATURNRING perto: cosseno sol-nave={}", String.format(Locale.ROOT, "%.3f", daySide(mc)));
        SpaceHorizons.LOGGER.info("[AutoTest] SATURNRING perto: observador={}, dimensão={}, altitude={} blocos ({} raios do centro), veículo={}",
                observer.home() == null ? "espaço" : observer.home().planet().id().getPath(), mc.level.dimension().identifier(),
                Math.round(a.distance() - radius), String.format(Locale.ROOT, "%.3f", a.distance() / radius),
                mc.player.getVehicle() == null ? "nenhum" : mc.player.getVehicle().getType().toString());
    }

    /**
     * Conta o que os anéis mudaram numa visada: pixels diferentes entre {@code off} e {@code on} que continuam iguais entre os dois quadros sem
     * anéis ({@code off} e {@code offAgain}), para o que se mexe sozinho (a órbita, o HUD) não passar por anel.
     */
    static void record(Minecraft mc, Direction d, ShipSeeDevtest.Frame off, ShipSeeDevtest.Frame on, ShipSeeDevtest.Frame offAgain) {
        int n = Math.min(off.px().length, Math.min(on.px().length, offAgain.px().length));
        int changed = 0;
        int noise = 0;
        int lit = 0;
        for (int i = 0; i < n; i++) {
            if (differs(off.px()[i], offAgain.px()[i])) {
                noise++;
            } else if (differs(off.px()[i], on.px()[i])) {
                changed++;
                int p = on.px()[i];
                if (Math.max((p >> 16) & 0xFF, Math.max((p >> 8) & 0xFF, p & 0xFF)) > LIT_LEVEL) {
                    lit++;
                }
            }
        }
        // o ângulo medido entre o eixo da câmera e Saturno: mostra se a câmera montada obedeceu aos desvios
        BodySky.Apparent a = observer(mc).apparent(SolarSystem.SATURN);
        Quaternionf camera = ShipSeeDevtest.cameraRotation(mc);
        Vector3f forward = camera.transform(0.0F, 0.0F, -1.0F, new Vector3f());
        double length = Math.sqrt(a.x() * a.x() + a.y() * a.y() + a.z() * a.z());
        double dot = (a.x() * forward.x + a.y() * forward.y + a.z() * forward.z) / length;
        double angle = Math.toDegrees(Math.acos(Math.max(-1.0, Math.min(1.0, dot))));
        SpaceHorizons.LOGGER.info("[AutoTest] SATURNRING perto yaw={} pitch={}: {} pixels (camera={}, iluminados={}, ruído={}, quadro={}, ângulo até Saturno={})",
                d.yaw(), d.pitch(), changed, d.camera(), lit, noise, n, String.format(Locale.ROOT, "%.1f", angle));
        if (changed > bestPixels) {
            best = d;
            bestPixels = changed;
            bestTotal = n;
        }
        if (lit > brightestPixels) {
            brightest = d;
            brightestPixels = lit;
        }
    }

    /** A recontagem na vista dos prints: o que está salvo é o que foi medido. */
    static void logShot(String name, Direction d, ShipSeeDevtest.Frame off, ShipSeeDevtest.Frame on) {
        int changed = 0;
        int n = Math.min(off.px().length, on.px().length);
        for (int i = 0; i < n; i++) {
            if (differs(off.px()[i], on.px()[i])) {
                changed++;
            }
        }
        SpaceHorizons.LOGGER.info("[AutoTest] SATURNRING perto print {}: camera={} yaw={} pitch={}, {} pixels entre sem e com anéis ({}%)",
                name, d.camera(), d.yaw(), d.pitch(), changed, String.format(Locale.ROOT, "%.2f", 100.0 * changed / n));
    }

    static void checkBest() {
        double percent = bestTotal == 0 ? 0.0 : 100.0 * bestPixels / bestTotal;
        String detail = String.format(Locale.ROOT, "melhor: camera=%s yaw=%d pitch=%d, %d de %d pixels (%.2f%%)", best.camera(), best.yaw(), best.pitch(),
                bestPixels, bestTotal, percent);
        SpaceHorizons.LOGGER.info("[AutoTest] SATURNRING perto {}", detail);
        ShipDevtest.check("SATURNRING perto visível", percent >= 1.0, detail);
    }
}
