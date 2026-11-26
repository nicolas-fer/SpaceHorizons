package com.spacehorizons.client.devtest;

import java.util.Locale;

import org.joml.Quaternionf;

import com.spacehorizons.SpaceHorizons;
import com.spacehorizons.client.space.BodySky;
import com.spacehorizons.client.space.SkyObserver;
import com.spacehorizons.planet.Planets;
import com.spacehorizons.space.SolarSystem;
import com.spacehorizons.space.SpaceClock;

import net.minecraft.client.Minecraft;

/**
 * Medições do cenário {@code skydiscs} (F1, rodada 5): os discos provisórios de Vênus e Mercúrio no céu. Acha o relógio em que o planeta é estrela
 * vespertina vista da Terra (sol logo abaixo do horizonte e o planeta acima dele), aponta a câmera para a direção esperada do corpo (a de
 * {@link SkyObserver#apparent}), tira o quadro com os discos desligados ({@code PlanetDisc.setEnabled(false)}) e com eles e confere que o que
 * mudou no quadro está onde o disco devia estar, com o tamanho dele (caixa e centro medidos contra os calculados da mesma câmera).
 */
final class SkyDiscDevtest {
    private static final String TAG = "[AUTOTEST] SKYDISC ";

    private SkyDiscDevtest() {
    }

    /** O relógio de uma estrela vespertina: sol entre {@code sunMinDeg} e {@code sunMaxDeg} de altura e o planeta o mais alto possível (mínimo {@code minAltDeg}); -1 se não há. */
    static long eveningClock(Minecraft mc, SolarSystem.Body planet, double sunMinDeg, double sunMaxDeg, double minAltDeg) {
        double x = mc.player.getX();
        double y = mc.player.getY();
        double z = mc.player.getZ();
        long best = -1;
        double bestAlt = minAltDeg;
        double[] sun = new double[3];
        // diagnóstico da procura: quantos instantes caíram na faixa do sol e a maior altura vista neles
        int inRange = 0;
        double highest = -90.0;
        SpaceHorizons.LOGGER.info("{}procura {}: jogador ({}, {}, {}) dim {} voando {} forma {}", TAG, planet.planet().id().getPath(), x, y, z,
                mc.level.dimension().identifier(), mc.player.getAbilities().flying, com.spacehorizons.planet.geometry.WorldShape.current());
        for (long clock = 0; clock < 400_000; clock += 20) {
            SkyObserver observer = SkyObserver.forPlanet(SolarSystem.EARTH, clock, x, y, z);
            observer.sun(sun);
            double sunAlt = Math.toDegrees(Math.asin(sun[1]));
            if (sunAlt < sunMinDeg || sunAlt > sunMaxDeg) {
                continue;
            }
            BodySky.Apparent a = observer.apparent(planet);
            double alt = Math.toDegrees(Math.asin(a.y() / Math.sqrt(a.x() * a.x() + a.y() * a.y() + a.z() * a.z())));
            inRange++;
            highest = Math.max(highest, alt);
            if (alt > bestAlt) {
                bestAlt = alt;
                best = clock;
            }
        }
        SpaceHorizons.LOGGER.info("{}procura {}: {} instantes com o sol na faixa, maior altura {} graus", TAG, planet.planet().id().getPath(), inRange,
                String.format(Locale.ROOT, "%.1f", highest));
        SpaceHorizons.LOGGER.info("{}estrela vespertina {}: relógio {} (altura {} graus)", TAG, planet.planet().id().getPath(), best, String.format(Locale.ROOT, "%.1f", bestAlt));
        return best;
    }

    /** A altura (graus) de {@code body} acima do horizonte de quem está no chão agora. */
    static double altitude(Minecraft mc, SolarSystem.Body body) {
        BodySky.Apparent a = observer(mc).apparent(body);
        return Math.toDegrees(Math.asin(a.y() / Math.sqrt(a.x() * a.x() + a.y() * a.y() + a.z() * a.z())));
    }

    /**
     * O relógio em que {@code body} aparece mais cheio de onde o jogador está (o sol atrás de quem olha), entre os relógios em que ele fica a pelo
     * menos {@code minAltDeg} acima do horizonte (mudar o relógio também gira o chão de quem olha).
     */
    static long litClock(Minecraft mc, SolarSystem.Body body, double minAltDeg) {
        long best = 0;
        double bestLit = -2.0;
        double[] sun = new double[3];
        for (long clock = 0; clock < 400_000; clock += 200) {
            SkyObserver observer = SkyObserver.of(mc.level, mc.player.getX(), mc.player.getY(), mc.player.getZ(), clock).orElseThrow();
            observer.sunFor(body, sun);
            BodySky.Apparent a = observer.apparent(body);
            double length = Math.sqrt(a.x() * a.x() + a.y() * a.y() + a.z() * a.z());
            if (Math.toDegrees(Math.asin(a.y() / length)) < minAltDeg) {
                continue;
            }
            double lit = -(sun[0] * a.x() + sun[1] * a.y() + sun[2] * a.z()) / length;
            if (lit > bestLit) {
                bestLit = lit;
                best = clock;
            }
        }
        SpaceHorizons.LOGGER.info("{}{} mais cheio: relógio {} (cosseno da fase {})", TAG, body.planet().id().getPath(), best, String.format(Locale.ROOT, "%.3f", bestLit));
        return best;
    }

    /** Aponta a câmera para a direção aparente de {@code planet} (do observador do quadro). */
    static void aim(Minecraft mc, SolarSystem.Body planet) {
        SkyObserver observer = observer(mc);
        BodySky.Apparent a = observer.apparent(planet);
        ShipSeeDevtest.aim(mc, new double[] {a.x(), a.y(), a.z()}, 0.0, 0.0);
    }

    private static SkyObserver observer(Minecraft mc) {
        return SkyObserver.of(mc.level, mc.player.getX(), mc.player.getY(), mc.player.getZ(), SpaceClock.ticks(mc.level)).orElseThrow();
    }

    /** Compara o que mudou entre o quadro sem discos e com eles com o disco esperado de {@code planet}. */
    static void evaluate(Minecraft mc, String name, SolarSystem.Body planet, ShipSeeDevtest.Frame base, ShipSeeDevtest.Frame with) {
        SkyObserver observer = observer(mc);
        BodySky.Apparent a = observer.apparent(planet);
        int w = with.w();
        int h = with.h();
        double fov = Math.toRadians(mc.options.fov().get());
        float m11 = (float) (1.0 / Math.tan(fov / 2.0));
        float m00 = m11 * h / w;
        Quaternionf camera = ShipSeeDevtest.cameraRotation(mc);
        double[] center = ShipSeeDevtest.project(new double[] {a.x(), a.y(), a.z()}, camera, m00, m11, w, h);
        double distance = Math.sqrt(a.x() * a.x() + a.y() * a.y() + a.z() * a.z());
        double radiusPx = a.angularRadius() * (h / 2.0) / Math.tan(fov / 2.0);
        String head = String.format(Locale.ROOT, "%s: a %.0f blocos, raio aparente %.2f graus (%.1f px)", name, distance, Math.toDegrees(a.angularRadius()), radiusPx);
        if (center == null) {
            ShipDevtest.check("SKYDISC " + name + ": o planeta está à frente da câmera", false, head);
            return;
        }
        double half = Math.max(radiusPx * 1.15, 4.0) + 8.0;
        ShipSeeDevtest.Box region = new ShipSeeDevtest.Box(center[0] - half, center[1] - half, center[0] + half, center[1] + half, 0, center[0], center[1]);
        // o maior componente conexo: um pixel solto fora do disco (visto em a1_venus_terra_entardecer: o disco certo e a caixa alargada por um pixel) não conta
        ShipSeeDevtest.Box measured = ShipSeeDevtest.diffLargest(base, with, 40, region);
        if (measured == null) {
            ShipDevtest.check("SKYDISC " + name + ": o disco aparece no quadro", false, head + String.format(Locale.ROOT, "; esperado o centro em (%.0f, %.0f) e nada mudou", center[0], center[1]));
            return;
        }
        if (measured.minX() < center[0] - radiusPx * 1.1 - 6.0 || measured.maxX() > center[0] + radiusPx * 1.1 + 6.0 || measured.minY() < center[1] - radiusPx * 1.1 - 6.0
                || measured.maxY() > center[1] + radiusPx * 1.1 + 6.0) {
            logStrays(name, base, with, region, center, radiusPx * 1.1 + 6.0);
        }
        double dx = measured.centerX() - center[0];
        double dy = measured.centerY() - center[1];
        SpaceHorizons.LOGGER.info("{}{} | esperado: centro ({}, {}) | medido: centro ({}, {}) caixa {}x{} px, {} pixels | erro do centro ({}, {}) px", TAG, head,
                String.format(Locale.ROOT, "%.1f", center[0]), String.format(Locale.ROOT, "%.1f", center[1]), String.format(Locale.ROOT, "%.1f", measured.centerX()),
                String.format(Locale.ROOT, "%.1f", measured.centerY()), String.format(Locale.ROOT, "%.0f", measured.width()), String.format(Locale.ROOT, "%.0f", measured.height()),
                measured.count(), String.format(Locale.ROOT, "%.1f", dx), String.format(Locale.ROOT, "%.1f", dy));
        ShipDevtest.check("SKYDISC " + name + ": o disco aparece no quadro (pixels que mudaram com os discos ligados)", measured.count() >= 20, head + "; pixels=" + measured.count());
        // a parte iluminada pode ser só um crescente: o centro da caixa medida fica a até 60% do raio + 6 px do esperado e a caixa não passa do disco com o halo
        double tolerance = 0.6 * radiusPx + 6.0;
        double reach = radiusPx * 1.1 + 6.0;
        ShipDevtest.check("SKYDISC " + name + ": o disco está na posição esperada (centro a menos de " + String.format(Locale.ROOT, "%.1f", tolerance) + " px, dentro do disco com o halo)",
                Math.hypot(dx, dy) <= tolerance && measured.minX() >= center[0] - reach && measured.maxX() <= center[0] + reach && measured.minY() >= center[1] - reach
                        && measured.maxY() <= center[1] + reach,
                String.format(Locale.ROOT, "erro do centro (%.1f, %.1f) px; caixa x %.0f..%.0f y %.0f..%.0f contra o centro (%.0f, %.0f) e alcance %.1f px", dx, dy, measured.minX(),
                        measured.maxX(), measured.minY(), measured.maxY(), center[0], center[1], reach));
    }

    /** Diagnóstico: os pixels que mudaram fora do alcance do disco (quem alarga a caixa), com a diferença de cor e o que havia nos dois quadros. */
    private static void logStrays(String name, ShipSeeDevtest.Frame base, ShipSeeDevtest.Frame with, ShipSeeDevtest.Box region, double[] center, double reach) {
        int n = 0;
        for (int y = (int) Math.max(0, Math.floor(region.minY())); y <= Math.min(with.h() - 1, Math.ceil(region.maxY())) && n < 40; y++) {
            for (int x = (int) Math.max(0, Math.floor(region.minX())); x <= Math.min(with.w() - 1, Math.ceil(region.maxX())) && n < 40; x++) {
                if (Math.abs(x - center[0]) <= reach && Math.abs(y - center[1]) <= reach) {
                    continue;
                }
                int a = base.px()[y * base.w() + x];
                int b = with.px()[y * with.w() + x];
                int d = Math.abs((a & 0xFF) - (b & 0xFF)) + Math.abs(((a >> 8) & 0xFF) - ((b >> 8) & 0xFF)) + Math.abs(((a >> 16) & 0xFF) - ((b >> 16) & 0xFF));
                if (d > 40) {
                    n++;
                    SpaceHorizons.LOGGER.info("{}{} fora do alcance: ({}, {}) diferença {} sem discos {} com discos {}", TAG, name, x, y, d, Integer.toHexString(a), Integer.toHexString(b));
                }
            }
        }
    }

    /** O planeta onde o jogador está (Terra no mundo do teste) para a altura do chão do observador. */
    static double earthSeaLevel() {
        return Planets.EARTH.seaLevel();
    }
}
