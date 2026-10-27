package com.spacehorizons.ship.eva;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.spacehorizons.ship.ShipFlight;
import com.spacehorizons.space.SolarSystem;
import com.spacehorizons.space.flight.FlightState;
import com.spacehorizons.space.flight.FrameBridge;
import com.spacehorizons.space.flight.V3;

import org.joml.Quaterniond;
import org.junit.jupiter.api.Test;

/**
 * A correia da EVA ponta a ponta, com o corpo real da Terra: um ponto da nave (em eixos da caixa) vai para a dimensão de espaço e volta
 * igual, e no espaço fica a exatamente |offset| da nave (a conversão é isométrica).
 */
class EvaBridgeTest {
    private static final double CLOCK = 1000.0;
    private static final int BOW = 0;

    /** Ida da correia (como {@code EvaTransfers.toSpace}): offset da caixa → estado relativo ao corpo → dimensão de espaço. */
    private static FrameBridge.Local toSpace(ShipFlight.State s, Quaterniond q, V3 offset, V3 relLocal, double rate) {
        V3 inertialOffset = EvaFrame.toInertial(q, offset);
        V3 r = s.orbit().r().plus(inertialOffset);
        V3 v = EvaFrame.toInertialVelocity(s.orbit().v(), s.spin(), inertialOffset, q, relLocal);
        return FrameBridge.toSpaceDimension(s.orbit().body(), CLOCK, rate, r, v);
    }

    @Test
    void idaEVoltaDaCorreiaDevolveOMesmoPontoEVelocidade() {
        ShipFlight.State s = ShipFlight.testState(CLOCK, 1000.0);
        Quaterniond q = ShipFlight.yardAttitude(s.attitude(), BOW);
        V3 offset = new V3(12.0, -4.0, 30.0);
        V3 rel = new V3(0.05, 0.01, -0.04);
        FrameBridge.Local l = toSpace(s, q, offset, rel, 1.0);

        FlightState back = FrameBridge.fromSpaceDimension(s.orbit().body(), CLOCK, 1.0, l, 0.0);
        V3 rBack = back.r().minus(s.orbit().r());
        V3 offsetBack = EvaFrame.toLocal(q, rBack);
        V3 relBack = EvaFrame.toLocalVelocity(s.orbit().v(), s.spin(), rBack, q, back.v());

        assertEquals(offset.x(), offsetBack.x(), 0.01, "x do ponto");
        assertEquals(offset.y(), offsetBack.y(), 0.01, "y do ponto");
        assertEquals(offset.z(), offsetBack.z(), 0.01, "z do ponto");
        assertEquals(rel.x(), relBack.x(), 1e-6, "vx relativa");
        assertEquals(rel.y(), relBack.y(), 1e-6, "vy relativa");
        assertEquals(rel.z(), relBack.z(), 1e-6, "vz relativa");
    }

    @Test
    void noEspacoOJogadorFicaAOffsetDaNaveEmTamanho() {
        ShipFlight.State s = ShipFlight.testState(CLOCK, 1000.0);
        Quaterniond q = ShipFlight.yardAttitude(s.attitude(), BOW);
        V3 offset = new V3(12.0, -4.0, 30.0);
        FrameBridge.Local player = toSpace(s, q, offset, V3.ZERO, 1.0);
        FrameBridge.Local ship = FrameBridge.toSpaceDimension(s.orbit().body(), CLOCK, 1.0, s.orbit().r(), s.orbit().v());
        double dist = Math.sqrt(Math.pow(player.x() - ship.x(), 2) + Math.pow(player.y() - ship.y(), 2) + Math.pow(player.z() - ship.z(), 2));
        assertEquals(offset.length(), dist, 0.01, "a distância no espaço é a do offset na nave");
    }
}
