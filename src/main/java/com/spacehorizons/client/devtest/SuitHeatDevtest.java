package com.spacehorizons.client.devtest;

import java.util.Locale;

import com.spacehorizons.SpaceHorizons;
import com.spacehorizons.planet.Planets;
import com.spacehorizons.survival.suit.SuitGear;
import com.spacehorizons.survival.suit.SuitSetup;

import net.minecraft.client.Minecraft;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Só em dev: as conferências do autoteste {@code -PshOnly=suitheat} (o roteiro fica no fim do AutoTest): F2 dos planetas distantes, rodada 2.
 * O traje térmico contra o calor: o dano de calor sem ele (traje espacial comum) em Mercúrio de dia e em Vênus, e NENHUM dano em 20 minutos
 * (24.000 ticks) de dia em Mercúrio com ele. A contagem é do SERVIDOR, tick a tick (com o servidor atrasado os ticks do cliente não valem).
 */
final class SuitHeatDevtest {
    private static final String TAG = "[AUTOTEST] SUITHEAT ";
    private static int passed;
    private static int failed;

    private static boolean registered;
    private static volatile boolean watching;
    private static volatile long ticks;
    private static volatile int hits;
    private static volatile double lost;
    private static volatile String lastType = "";
    private static volatile boolean alive = true;
    private static float lastHealth = Float.NaN;

    private SuitHeatDevtest() {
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

    private static String f(double v) {
        return String.format(Locale.ROOT, "%.2f", v);
    }

    /** Zera os contadores e começa a observar o jogador no servidor (a partir do próximo tick). */
    static void start(Minecraft mc) {
        MinecraftServer server = mc.getSingleplayerServer();
        if (server == null) {
            return;
        }
        server.execute(() -> {
            ticks = 0;
            hits = 0;
            lost = 0.0;
            lastType = "";
            alive = true;
            lastHealth = Float.NaN;
            watching = true;
            if (!registered) {
                registered = true;
                NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class, e -> sample(e.getServer()));
            }
        });
    }

    static void stop() {
        watching = false;
    }

    static long ticks() {
        return ticks;
    }

    static int hits() {
        return hits;
    }

    /** O tipo (msgId) do último dano observado; vazio se nenhum. */
    static String lastType() {
        return lastType;
    }

    private static void sample(MinecraftServer server) {
        if (!watching || server.getPlayerList().getPlayers().isEmpty()) {
            return;
        }
        ServerPlayer player = server.getPlayerList().getPlayers().get(0);
        ticks++;
        alive = player.isAlive();
        float health = player.getHealth();
        if (!Float.isNaN(lastHealth) && health < lastHealth - 1.0e-4F) {
            hits++;
            lost += lastHealth - health;
            DamageSource source = player.getLastDamageSource();
            lastType = source == null ? "?" : source.getMsgId();
        }
        lastHealth = health;
    }

    /** O que o servidor mediu desde {@link #start}: ticks, golpes de dano, vida perdida, o tipo do último dano e se o jogador vive. */
    static String report() {
        return "ticks do servidor=" + ticks + ", golpes de dano=" + hits + ", vida perdida=" + f(lost) + ", último dano=" + (lastType.isEmpty() ? "nenhum" : lastType)
                + ", vivo=" + alive;
    }

    /** Sem o traje térmico (traje espacial comum) o calor fere, e o dano é o do tipo {@code heat}. */
    static void checkHurt(String name) {
        check(name + "_dano_de_calor_sem_o_traje_termico", hits > 0 && lost > 0.0 && "spacehorizons_heat".equals(lastType), report());
    }

    /** Com o traje térmico completo: nenhum golpe de dano em toda a observação, e a observação durou ao menos {@code minTicks} ticks do servidor. */
    static void checkSafe(String name, long minTicks) {
        check(name + "_nenhum_dano_com_o_traje_termico", hits == 0 && lost == 0.0 && alive && ticks >= minTicks,
                report() + " (mínimo de " + minTicks + " ticks)");
    }

    /** O traje que o jogador veste: quantas peças do térmico e do espacial (térmico vale como espacial) o servidor enxerga. */
    static void checkGear(Minecraft mc, String name, int thermalPieces, int spacePieces) {
        MinecraftServer server = mc.getSingleplayerServer();
        if (server == null) {
            return;
        }
        ServerPlayer player = server.getPlayerList().getPlayer(mc.player.getUUID());
        int[] seen = server.submit(() -> new int[] {SuitGear.thermalPiecesOf(player).count(), SuitGear.piecesOf(player).count()}).join();
        check(name + "_pecas_vestidas", seen[0] == thermalPieces && seen[1] == spacePieces,
                "térmicas=" + seen[0] + " (esperado " + thermalPieces + "), de traje=" + seen[1] + " (esperado " + spacePieces + ")");
    }

    /** A temperatura do ambiente no ponto do jogador, no relógio atual: a declarada no planeta, seguindo o sol. */
    static void checkAmbient(Minecraft mc, String name, double expected, double tolerance) {
        MinecraftServer server = mc.getSingleplayerServer();
        if (server == null) {
            return;
        }
        ServerPlayer player = server.getPlayerList().getPlayer(mc.player.getUUID());
        double celsius = server.submit(() -> SuitSetup.ambientCelsius(player.level(), player.getX(), player.getZ())).join();
        check(name + "_temperatura_do_ambiente", Math.abs(celsius - expected) <= tolerance,
                "no planeta " + Planets.forLevel(mc.level).map(p -> p.id().getPath()).orElse("?") + ": " + f(celsius) + " °C (esperado " + f(expected) + " ± " + f(tolerance) + ")");
    }
}
