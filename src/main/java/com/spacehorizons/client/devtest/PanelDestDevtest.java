package com.spacehorizons.client.devtest;

import java.util.List;
import java.util.Locale;

import com.spacehorizons.SpaceHorizons;
import com.spacehorizons.client.rocket.RocketPanelModel;
import com.spacehorizons.client.rocket.RocketTelemetryClient;
import com.spacehorizons.rocket.RocketControlPayload;
import com.spacehorizons.rocket.RocketEntity;
import com.spacehorizons.rocket.RocketTelemetryPayload;
import com.spacehorizons.space.SolarSystem;
import com.spacehorizons.space.flight.Planner;

import net.minecraft.client.Minecraft;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * Só em dev: as conferências do autoteste {@code -PshOnly=paineldest} (o roteiro fica no AutoTest): F5 dos planetas distantes, parte A. O painel do
 * foguete percorre Ceres e as luas de Júpiter pela MESMA tecla de destino do jogo (a borda {@code FLAG_NEXT_DESTINATION} do pacote de controle, que o
 * servidor trata em {@code RocketFlightController}), e o cliente lê a telemetria que o servidor devolve: destino, corpo mostrado, plano do primeiro trecho
 * e, nas luas, a rota encadeada Terra → Júpiter → lua.
 */
final class PanelDestDevtest {
    private static final String TAG = "[AUTOTEST] PAINELDEST ";
    private static int passed;
    private static int failed;

    private PanelDestDevtest() {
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

    /** Aperta a tecla de destino: manda ao servidor o pacote de controle com a borda, como o cliente do jogo faz. */
    static void pressNextDestination(Minecraft mc) {
        MinecraftServer server = mc.getSingleplayerServer();
        if (server == null || mc.player == null) {
            return;
        }
        ServerPlayer player = server.getPlayerList().getPlayer(mc.player.getUUID());
        server.execute(() -> {
            RocketEntity rocket = MissionDevtest.rocketOf(player);
            if (rocket != null) {
                rocket.applyControl(new RocketControlPayload(0.0F, 0.0F, 0.0F, 0.0F, (byte) RocketControlPayload.FLAG_NEXT_DESTINATION));
            }
        });
    }

    /** A telemetria que o cliente tem agora: o destino dela deve ser {@code index} e o painel deve mostrar o corpo final da rota. */
    static void checkDestination(Minecraft mc, int index) {
        RocketTelemetryPayload t = RocketTelemetryClient.current();
        Planner.Route route = Planner.routeAt(index);
        String body = route.target().planet().id().getPath();
        if (t == null) {
            check("destino_" + body, false, "sem telemetria no cliente");
            return;
        }
        check("destino_" + body + "_indice", t.marsDestination() == index, "telemetria diz " + t.marsDestination() + ", esperado " + index);
        check("destino_" + body + "_corpo_do_painel",
                RocketPanelModel.destinationBodyKey(t).equals("hud.spacehorizons.rocket.body." + body), RocketPanelModel.destinationBodyKey(t));
        List<RocketPanelModel.Row> rows = RocketPanelModel.marsPlannerRows(t);
        boolean via = !rows.isEmpty() && rows.get(rows.size() - 1).labelKey().equals("hud.spacehorizons.rocket.mars.via_jupiter");
        check("destino_" + body + "_plano", t.marsStatus() == Planner.Status.OK.ordinal() && t.marsDeltaV() > 20.0F && t.marsTransferTicks() > 20_000.0F
                && !Float.isNaN(t.marsTimeToBurn()), "estado " + t.marsStatus() + ", Δv " + f(t.marsDeltaV()) + " b/t, voo " + f(t.marsTransferTicks())
                + " ticks, próxima queima em " + f(t.marsTimeToBurn()));
        check("destino_" + body + "_trecho_via_jupiter", via == route.viaPlanet(), "linha via Júpiter " + via + " (esperado " + route.viaPlanet() + ")");
        if (route.viaPlanet()) {
            Planner first = route.legs().get(0);
            Planner moon = route.legs().get(1);
            SolarSystem.Body parent = route.target().parent();
            check("destino_" + body + "_rota_encadeada", first.destination() == parent && moon.isMoonLeg() && moon.destination() == route.target()
                    && (parent == SolarSystem.JUPITER || parent == SolarSystem.SATURN),
                    "Terra → " + first.destination().planet().id().getPath() + " → " + moon.destination().planet().id().getPath());
        } else if (route.target() == SolarSystem.CERES) {
            // Ceres: voo previsto de 118.000 a 162.000 ticks (arco de queima de 150° a 205°) e injeção de ~30,6 b/t
            check("destino_ceres_numeros", Math.abs(t.marsDeltaV() - 30.64F) < 0.5F && t.marsTransferTicks() > 100_000.0F && t.marsTransferTicks() < 180_000.0F,
                    "Δv " + f(t.marsDeltaV()) + ", voo " + f(t.marsTransferTicks()));
        }
    }

    /** O destino guardado no foguete do servidor é o da telemetria (o painel e o servidor concordam). */
    static void checkServerDestination(Minecraft mc, int index) {
        MinecraftServer server = mc.getSingleplayerServer();
        if (server == null || mc.player == null) {
            return;
        }
        ServerPlayer player = server.getPlayerList().getPlayer(mc.player.getUUID());
        RocketEntity rocket = server.submit(() -> MissionDevtest.rocketOf(player)).join();
        check("servidor_guarda_o_destino_" + index, rocket != null && rocket.destination() == index,
                "foguete do servidor: " + (rocket == null ? "nenhum" : rocket.destination()));
    }

    /** A lua escolhida no painel (índice da telemetria), para o piloto voar o segundo trecho da rota encadeada; null se o destino não é uma lua. */
    static Planner moonLegOfPanel() {
        RocketTelemetryPayload t = RocketTelemetryClient.current();
        return t == null ? null : Planner.routeAt(t.marsDestination()).moon();
    }
}
