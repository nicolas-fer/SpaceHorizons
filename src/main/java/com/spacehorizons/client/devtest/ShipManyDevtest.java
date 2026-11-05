package com.spacehorizons.client.devtest;

import java.util.Locale;

import com.spacehorizons.SpaceHorizons;
import com.spacehorizons.ship.ShipChunkTickets;
import com.spacehorizons.ship.ShipFlightTicker;
import com.spacehorizons.ship.ShipYard;

import net.minecraft.client.Minecraft;
import net.minecraft.world.level.Level;

/**
 * Só em dev (autoteste, cenário {@code shipmany}): lê do servidor integrado o tempo de tick com N naves de voo, para decidir o limite de naves
 * ativas por servidor. O roteiro em si fica em {@code AutoTest.shipManyScenario}.
 */
final class ShipManyDevtest {
    private static final String TAG = "[AUTOTEST] ";

    private ShipManyDevtest() {
    }

    /** Uma linha {@code SHIPMANY}: naves, naves com voo vivo, tick do servidor (média e máximo das últimas 100 amostras), do estaleiro e do overworld, chunks seguradas. */
    static void log(Minecraft mc, int expected) {
        String line = ShipDevtest.onServer(mc, srv -> {
            long[] all = srv.getTickTimesNanos().clone();
            StringBuilder sb = new StringBuilder();
            sb.append(String.format(Locale.ROOT, "tick(servidor)=%.2f ms (máx %.2f)", avg(all), max(all)));
            long[] yt = srv.getTickTime(ShipYard.DIMENSION);
            if (yt != null) {
                sb.append(String.format(Locale.ROOT, " | tick(estaleiro)=%.3f ms (máx %.3f)", avg(yt), max(yt)));
            }
            long[] ot = srv.getTickTime(Level.OVERWORLD);
            if (ot != null) {
                sb.append(String.format(Locale.ROOT, " | tick(overworld)=%.2f ms", avg(ot)));
            }
            sb.append(" | voos vivos=").append(ShipFlightTicker.liveAll().size()).append(" | seguradas=").append(ShipChunkTickets.held());
            return sb.toString();
        });
        SpaceHorizons.LOGGER.info(TAG + "SHIPMANY n={} {} (custo por nave = (tick desta linha - tick de n=0) / n)", expected, line);
    }

    private static double avg(long[] nanos) {
        double sum = 0.0;
        for (long n : nanos) {
            sum += n;
        }
        return sum / nanos.length / 1.0e6;
    }

    private static double max(long[] nanos) {
        long m = 0L;
        for (long n : nanos) {
            m = Math.max(m, n);
        }
        return m / 1.0e6;
    }
}
