package com.spacehorizons.ship;

import java.util.function.DoubleSupplier;

import org.joml.Quaterniond;

import com.spacehorizons.content.ModEntities;
import com.spacehorizons.planet.PlanetDefinition;
import com.spacehorizons.rocket.ZoneSwitch;
import com.spacehorizons.space.flight.AttitudeMath.SasMode;
import com.spacehorizons.space.flight.FlightState;
import com.spacehorizons.space.flight.V3;
import com.spacehorizons.space.flight.Zones;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/**
 * A subida da nave até a altitude de saída (fase 2a-ii): o gatilho que manda a entidade para o estaleiro, a conversão do estado de voo
 * da entidade no estado virtual da nave e o piloto sentado na ponte. Puro, exceto {@link #sitPilot}.
 */
public final class ShipAscent {
    private ShipAscent() {
    }

    /**
     * O gatilho: a nave voando cruza a altitude de saída do corpo. Vale uma vez só ({@code requested} fica verdadeiro depois do primeiro
     * pedido), para o job não ser enfileirado a cada tick.
     */
    public static boolean shouldConvert(boolean ship, boolean flying, boolean leaves, boolean requested) {
        return ship && flying && leaves && !requested;
    }

    public static boolean shouldLeave(PlanetDefinition planet, double y, double terrainHeight) {
        return shouldLeave(planet, y, () -> terrainHeight);
    }

    public static boolean shouldLeave(PlanetDefinition planet, double y, DoubleSupplier terrainHeight) {
        if (Zones.shouldLeave(planet, y)) {
            return true;
        }
        double altitude = y - planet.seaLevel();
        return ZoneSwitch.mayLeaveEarly(planet, altitude) && ZoneSwitch.shouldLeaveEarly(planet, altitude, y - terrainHeight.getAsDouble());
    }

    /**
     * O estado de voo da entidade no instante da troca, no estado virtual da nave. Os dois usam eixos inerciais e a atitude de estilo
     * foguete (ver {@link ShipFlight#attitudeFor}), então a conversão é cópia: a posição e a velocidade são as do {@link FlightState}, sem
     * mudar de referencial, e a atitude e o SAS seguem como estão.
     *
     * <p>Decisão do usuário (26/11/2026): o acelerador PASSA para o voo virtual. A nave chega ao estaleiro com o MESMO acelerador da subida e o
     * piloto corta quando quiser (com a saída a 1.500 de altura, chegar sem empuxo deixava só ~28 s para religar antes de cair de volta).
     * Substitui a decisão anterior, de chegar com o acelerador em 0. Sem piloto no assento vale o prazo de {@link ShipControlState}.
     */
    public static ShipFlight.State flightState(FlightState orbit, Quaterniond attitude, V3 spin, SasMode sas, double throttle) {
        return new ShipFlight.State(orbit, attitude, spin, sas, throttle);
    }

    /**
     * Senta o piloto na ponte da nave no estaleiro: um assento invisível ({@link ShipSeatEntity}) no ponto {@code at}, que é o que
     * {@link ShipPilots#pilotOf} procura. Devolve se sentou.
     */
    public static boolean sitPilot(ServerLevel yard, ServerPlayer pilot, Vec3 at) {
        ShipSeatEntity seat = ShipSeatEntity.free(yard);
        seat.setPos(at.x, at.y, at.z);
        yard.addFreshEntity(seat);
        return pilot.startRiding(seat);
    }
}
