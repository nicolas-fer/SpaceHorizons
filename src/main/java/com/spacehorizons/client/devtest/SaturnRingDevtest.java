package com.spacehorizons.client.devtest;

import com.spacehorizons.SpaceHorizons;
import com.spacehorizons.client.space.BodySky;
import com.spacehorizons.client.space.RingMesh;
import com.spacehorizons.client.space.RingRenderer;
import com.spacehorizons.client.space.SkyObserver;
import com.spacehorizons.planet.Planets;
import com.spacehorizons.space.Heliocentric;
import com.spacehorizons.space.InertialFrame;
import com.spacehorizons.space.SolarSystem;
import com.spacehorizons.space.SpaceClock;
import com.spacehorizons.space.SpaceDimension;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector4f;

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
        double[] d = nearBodyPoint(SpaceClock.ticks(mc.level), body, distRadii, yRadii);
        return String.format(Locale.ROOT, "spacehorizons goto space %.1f %.1f %.1f", d[0], d[1], d[2]);
    }

    /** O ponto da dimensão de espaço a {@code distRadii} raios (+X do espaço) e {@code yRadii} raios (+Y) do centro do corpo. */
    private static double[] nearBodyPoint(double clock, SolarSystem.Body body, double distRadii, double yRadii) {
        double[] center = new double[3];
        body.positionAt(clock, center);
        double r = body.planet().radius();
        double[] d = new double[3];
        SpaceDimension.fromSpace(center[0] + distRadii * r, center[1] + yRadii * r, center[2], d);
        return d;
    }

    /**
     * O primeiro relógio, a partir do atual, em que o ponto perto de {@code body} cabe no mundo (o y do espaço é o limite apertado) e
     * Saturno não fica escondido atrás do corpo; -1 (e uma verificação falha, dizendo por quê) se não houver.
     */
    static long fittingClock(Minecraft mc, SolarSystem.Body body, double distRadii) {
        long now = (long) SpaceClock.ticks(mc.level);
        double[] here = new double[3];
        double[] there = new double[3];
        for (long clock = now; clock < now + 400_000; clock += 500) {
            double[] d = nearBodyPoint(clock, body, distRadii, 0.5);
            // folga no y: o ponto não pode estar na beira
            if (!SpaceDimension.insideWorldLimit(d[0], Math.abs(d[1]) + 100_000.0, d[2])) {
                continue;
            }
            double[] s = new double[3];
            SpaceDimension.toSpace(d[0], d[1], d[2], s);
            body.positionAt(clock, here);
            SolarSystem.SATURN.positionAt(clock, there);
            double[] a = {here[0] - s[0], here[1] - s[1], here[2] - s[2]};
            double[] b = {there[0] - s[0], there[1] - s[1], there[2] - s[2]};
            double angle = Math.acos(dot(a, b) / Math.sqrt(dot(a, a) * dot(b, b)));
            if (angle < Math.asin(body.planet().radius() / Math.sqrt(dot(a, a))) + 0.1) {
                continue;
            }
            SpaceHorizons.LOGGER.info("[AutoTest] SATURNRING {}: relógio {} cabe no mundo (atual {}, y={})", body.planet().id().getPath(), clock, now,
                    Math.round(d[1]));
            return clock;
        }
        double[] d = nearBodyPoint(now, body, distRadii, 0.5);
        ShipDevtest.check("SATURNRING há um instante em que o goto space perto de " + body.planet().id().getPath() + " cabe no mundo", false,
                String.format(Locale.ROOT, "o goto recusaria: no relógio %d o ponto é (%.0f, %.0f, %.0f), limite de |y| %.0f", now, d[0], d[1], d[2],
                        SpaceDimension.HEIGHT_LIMIT));
        return -1;
    }

    public static double[] thresholdPoint(double clock, double distanceFactor) {
        double[] sat = new double[3];
        SolarSystem.SATURN.positionAt(clock, sat);
        double dist = Math.sqrt(sat[0] * sat[0] + sat[1] * sat[1] + sat[2] * sat[2]);
        double thresholdDist = (SolarSystem.SATURN.planet().radius() / 0.012) * distanceFactor;
        double scale = Math.max(0.0, (dist - thresholdDist) / dist);
        double[] d = new double[3];
        SpaceDimension.fromSpace(sat[0] * scale, sat[1] * scale, sat[2] * scale, d);
        return d;
    }

    public static long fittingThresholdClock(Minecraft mc) {
        long now = (long) SpaceClock.ticks(mc.level);
        for (long clock = now; clock < now + 24_000; clock += 200) {
            double[] below = thresholdPoint(clock, 1.02);
            double[] above = thresholdPoint(clock, 0.98);
            if (SpaceDimension.insideWorldLimit(below[0], Math.abs(below[1]) + 100_000.0, below[2])
                    && SpaceDimension.insideWorldLimit(above[0], Math.abs(above[1]) + 100_000.0, above[2])) {
                return clock;
            }
        }
        return -1;
    }

    public static String gotoThresholdCommand(Minecraft mc, double distanceFactor) {
        double[] d = thresholdPoint(SpaceClock.ticks(mc.level), distanceFactor);
        return String.format(Locale.ROOT, "spacehorizons goto space %.1f %.1f %.1f", d[0], d[1], d[2]);
    }

    /** O corpo mais próximo do jogador no espaço aberto é o esperado (com os gigantes, que {@code TravelMath.nearestBody} não considera). */
    static void checkNearest(Minecraft mc, SolarSystem.Body expected) {
        boolean space = mc.level != null && SpaceDimension.is(mc.level);
        String nearest = "fora do espaço";
        double altitude = Double.MAX_VALUE;
        if (space) {
            double[] s = new double[3];
            SpaceDimension.toSpace(mc.player.getX(), mc.player.getY(), mc.player.getZ(), s);
            for (SolarSystem.Body body : SolarSystem.SKY_BODIES) {
                double over = com.spacehorizons.space.travel.TravelMath.altitudeOver(body, SpaceClock.ticks(mc.level), s[0], s[1], s[2]);
                if (over < altitude) {
                    altitude = over;
                    nearest = body.planet().id().getPath();
                }
            }
        }
        String detail = String.format(Locale.ROOT, "mais próximo=%s, altitude=%.0f", nearest, altitude);
        SpaceHorizons.LOGGER.info("[AutoTest] SATURNRING perto de {}: {}", expected.planet().id().getPath(), detail);
        ShipDevtest.check("SATURNRING corpo mais próximo é " + expected.planet().id().getPath(), expected.planet().id().getPath().equals(nearest), detail);
    }

    private static double dot(double[] a, double[] b) {
        return a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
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

    public record RingScreenMetrics(int count, int minX, int maxX, int minY, int maxY,
            double cx, double cy, double angle, double flatten, int spanPx) {
    }

    public static RingScreenMetrics measureRingOnScreen(ShipSeeDevtest.Frame frame) {
        int w = frame.w();
        int h = frame.h();
        int[] px = frame.px();
        int count = 0;
        int minX = w;
        int maxX = -1;
        int minY = h;
        int maxY = -1;
        double sumX = 0.0;
        double sumY = 0.0;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                if (magenta(px[y * w + x])) {
                    count++;
                    sumX += x;
                    sumY += y;
                    if (x < minX) minX = x;
                    if (x > maxX) maxX = x;
                    if (y < minY) minY = y;
                    if (y > maxY) maxY = y;
                }
            }
        }
        if (count == 0) {
            return new RingScreenMetrics(0, 0, 0, 0, 0, 0.0, 0.0, 0.0, 0.0, 0);
        }
        double cx = sumX / count;
        double cy = sumY / count;
        double cxx = 0.0;
        double cyy = 0.0;
        double cxy = 0.0;
        for (int y = minY; y <= maxY; y++) {
            for (int x = minX; x <= maxX; x++) {
                if (magenta(px[y * w + x])) {
                    double dx = x - cx;
                    double dy = y - cy;
                    cxx += dx * dx;
                    cyy += dy * dy;
                    cxy += dx * dy;
                }
            }
        }
        cxx /= count;
        cyy /= count;
        cxy /= count;
        double trace = cxx + cyy;
        double diff = cxx - cyy;
        double disc = Math.sqrt(diff * diff + 4.0 * cxy * cxy);
        double lambda1 = 0.5 * (trace + disc);
        double lambda2 = 0.5 * (trace - disc);
        double angle = modPi(0.5 * Math.atan2(2.0 * cxy, cxx - cyy));
        double flatten = lambda1 > 1e-9 ? Math.sqrt(Math.max(0.0, lambda2) / lambda1) : 0.0;
        int spanPx = Math.max(maxX - minX + 1, maxY - minY + 1);
        return new RingScreenMetrics(count, minX, maxX, minY, maxY, cx, cy, angle, flatten, spanPx);
    }

    /**
     * Confere o ângulo do eixo maior, o achatamento e a oclusão do anel de Saturno medidos na tela (pixels marcadores)
     * contra a projeção de {@link RingRenderer#normalInSpace} na câmera atual.
     */
    public static void checkRingOrientation(Minecraft mc, String place, ShipSeeDevtest.Frame markedFrame) {
        double clock = com.spacehorizons.client.space.SpaceSun.clock(mc.level);
        double[] nSpace = new double[3];
        RingRenderer.normalInSpace(clock, nSpace);
        com.spacehorizons.client.space.SkyObserver obs = observer(mc);
        double[] nLocal = new double[3];
        obs.spaceToLocal(nSpace[0], nSpace[1], nSpace[2], nLocal);
        Quaternionf invCam = mc.gameRenderer.mainCamera().rotation().conjugate(new Quaternionf());
        Vector3f nExp = invCam.transform(new Vector3f((float) nLocal[0], (float) nLocal[1], (float) nLocal[2])).normalize();
        BodySky.Apparent sat = obs.apparent(SolarSystem.SATURN);
        Vector3f d = invCam.transform(new Vector3f((float) sat.x(), (float) sat.y(), (float) sat.z())).normalize();
        Vector3f uExp = new Vector3f(nExp).cross(d);
        if (uExp.lengthSquared() < 1e-10F) {
            uExp.set(1.0F, 0.0F, 0.0F).cross(nExp);
        }
        uExp.normalize();
        Vector3f vExp = new Vector3f(nExp).cross(uExp).normalize();
        if (vExp.dot(d) > 0.0F) {
            vExp.negate();
        }
        double expectedAngle = modPi(Math.atan2(-uExp.y, uExp.x));
        double expectedFlatten = Math.abs(nExp.dot(d));

        RingScreenMetrics m = measureRingOnScreen(markedFrame);
        String mode = sat.angularRadius() >= 0.012 ? "esfera" : "disco";
        double angleDiff = Math.abs(m.angle() - expectedAngle);
        if (angleDiff > Math.PI * 0.5) {
            angleDiff = Math.PI - angleDiff;
        }
        double flattenDiff = Math.abs(m.flatten() - expectedFlatten);
        double angTol = Math.max(0.08, 3.0 / Math.max(1, m.spanPx()));
        // Em span pequeno (ex: Terra, span=24px, r=6.5px), o anel na frente do disco é subpixel e só as pontas laterais são medidas, reduzindo o flatten medido
        double flatTol = Math.max(0.08, 5.0 / Math.max(1, m.spanPx()));
        SpaceHorizons.LOGGER.info(
                "[AutoTest] SATURNRING orientação tela {} ({}): px={}, span={}px, ang={} (esp={}, tol={}), flat={} (esp={}, tol={})",
                place, mode, m.count(), m.spanPx(),
                String.format(Locale.ROOT, "%.4f", m.angle()), String.format(Locale.ROOT, "%.4f", expectedAngle),
                String.format(Locale.ROOT, "%.3f", angTol),
                String.format(Locale.ROOT, "%.4f", m.flatten()), String.format(Locale.ROOT, "%.4f", expectedFlatten),
                String.format(Locale.ROOT, "%.3f", flatTol));
        ShipDevtest.check("SATURNRING orientação tela " + place + " (" + mode + ")",
                m.count() > 0 && angleDiff <= angTol && flattenDiff <= flatTol,
                String.format(Locale.ROOT, "px=%d dAng=%.4f(<=%.3f) dFlat=%.4f(<=%.3f)",
                        m.count(), angleDiff, angTol, flattenDiff, flatTol));

        double fovRad = Math.toRadians(mc.options.fov().get());
        int w = markedFrame.w();
        int h = markedFrame.h();
        double pxPerRad = (h * 0.5) / Math.tan(fovRad * 0.5);
        double satCx = w * 0.5 + (d.x / -d.z) * pxPerRad;
        double satCy = h * 0.5 + (-d.y / -d.z) * pxPerRad;
        double planetR = Math.tan(sat.angularRadius()) * pxPerRad;
        // Com planetR < 7.5px (ex: Terra r=6.5px), o semieixo menor do anel (~4.1px) fica subpixel sobre o disco e frenteDentro pode ser 0
        if (planetR >= 7.5) {
            int frontInside = 0;
            int backInside = 0;
            int[] px = markedFrame.px();
            double vx = vExp.x;
            double vy = -vExp.y;
            for (int y = m.minY(); y <= m.maxY(); y++) {
                for (int x = m.minX(); x <= m.maxX(); x++) {
                    if (!magenta(px[y * w + x])) {
                        continue;
                    }
                    double dx = x - satCx;
                    double dy = y - satCy;
                    if (dx * dx + dy * dy < (planetR - 1.5) * (planetR - 1.5)) {
                        double proj = dx * vx + dy * vy;
                        if (proj > 1.0) {
                            frontInside++;
                        } else if (proj < -1.0) {
                            backInside++;
                        }
                    }
                }
            }
            SpaceHorizons.LOGGER.info(
                    "[AutoTest] SATURNRING oclusão {} ({}): r={}px, frenteDentro={}, trasDentro={}",
                    place, mode, String.format(Locale.ROOT, "%.1f", planetR), frontInside, backInside);
            ShipDevtest.check("SATURNRING oclusão " + place + " (" + mode + ")",
                    backInside == 0 && (expectedFlatten < 0.1 || frontInside > 0),
                    String.format(Locale.ROOT, "frente=%d tras=%d", frontInside, backInside));
        }
    }

    private static double modPi(double a) {
        double r = a % Math.PI;
        return r < 0.0 ? r + Math.PI : r;
    }

    public static void logThresholdCapture(Minecraft mc, String expectedMode, ShipSeeDevtest.Frame frame) {
        BodySky.Apparent sat = observer(mc).apparent(SolarSystem.SATURN);
        String actualMode = sat.angularRadius() >= 0.012 ? "esfera" : "disco";
        double fovRad = Math.toRadians(mc.options.fov().get());
        double pxPerRad = (frame.h() * 0.5) / Math.tan(fovRad * 0.5);
        double expectedDiscDiameterPx = 2.0 * Math.tan(sat.angularRadius()) * pxPerRad;
        RingScreenMetrics m = measureRingOnScreen(frame);
        SpaceHorizons.LOGGER.info(
                "[AutoTest] SATURNRING limiar {}: modo={} (esp={}), angRad={} (limiar=0.012), discoEsp={}px, anel={}px (span={}px)",
                expectedMode, actualMode, expectedMode,
                String.format(Locale.ROOT, "%.6f", sat.angularRadius()),
                String.format(Locale.ROOT, "%.1f", expectedDiscDiameterPx),
                m.count(), m.spanPx());
        ShipDevtest.check("SATURNRING limiar modo " + expectedMode, expectedMode.equals(actualMode),
                String.format(Locale.ROOT, "modo=%s angRad=%.6f", actualMode, sat.angularRadius()));
    }

    public static void checkTransitionAtThreshold(ShipSeeDevtest.Frame belowFrame, ShipSeeDevtest.Frame aboveFrame) {
        RingScreenMetrics below = measureRingOnScreen(belowFrame);
        RingScreenMetrics above = measureRingOnScreen(aboveFrame);
        int borderShiftPx = Math.max(
                Math.max(Math.abs(below.minX() - above.minX()), Math.abs(below.maxX() - above.maxX())),
                Math.max(Math.abs(below.minY() - above.minY()), Math.abs(below.maxY() - above.maxY())));
        double angleDiff = Math.abs(below.angle() - above.angle());
        if (angleDiff > Math.PI * 0.5) {
            angleDiff = Math.PI - angleDiff;
        }
        SpaceHorizons.LOGGER.info(
                "[AutoTest] SATURNRING troca disco->esfera na tela: disco[{}..{},{}..{}]px ({}px) vs esfera[{}..{},{}..{}]px ({}px), bordaAndou={}px, dAng={}",
                below.minX(), below.maxX(), below.minY(), below.maxY(), below.count(),
                above.minX(), above.maxX(), above.minY(), above.maxY(), above.count(),
                borderShiftPx, String.format(Locale.ROOT, "%.4f", angleDiff));
        ShipDevtest.check("SATURNRING troca disco->esfera na tela (<= 4 px)",
                below.count() > 0 && above.count() > 0 && borderShiftPx <= 4 && angleDiff < 0.08,
                String.format(Locale.ROOT, "borda=%dpx dAng=%.4f", borderShiftPx, angleDiff));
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

    static void checkBest(String label) {
        double percent = bestTotal == 0 ? 0.0 : 100.0 * bestPixels / bestTotal;
        String detail = String.format(Locale.ROOT, "melhor: camera=%s yaw=%d pitch=%d, %d de %d pixels (%.2f%%)", best.camera(), best.yaw(), best.pitch(),
                bestPixels, bestTotal, percent);
        SpaceHorizons.LOGGER.info("[AutoTest] SATURNRING {} {}", label, detail);
        ShipDevtest.check("SATURNRING " + label + " visível", percent >= 1.0, detail);
    }

    static void resetSweep() {
        best = null;
        bestPixels = -1;
        bestTotal = 0;
        brightest = null;
        brightestPixels = 0;
    }

    // ---------------------------------------------------------------- o outro lado do plano dos anéis

    /** Seno da latitude da nave em relação ao plano dos anéis (o sinal diz de que lado ela está). */
    private static double planeSide(Minecraft mc) {
        SkyObserver observer = observer(mc);
        double[] saturn = new double[3];
        SolarSystem.SATURN.positionAt(observer.clock(), saturn);
        double[] rel = {observer.pos()[0] - saturn[0], observer.pos()[1] - saturn[1], observer.pos()[2] - saturn[2]};
        double[] n = new double[3];
        RingRenderer.normalInSpace(observer.clock(), n);
        return dot(rel, n) / Math.sqrt(dot(rel, rel));
    }

    private static double firstSide;
    private static int sideWait;

    static void rememberSide(Minecraft mc) {
        firstSide = planeSide(mc);
        sideWait = 0;
        SpaceHorizons.LOGGER.info("[AutoTest] SATURNRING lado do plano na primeira varredura: seno={}", String.format(Locale.ROOT, "%.3f", firstSide));
    }

    /**
     * Espera a nave cruzar o plano dos anéis, com folga (|seno| ≥ 0,12) e sem estar fundo na noite. A órbita é coplanar com o sol, que fica
     * ~25° de um lado do plano: o outro lado só pega luz perto do terminador, daí o cosseno mínimo negativo.
     */
    static boolean onOtherSide(Minecraft mc) {
        double side = planeSide(mc);
        boolean ready = side * firstSide < 0 && Math.abs(side) >= 0.12 && daySide(mc) >= -0.2;
        return ready || ++sideWait >= DAY_WAIT_LIMIT;
    }

    static void checkCrossed(Minecraft mc) {
        double side = planeSide(mc);
        String detail = String.format(Locale.ROOT, "seno antes=%.3f, depois=%.3f, cosseno sol-nave=%.3f, %d ticks do cliente", firstSide, side,
                daySide(mc), sideWait);
        SpaceHorizons.LOGGER.info("[AutoTest] SATURNRING outro lado: {}", detail);
        ShipDevtest.check("SATURNRING a nave cruzou o plano dos anéis", side * firstSide < 0, detail);
    }

    // ---------------------------------------------------------------- limbo, frente/atrás e sombra

    /** O anel desenhado tem a normal fixa em H (a de {@link RingRenderer#normalInSpace}), seja qual for a hora do dia de Saturno. */
    static void checkPole(Minecraft mc, String name) {
        SkyObserver observer = observer(mc);
        Vector3f n = RingRenderer.lastRingModel().transformDirection(0.0F, 1.0F, 0.0F, new Vector3f()).normalize();
        double[] m = observer.localToSpace();
        double[] drawn = new double[3];
        for (int i = 0; i < 3; i++) {
            drawn[i] = m[i * 3] * n.x + m[i * 3 + 1] * n.y + m[i * 3 + 2] * n.z;
        }
        double[] expected = new double[3];
        RingRenderer.normalInSpace(observer.clock(), expected);
        double frame = InertialFrame.angle(observer.clock()) + Heliocentric.earthAngle(observer.clock());
        // de volta a H: tem de dar (0, cos 26,7°, sen 26,7°)
        String detail = String.format(Locale.ROOT, "relógio %.0f: normal desenhada em H=(%.4f, %.4f, %.4f), cosseno com a esperada=%.5f", observer.clock(),
                Math.cos(frame) * drawn[0] - Math.sin(frame) * drawn[2], drawn[1], Math.sin(frame) * drawn[0] + Math.cos(frame) * drawn[2],
                dot(drawn, expected));
        SpaceHorizons.LOGGER.info("[AutoTest] SATURNRING polo {}: {}", name, detail);
        ShipDevtest.check("SATURNRING " + name + " polo do anel fixo em H", dot(drawn, expected) > 0.999, detail);
    }

    /** Mira o trecho do limbo de Saturno por onde o anel passa atrás do planeta (6° para dentro do disco). */
    static void aimLimb(Minecraft mc, CameraType camera) {
        mc.options.setCameraType(camera);
        SkyObserver observer = observer(mc);
        BodySky.Apparent a = observer.apparent(SolarSystem.SATURN);
        double radius = SolarSystem.SATURN.planet().radius();
        Vector3f center = new Vector3f((float) a.x(), (float) a.y(), (float) a.z()).normalize();
        double[] space = new double[3];
        RingRenderer.normalInSpace(observer.clock(), space);
        double[] local = new double[3];
        observer.spaceToLocal(space[0], space[1], space[2], local);
        Vector3f n = new Vector3f((float) local[0], (float) local[1], (float) local[2]).normalize();
        Vector3f e1 = n.orthogonalize(center, new Vector3f()).normalize();
        Vector3f e2 = n.cross(e1, new Vector3f());
        double alpha = Math.asin(radius / a.distance());
        double tangent = Math.sqrt(a.distance() * a.distance() - radius * radius);
        double bestError = Double.MAX_VALUE;
        Vector3f target = center;
        for (double ratio : new double[] {1.4, 1.6, 1.75, 1.9, 2.15}) {
            for (int i = 0; i < 1440; i++) {
                double angle = 2.0 * Math.PI * i / 1440;
                Vector3f p = new Vector3f(center).mul((float) a.distance())
                        .add(new Vector3f(e1).mul((float) (ratio * radius * Math.cos(angle))))
                        .add(new Vector3f(e2).mul((float) (ratio * radius * Math.sin(angle))));
                double theta = Math.acos(Math.max(-1.0, Math.min(1.0, p.dot(center) / p.length())));
                double error = Math.abs(theta - (alpha - Math.toRadians(6.0)));
                if (theta < alpha && p.length() > tangent && error < bestError) {
                    bestError = error;
                    target = new Vector3f(p).normalize();
                }
            }
        }
        SpaceHorizons.LOGGER.info("[AutoTest] SATURNRING limbo: raio angular do disco={}°, erro da mira={}°", String.format(Locale.ROOT, "%.1f", Math.toDegrees(alpha)),
                String.format(Locale.ROOT, "%.2f", Math.toDegrees(bestError)));
        ShipSeeDevtest.aim(mc, new double[] {target.x, target.y, target.z}, 0.0, 0.0);
    }

    /** Anel B e anel A (sem a fenda de Encke), com folga das bordas: onde ele é opaco o bastante para mudar o que está atrás. */
    private static boolean opaqueBand(double u) {
        return u >= 0.30 && u <= 0.66 || u >= 0.78 && u <= 0.91;
    }

    /**
     * Separa o quadro pela geometria do último desenho: em cada pixel, o raio da câmera cruza a esfera do planeta (distância ts) e o plano do
     * anel (distância tr, raio dentro do anel). Dentro do disco (3 pixels para dentro do limbo): tr &gt; ts é anel ATRÁS, que não pode mudar
     * nada; tr &lt; ts na parte opaca é anel na FRENTE, que tem de mudar. Fora do disco, a parte opaca confere o alinhamento da máscara. Pixels
     * que mudam entre os dois quadros sem anéis ficam de fora (ruído).
     */
    static void checkRegions(String name, ShipSeeDevtest.Frame off, ShipSeeDevtest.Frame on, ShipSeeDevtest.Frame offAgain) {
        Matrix4f inverse = RingRenderer.lastViewProjection().invert();
        Matrix4f model = RingRenderer.lastRingModel();
        double radius = RingRenderer.lastScaledPlanetRadius();
        Vector3f c = model.transformPosition(0.0F, 0.0F, 0.0F, new Vector3f());
        Vector3f n = model.transformDirection(0.0F, 1.0F, 0.0F, new Vector3f()).normalize();
        double distance = c.length();
        double alpha = Math.asin(radius / distance);
        int w = off.w();
        int h = off.h();
        double pixel = Math.acos(Math.min(1.0, ray(inverse, 0.0, 0.0).dot(ray(inverse, 0.0, 2.0 / h))));
        int behind = 0;
        int behindChanged = 0;
        int front = 0;
        int frontChanged = 0;
        int sky = 0;
        int skyChanged = 0;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int i = y * w + x;
                if (differs(off.px()[i], offAgain.px()[i])) {
                    continue;
                }
                Vector3f d = ray(inverse, (x + 0.5) / w * 2.0 - 1.0, 1.0 - (y + 0.5) / h * 2.0);
                double denominator = n.dot(d);
                if (Math.abs(denominator) < 1e-7) {
                    continue;
                }
                double tr = n.dot(c) / denominator;
                if (tr <= 0) {
                    continue;
                }
                double ringRadius = new Vector3f(d).mul((float) tr).sub(c).length() / radius;
                double u = (ringRadius - RingMesh.INNER_RATIO) / (RingMesh.OUTER_RATIO - RingMesh.INNER_RATIO);
                if (u < 0 || u > 1) {
                    continue;
                }
                double along = d.dot(c);
                double theta = Math.acos(Math.max(-1.0, Math.min(1.0, along / distance)));
                boolean changed = differs(off.px()[i], on.px()[i]);
                if (theta < alpha - 3.0 * pixel) {
                    double ts = along - Math.sqrt(Math.max(0.0, along * along - (distance * distance - radius * radius)));
                    if (tr > ts * 1.002) {
                        behind++;
                        behindChanged += changed ? 1 : 0;
                    } else if (tr < ts * 0.998 && opaqueBand(u)) {
                        front++;
                        frontChanged += changed ? 1 : 0;
                    }
                } else if (theta > alpha + 3.0 * pixel && opaqueBand(u)) {
                    sky++;
                    skyChanged += changed ? 1 : 0;
                }
            }
        }
        String detail = String.format(Locale.ROOT, "atrás: %d de %d pixels mudaram; frente: %d de %d; céu (anel opaco fora do disco): %d de %d", behindChanged,
                behind, frontChanged, front, skyChanged, sky);
        SpaceHorizons.LOGGER.info("[AutoTest] SATURNRING {}: {}", name, detail);
        ShipDevtest.check("SATURNRING " + name + " anel atrás do planeta não muda pixel", behind >= 500 && behindChanged == 0, detail);
        ShipDevtest.check("SATURNRING " + name + " anel na frente do planeta muda os pixels", front >= 500 && frontChanged >= 0.8 * front, detail);
    }

    // ---------------------------------------------------------------- um só quadro (a nave voa mesmo com os ticks congelados)

    private static Matrix4f shotViewProjection;
    private static Matrix4f shotModel;
    private static float shotRadius;

    /** Captura o quadro e guarda a geometria do anel do mesmo quadro. */
    static void captureWithGeometry(Minecraft mc) {
        shotViewProjection = RingRenderer.lastViewProjection();
        shotModel = RingRenderer.lastRingModel();
        shotRadius = RingRenderer.lastScaledPlanetRadius();
        ShipSeeDevtest.capture(mc);
    }

    private static boolean magenta(int p) {
        return ((p >> 16) & 0xFF) > 200 && (p & 0xFF) > 200 && ((p >> 8) & 0xFF) < 80;
    }

    /** O anel (pintado de magenta) cobre pelo menos 1% do quadro: sem ele nada no jogo tem essa cor, e a conta não depende de dois quadros. */
    static void checkMarkerVisible(String name, ShipSeeDevtest.Frame frame) {
        int count = 0;
        for (int p : frame.px()) {
            count += magenta(p) ? 1 : 0;
        }
        String detail = String.format(Locale.ROOT, "%d de %d pixels do anel (%.2f%%)", count, frame.px().length, 100.0 * count / frame.px().length);
        SpaceHorizons.LOGGER.info("[AutoTest] SATURNRING {} marcado: {}", name, detail);
        ShipDevtest.check("SATURNRING " + name + " anel no quadro (marcado)", count >= frame.px().length / 100, detail);
    }

    /** Dentro do disco do planeta e com o anel atrás dele: quantos pixels saíram magenta; e, fora do disco, o alinhamento da máscara. */
    static void checkMarkerBehind(String name, ShipSeeDevtest.Frame frame) {
        Matrix4f inverse = new Matrix4f(shotViewProjection).invert();
        Vector3f c = shotModel.transformPosition(0.0F, 0.0F, 0.0F, new Vector3f());
        Vector3f n = shotModel.transformDirection(0.0F, 1.0F, 0.0F, new Vector3f()).normalize();
        double distance = c.length();
        double alpha = Math.asin(shotRadius / distance);
        int w = frame.w();
        int h = frame.h();
        double pixel = Math.acos(Math.min(1.0, ray(inverse, 0.0, 0.0).dot(ray(inverse, 0.0, 2.0 / h))));
        int behind = 0;
        int behindDrawn = 0;
        int sky = 0;
        int skyDrawn = 0;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                Vector3f d = ray(inverse, (x + 0.5) / w * 2.0 - 1.0, 1.0 - (y + 0.5) / h * 2.0);
                double tr = n.dot(c) / n.dot(d);
                if (!(tr > 0)) {
                    continue;
                }
                double u = (new Vector3f(d).mul((float) tr).sub(c).length() / shotRadius - RingMesh.INNER_RATIO)
                        / (RingMesh.OUTER_RATIO - RingMesh.INNER_RATIO);
                if (u < 0 || u > 1) {
                    continue;
                }
                double along = d.dot(c);
                double theta = Math.acos(Math.max(-1.0, Math.min(1.0, along / distance)));
                boolean drawn = magenta(frame.px()[y * w + x]);
                if (theta < alpha - 3.0 * pixel) {
                    double ts = along - Math.sqrt(Math.max(0.0, along * along - (distance * distance - (double) shotRadius * shotRadius)));
                    if (tr > ts * 1.002) {
                        behind++;
                        behindDrawn += drawn ? 1 : 0;
                    }
                } else if (theta > alpha + 3.0 * pixel && opaqueBand(u)) {
                    sky++;
                    skyDrawn += drawn ? 1 : 0;
                }
            }
        }
        String detail = String.format(Locale.ROOT, "atrás: anel desenhado em %d de %d pixels; céu (anel opaco fora do disco): %d de %d", behindDrawn, behind,
                skyDrawn, sky);
        SpaceHorizons.LOGGER.info("[AutoTest] SATURNRING {}: {}", name, detail);
        ShipDevtest.check("SATURNRING " + name + " anel atrás do planeta não é desenhado", behind >= 500 && behindDrawn == 0 && skyDrawn >= 0.8 * sky,
                detail);
    }

    private static Vector3f ray(Matrix4f inverse, double ndcX, double ndcY) {
        Vector4f p = inverse.transform(new Vector4f((float) ndcX, (float) ndcY, 0.5F, 1.0F));
        return new Vector3f(p.x / p.w, p.y / p.w, p.z / p.w).normalize();
    }

    /** A sombra do planeta no anel: pixels que mudam ao ligá-la, com os anéis ligados nos dois quadros. */
    static void checkShadow(ShipSeeDevtest.Frame off, ShipSeeDevtest.Frame on, ShipSeeDevtest.Frame offAgain) {
        int changed = 0;
        int darker = 0;
        int n = off.px().length;
        for (int i = 0; i < n; i++) {
            if (!differs(off.px()[i], offAgain.px()[i]) && differs(off.px()[i], on.px()[i])) {
                changed++;
                darker += brightness(on.px()[i]) < brightness(off.px()[i]) ? 1 : 0;
            }
        }
        String detail = String.format(Locale.ROOT, "%d de %d pixels mudam com a sombra (%.2f%%), %d mais escuros", changed, n, 100.0 * changed / n, darker);
        SpaceHorizons.LOGGER.info("[AutoTest] SATURNRING sombra: {}", detail);
        ShipDevtest.check("SATURNRING sombra do planeta escurece o anel", changed >= n / 500 && darker >= 0.95 * changed, detail);
    }

    private static int brightness(int p) {
        return ((p >> 16) & 0xFF) + ((p >> 8) & 0xFF) + (p & 0xFF);
    }

    /**
     * Um relógio para olhar Saturno de Encélado: o observador pelo menos ~17° fora do plano dos anéis e com Saturno em fase parcial (o lado
     * iluminado de frente o bastante para se ver, e a sombra do planeta caindo ao lado do disco).
     */
    static long enceladusClock(Minecraft mc) {
        long now = (long) SpaceClock.ticks(mc.level);
        double[] saturn = new double[3];
        double[] moon = new double[3];
        double[] normal = new double[3];
        double[] sun = new double[3];
        for (long clock = now; clock < now + 800_000; clock += 100) {
            SolarSystem.SATURN.positionAt(clock, saturn);
            SolarSystem.ENCELADUS.positionAt(clock, moon);
            RingRenderer.normalInSpace(clock, normal);
            double[] rel = {moon[0] - saturn[0], moon[1] - saturn[1], moon[2] - saturn[2]};
            double side = dot(rel, normal) / Math.sqrt(dot(rel, rel));
            if (Math.abs(side) < 0.3) {
                continue;
            }
            double[] d = new double[3];
            SpaceDimension.fromSpace(moon[0], moon[1], moon[2], d);
            SkyObserver observer = SkyObserver.forSpace(clock, d[0], d[1], d[2]);
            observer.sunFor(SolarSystem.SATURN, sun);
            BodySky.Apparent a = observer.apparent(SolarSystem.SATURN);
            double phase = -(sun[0] * a.x() + sun[1] * a.y() + sun[2] * a.z()) / Math.sqrt(a.x() * a.x() + a.y() * a.y() + a.z() * a.z());
            if (phase < 0.35 || phase > 0.7) {
                continue;
            }
            SpaceHorizons.LOGGER.info("[AutoTest] SATURNRING Encélado: relógio {}, seno da latitude no anel={}, cosseno da fase={}", clock,
                    String.format(Locale.ROOT, "%.3f", side), String.format(Locale.ROOT, "%.3f", phase));
            return clock;
        }
        throw new AssertionError("saturnring: nenhum relógio bom para olhar Saturno de Encélado");
    }
}
