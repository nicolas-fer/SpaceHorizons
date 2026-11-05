package com.spacehorizons.client.devtest;

import java.lang.management.BufferPoolMXBean;
import java.lang.management.ManagementFactory;
import java.util.Arrays;
import java.util.Locale;

import com.spacehorizons.SpaceHorizons;

import net.minecraft.client.Minecraft;
import net.minecraft.server.MinecraftServer;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Tempo real entre quadros, só no autoteste. O {@code mc.getFps()} conta o último segundo e esconde as paradas; aqui saem a média e os percentis de cada janela, com o tempo de desenho no processador (do começo ao
 * fim do quadro, sem a espera da placa na troca de buffers), os ticks do servidor e a memória. Roda na thread da janela, que é a mesma dos quadros e dos ticks do cliente.
 */
final class FrameProbe {
    private static final String TAG = "[AUTOTEST] FRAMES ";
    /** Oito minutos a 274 fps: mais do que qualquer janela medida. */
    private static final int CAPACITY = 1 << 17;
    private static final long[] INTERVALS = new long[CAPACITY];

    private static boolean registered;
    private static int count;
    private static long lastFrame;
    private static long frameStart;
    private static long drawTotal;
    private static int periodTicks;

    private FrameProbe() {
    }

    static void begin() {
        if (!registered) {
            registered = true;
            NeoForge.EVENT_BUS.addListener(RenderFrameEvent.Pre.class, e -> frameStart = System.nanoTime());
            NeoForge.EVENT_BUS.addListener(RenderFrameEvent.Post.class, e -> onFrameEnd());
        }
        count = 0;
        drawTotal = 0;
    }

    /** Uma linha a cada {@code ticks} ticks do cliente, para ver o voo inteiro por trechos. */
    static void logEvery(int ticks) {
        begin();
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, e -> {
            if (++periodTicks >= ticks) {
                periodTicks = 0;
                report(Minecraft.getInstance(), "voo");
                begin();
            }
        });
    }

    private static void onFrameEnd() {
        long now = System.nanoTime();
        if (lastFrame != 0 && count < CAPACITY) {
            INTERVALS[count++] = now - lastFrame;
            drawTotal += now - frameStart;
        }
        lastFrame = now;
    }

    static void report(Minecraft mc, String label) {
        if (count < 2) {
            SpaceHorizons.LOGGER.info(TAG + "{}: {} quadros, nada para medir", label, count);
            return;
        }
        long[] sorted = Arrays.copyOf(INTERVALS, count);
        Arrays.sort(sorted);
        long total = 0;
        int over33 = 0;
        int over100 = 0;
        for (long interval : sorted) {
            total += interval;
            if (interval > 33_000_000L) {
                over33++;
            }
            if (interval > 100_000_000L) {
                over100++;
            }
        }
        SpaceHorizons.LOGGER.info(TAG + "{}: {} fps; quadro p50 {} ms, p95 {}, p99 {}, pior {}; {} quadros acima de 33 ms, {} acima de 100 ms; desenho {} ms; {} quadros; {}; {}; {}", label,
                String.format(Locale.ROOT, "%.1f", count / (total / 1.0e9)), ms(percentile(sorted, 0.50)), ms(percentile(sorted, 0.95)), ms(percentile(sorted, 0.99)), ms(sorted[count - 1]), over33, over100,
                ms(drawTotal / count), count, where(mc), server(mc), memory());
    }

    private static long percentile(long[] sorted, double fraction) {
        return sorted[Math.min(sorted.length - 1, (int) (sorted.length * fraction))];
    }

    private static String ms(long nanos) {
        return String.format(Locale.ROOT, "%.1f", nanos / 1.0e6);
    }

    private static String where(Minecraft mc) {
        if (mc.level == null || mc.player == null) {
            return "fora do mundo";
        }
        return String.format(Locale.ROOT, "dim %s y %d janela %dx%d", mc.level.dimension().identifier().getPath(), (int) mc.player.getY(), mc.getWindow().getWidth(), mc.getWindow().getHeight());
    }

    /** Os últimos 100 ticks: média e pior. É o trabalho de cada tick, sem a espera até o próximo. */
    private static String server(Minecraft mc) {
        MinecraftServer server = mc.getSingleplayerServer();
        if (server == null) {
            return "sem servidor";
        }
        long sum = 0;
        long worst = 0;
        long[] times = server.getTickTimesNanos();
        for (long time : times) {
            sum += time;
            worst = Math.max(worst, time);
        }
        return "tick do servidor " + ms(sum / times.length) + " ms, pior " + ms(worst);
    }

    private static String memory() {
        Runtime runtime = Runtime.getRuntime();
        long direct = 0;
        for (BufferPoolMXBean pool : ManagementFactory.getPlatformMXBeans(BufferPoolMXBean.class)) {
            if ("direct".equals(pool.getName())) {
                direct = pool.getMemoryUsed();
            }
        }
        return "heap " + (runtime.totalMemory() - runtime.freeMemory()) / (1024 * 1024) + " de " + runtime.maxMemory() / (1024 * 1024) + " MB, direto " + direct / (1024 * 1024) + " MB";
    }
}
