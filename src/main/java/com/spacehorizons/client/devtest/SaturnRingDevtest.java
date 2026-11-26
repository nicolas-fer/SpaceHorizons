package com.spacehorizons.client.devtest;

import com.spacehorizons.SpaceHorizons;
import com.spacehorizons.client.space.RingMesh;
import com.spacehorizons.client.space.RingRenderer;
import com.spacehorizons.planet.Planets;
import com.spacehorizons.space.SolarSystem;
import com.spacehorizons.space.SpaceDimension;

import net.minecraft.client.Minecraft;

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
        int[] aPixels = before.px();
        int[] bPixels = after.px();
        int changed = 0;
        int n = Math.min(aPixels.length, bPixels.length);
        for (int i = 0; i < n; i++) {
            int a = aPixels[i];
            int b = bPixels[i];
            int dr = Math.abs(((a >> 16) & 0xFF) - ((b >> 16) & 0xFF));
            int dg = Math.abs(((a >> 8) & 0xFF) - ((b >> 8) & 0xFF));
            int db = Math.abs((a & 0xFF) - (b & 0xFF));
            if (dr + dg + db > 18) {
                changed++;
            }
        }
        SpaceHorizons.LOGGER.info("[AutoTest] SATURNRING {}: {} pixels alterados", name, changed);
        ShipDevtest.check("SATURNRING " + name + " visível", changed > 0, "pixels=" + changed);
    }
}
