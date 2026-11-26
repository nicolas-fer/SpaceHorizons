package com.spacehorizons.client.devtest;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.Locale;

import javax.imageio.ImageIO;

import com.spacehorizons.SpaceHorizons;
import com.spacehorizons.client.space.BodySky;
import com.spacehorizons.client.space.SkyObserver;
import com.spacehorizons.client.space.SpaceSun;
import com.spacehorizons.content.ModBlocks;
import com.spacehorizons.moonbase.machine.MoonBlockEntity;
import com.spacehorizons.planet.geometry.PlanetGeometries;
import com.spacehorizons.space.SolarSystem;
import com.spacehorizons.space.SunModel;
import com.spacehorizons.space.eclipse.Eclipses;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Autoteste "eclipse" (K3, docs/PLANO_ECLIPSES.md): em Io, o relógio parado em quatro instantes de um eclipse de Júpiter (antes,
 * penumbra, umbra, depois). Confere os pixels do sol no meio do quadro mirando o sol, o brilho do chão e o painel solar.
 */
final class EclipseDevtest {
    private static final String TAG = "[AUTOTEST] ECLIPSE ";
    /** Raio (graus) do círculo no meio do quadro onde se contam os pixels do sol: maior que o núcleo do SunDisc, menor que Júpiter. */
    private static final double SUN_WINDOW_DEGREES = 8.0;

    private static int passed;
    private static int failed;
    private static long tBefore;
    private static long tPenumbra;
    private static long tUmbraEdge;
    private static long tUmbra;
    private static long tAfter;
    private static int sunBefore = -1;
    private static double groundBefore = -1.0;
    private static double groundPenumbra = -1.0;
    private static double groundUmbra = -1.0;
    private static BlockPos panel;
    private static int energyMark;

    private EclipseDevtest() {
    }

    static void reset() {
        passed = 0;
        failed = 0;
        sunBefore = -1;
        groundBefore = -1.0;
        groundPenumbra = -1.0;
        groundUmbra = -1.0;
        panel = null;
    }

    /** Acha com {@link Eclipses} os instantes do primeiro eclipse de Io depois do tick 20.000. */
    static void computeTimes(Minecraft mc) {
        long t = 20_000;
        while (t < 600_000 && fraction(t) >= 1.0) {
            t += 10;
        }
        long firstContact = t;
        tPenumbra = -1;
        double nearest = Double.MAX_VALUE;
        while (t < 600_000 && fraction(t) > 0.0) {
            if (Math.abs(fraction(t) - 0.45) < nearest) {
                nearest = Math.abs(fraction(t) - 0.45);
                tPenumbra = t;
            }
            t += 10;
        }
        long umbraStart = t;
        while (t < 600_000 && fraction(t) == 0.0) {
            t += 10;
        }
        long umbraEnd = t;
        while (t < 600_000 && fraction(t) < 1.0) {
            t += 10;
        }
        tBefore = firstContact - 6_000;
        tUmbraEdge = umbraStart + 20;
        tUmbra = (umbraStart + umbraEnd) / 2;
        tAfter = t + 6_000;
        SpaceHorizons.LOGGER.info(TAG + "instantes em Io: contato=" + firstContact + " umbra=" + umbraStart + ".." + umbraEnd + " fim=" + t
                + "; antes=" + tBefore + " penumbra=" + tPenumbra + " borda=" + tUmbraEdge + " umbra=" + tUmbra + " depois=" + tAfter);
        double f = fraction(tPenumbra);
        check("instantes", fraction(tBefore) == 1.0 && f > 0.2 && f < 0.7 && fraction(tUmbraEdge) == 0.0 && fraction(tUmbra) == 0.0
                && fraction(tAfter) == 1.0, "frações antes=" + n(fraction(tBefore)) + " penumbra=" + n(f) + " borda=" + n(fraction(tUmbraEdge))
                        + " umbra=" + n(fraction(tUmbra)) + " depois=" + n(fraction(tAfter)));
    }

    /**
     * Leva o jogador ao lado de Io voltado para Júpiter (o (0, 0) fica do outro lado: o eclipse aconteceria abaixo do horizonte): o ponto em
     * que o menor sol dos instantes do teste é o mais alto.
     */
    static void gotoSunnySide(Minecraft mc) {
        double[] out = new double[3];
        double[] sun = new double[3];
        double best = -2.0;
        int bestX = 0;
        int bestZ = 0;
        for (int lat = -60; lat <= 60; lat += 5) {
            for (int lon = -180; lon < 180; lon += 5) {
                double a = Math.toRadians(lat);
                double o = Math.toRadians(lon);
                PlanetGeometries.of(SolarSystem.IO.planet()).fromDirection(Math.cos(a) * Math.cos(o), Math.sin(a), Math.cos(a) * Math.sin(o), out);
                int x = (int) Math.floor(out[1]);
                int z = (int) Math.floor(out[2]);
                double lowest = 2.0;
                for (long t : new long[] {tBefore, tPenumbra, tUmbra, tAfter}) {
                    SunModel.localDirection(SolarSystem.IO, x, z, t, sun);
                    lowest = Math.min(lowest, sun[1]);
                }
                if (lowest > best) {
                    best = lowest;
                    bestX = x;
                    bestZ = z;
                }
            }
        }
        check("ponto_com_o_sol_no_ceu", best > 0.3, "x=" + bestX + " z=" + bestZ + " menor altura do sol nos instantes="
                + n(Math.toDegrees(Math.asin(Math.min(1.0, best)))) + " graus");
        mc.player.connection.sendCommand("spacehorizons goto io " + bestX + " " + bestZ);
    }

    private static double fraction(long ticks) {
        return Eclipses.sunVisibleFraction(SolarSystem.IO, ticks);
    }

    static void setTime(Minecraft mc, String phase) {
        long ticks = switch (phase) {
            case "before" -> tBefore;
            case "penumbra" -> tPenumbra;
            case "edge" -> tUmbraEdge;
            case "umbra" -> tUmbra;
            default -> tAfter;
        };
        mc.player.connection.sendCommand("time set " + ticks);
    }

    /** Registra o céu do instante: relógio do cliente, fração, altura do sol e distância angular ao centro de Júpiter. */
    static void logSky(Minecraft mc, String phase) {
        double clock = SpaceSun.clock(mc.level);
        double[] sun = sun(mc);
        String jupiter = SkyObserver.of(mc.level, mc.player.getX(), mc.player.getY(), mc.player.getZ(), clock).map(observer -> {
            BodySky.Apparent a = observer.apparent(SolarSystem.JUPITER);
            double dot = a.x() * sun[0] + a.y() * sun[1] + a.z() * sun[2];
            return "sol a " + n(Math.toDegrees(Math.acos(Math.max(-1.0, Math.min(1.0, dot))))) + " graus do centro de Júpiter (raio "
                    + n(Math.toDegrees(a.angularRadius())) + "), Júpiter a " + n(Math.toDegrees(Math.asin(a.y()))) + " graus de altura";
        }).orElse("sem observador");
        SpaceHorizons.LOGGER.info(TAG + phase + ": relógio=" + n(clock) + " fração=" + n(Eclipses.sunVisibleFraction(SolarSystem.IO, clock))
                + " altura do sol=" + n(Math.toDegrees(Math.asin(sun[1]))) + " graus; " + jupiter);
    }

    private static double[] sun(Minecraft mc) {
        double[] sun = new double[3];
        SunModel.localDirection(SolarSystem.IO, mc.player.getX(), mc.player.getZ(), SpaceSun.clock(mc.level), sun);
        return sun;
    }

    static void lookAtSun(Minecraft mc) {
        double[] sun = sun(mc);
        look(mc, (float) Math.toDegrees(Math.atan2(-sun[0], sun[2])), (float) -Math.toDegrees(Math.asin(Math.max(-1.0, Math.min(1.0, sun[1])))));
    }

    /** Mira o chão 45 graus para baixo, sempre no mesmo rumo. */
    static void lookAtGround(Minecraft mc) {
        look(mc, 0.0F, 45.0F);
    }

    private static void look(Minecraft mc, float yaw, float pitch) {
        mc.player.setYRot(yaw);
        mc.player.setXRot(pitch);
        mc.player.yRotO = yaw;
        mc.player.xRotO = pitch;
    }

    /** Apaga o print de uma rodada anterior, para a medição nunca ler um arquivo velho. */
    static void forgetShot(Minecraft mc, String name) {
        File file = shotFile(mc, name);
        if (file.isFile() && !file.delete()) {
            SpaceHorizons.LOGGER.warn(TAG + "não apagou " + file);
        }
    }

    private static File shotFile(Minecraft mc, String name) {
        return new File(mc.gameDirectory, "screenshots/autotest_" + name + ".png");
    }

    private static BufferedImage read(Minecraft mc, String name) {
        try {
            File file = shotFile(mc, name);
            return file.isFile() ? ImageIO.read(file) : null;
        } catch (IOException e) {
            SpaceHorizons.LOGGER.warn(TAG + "print ilegível " + name, e);
            return null;
        }
    }

    /** Pixels quase brancos do sol num círculo no meio do quadro (a câmera mira o sol); -1 sem print. */
    private static int sunPixels(Minecraft mc, String name) {
        BufferedImage img = read(mc, name);
        if (img == null) {
            return -1;
        }
        int w = img.getWidth();
        int h = img.getHeight();
        double radius = h / 2.0 * Math.tan(Math.toRadians(SUN_WINDOW_DEGREES)) / Math.tan(Math.toRadians(mc.options.fov().get() / 2.0));
        int count = 0;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                if (Math.hypot(x - w / 2.0, y - h / 2.0) > radius) {
                    continue;
                }
                int rgb = img.getRGB(x, y);
                if ((rgb >> 16 & 0xFF) >= 240 && (rgb >> 8 & 0xFF) >= 235 && (rgb & 0xFF) >= 210) {
                    count++;
                }
            }
        }
        return count;
    }

    /** Brilho médio (luma 0..255) do quadro inteiro; -1 sem print. */
    private static double brightness(Minecraft mc, String name) {
        BufferedImage img = read(mc, name);
        if (img == null) {
            return -1.0;
        }
        double sum = 0.0;
        for (int y = 0; y < img.getHeight(); y++) {
            for (int x = 0; x < img.getWidth(); x++) {
                int rgb = img.getRGB(x, y);
                sum += 0.299 * (rgb >> 16 & 0xFF) + 0.587 * (rgb >> 8 & 0xFF) + 0.114 * (rgb & 0xFF);
            }
        }
        return sum / ((double) img.getWidth() * img.getHeight());
    }

    static void checkSunBefore(Minecraft mc) {
        sunBefore = sunPixels(mc, "eclipse_before");
        check("sol_visivel_antes", sunBefore > 20, "pixels do sol=" + sunBefore);
    }

    static void logSunPixels(Minecraft mc, String name) {
        SpaceHorizons.LOGGER.info(TAG + name + ": pixels do sol=" + sunPixels(mc, name));
    }

    static void checkSunHidden(Minecraft mc, String name) {
        int now = sunPixels(mc, name);
        check("sol_escondido_" + name, sunBefore > 20 && now >= 0 && now <= sunBefore / 10.0, "pixels do sol=" + now + " antes=" + sunBefore);
    }

    static void checkSunBack(Minecraft mc) {
        int now = sunPixels(mc, "eclipse_after");
        check("sol_de_volta_depois", now > 20, "pixels do sol=" + now);
    }

    static void measureGround(Minecraft mc, String phase) {
        double value = brightness(mc, "eclipse_chao_" + phase);
        switch (phase) {
            case "before" -> groundBefore = value;
            case "penumbra" -> groundPenumbra = value;
            default -> groundUmbra = value;
        }
        SpaceHorizons.LOGGER.info(TAG + "brilho do chão " + phase + "=" + n(value));
    }

    static void checkGround(Minecraft mc) {
        String detail = "antes=" + n(groundBefore) + " penumbra=" + n(groundPenumbra) + " umbra=" + n(groundUmbra);
        check("chao_escurece", groundUmbra >= 0.0 && groundBefore > groundPenumbra && groundPenumbra > groundUmbra, detail);
        check("chao_umbra_ate_metade", groundUmbra >= 0.0 && groundBefore > 0.0 && groundUmbra <= 0.5 * groundBefore,
                detail + " razão=" + n(groundUmbra / groundBefore));
    }

    private static ServerPlayer player(Minecraft mc) {
        return mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());
    }

    /** Põe um painel solar com uma bateria encostada, atrás de onde o print do chão olha. */
    static void placePanel(Minecraft mc) {
        ServerPlayer player = player(mc);
        panel = mc.getSingleplayerServer().submit(() -> {
            ServerLevel level = player.level();
            int x = player.blockPosition().getX() + 2;
            int z = player.blockPosition().getZ() - 4;
            BlockPos at = new BlockPos(x, level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z), z);
            level.setBlockAndUpdate(at, ModBlocks.SOLAR_PANEL.get().defaultBlockState());
            level.setBlockAndUpdate(at.east(), ModBlocks.BATTERY.get().defaultBlockState());
            return at;
        }).join();
    }

    /** Energia somada do painel e da bateria, e a geração do painel por tick: {energia, geração}; energia -1 sem os blocos. */
    private static int[] readPanel(Minecraft mc) {
        ServerPlayer player = player(mc);
        BlockPos at = panel;
        return mc.getSingleplayerServer().submit(() -> {
            ServerLevel level = player.level();
            if (at != null && level.getBlockEntity(at) instanceof MoonBlockEntity solar
                    && level.getBlockEntity(at.east()) instanceof MoonBlockEntity battery) {
                return new int[] {solar.energy() + battery.energy(), solar.generation()};
            }
            return new int[] {-1, -1};
        }).join();
    }

    static void markEnergy(Minecraft mc) {
        energyMark = readPanel(mc)[0];
    }

    static void checkPanel(Minecraft mc, String phase, boolean generating) {
        int[] now = readPanel(mc);
        int gained = now[0] - energyMark;
        boolean ok = now[0] >= 0 && energyMark >= 0 && (generating ? gained > 0 : gained == 0 && now[1] == 0);
        check("painel_" + phase, ok, "ganhou " + gained + " FE (total " + now[0] + ", geração no último tick " + now[1] + ")");
    }

    static void summary() {
        SpaceHorizons.LOGGER.info(TAG + "RESUMO: " + passed + " verificações passaram, " + failed + " falharam");
    }

    private static String n(double value) {
        return String.format(Locale.ROOT, "%.3f", value);
    }

    private static void check(String name, boolean ok, String detail) {
        if (ok) {
            passed++;
        } else {
            failed++;
        }
        SpaceHorizons.LOGGER.info(TAG + "CHECK " + (ok ? "PASSOU " : "FALHOU ") + name + ": " + detail);
    }
}
