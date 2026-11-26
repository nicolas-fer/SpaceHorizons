package com.spacehorizons.moonbase.machine;

import com.spacehorizons.ship.ShipFlightData;
import com.spacehorizons.ship.ShipFlightTicker;
import com.spacehorizons.ship.ShipRecord;
import com.spacehorizons.ship.ShipRegistry;
import com.spacehorizons.ship.ShipYard;
import com.spacehorizons.space.flight.FlightState;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import org.jspecify.annotations.Nullable;

/**
 * Onde um bloco está no espaço: o estado de voo da NAVE que o contém. Só as naves (blocos reais parados no estaleiro, que ticam) têm bloco
 * rodando em voo; o foguete em voo é uma entidade com o retrato dos blocos, e os blocos dele não ticam (o coletor volta a funcionar na nave
 * em que o foguete se converte). Fora do estaleiro, ou numa nave que não voa, a resposta é null.
 */
final class HeliumSite {
    private HeliumSite() {
    }

    /** O estado orbital da nave que tem {@code pos}: o voo vivo se há, senão o último gravado no registro (nave descarregada). */
    static @Nullable FlightState orbitOf(ServerLevel level, BlockPos pos) {
        if (!ShipYard.is(level)) {
            return null;
        }
        ShipRegistry registry = ShipRegistry.get(level.getServer());
        ShipRecord ship = registry.atPosition(pos.getX() + 0.5, pos.getZ() + 0.5);
        if (ship == null) {
            return null;
        }
        ShipFlightTicker.Live live = ShipFlightTicker.live(ship.id());
        if (live != null) {
            return live.state().orbit();
        }
        ShipFlightData data = ship.flight().orElse(null);
        var state = data == null ? null : data.toState();
        return state == null ? null : state.orbit();
    }
}
