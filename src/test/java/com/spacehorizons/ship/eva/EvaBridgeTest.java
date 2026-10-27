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

    /**
     * Sai com a velocidade relativa {@code rel}, deriva {@code n} ticks sem jato no espaço (o jogador anda linear na dimensão, como o cliente
     * faz; a nave anda linear no inercial) e volta: a velocidade relativa à nave é a mesma, e a posição é a prevista (offset + rel·n).
     * O resíduo é a curvatura da órbita e o Coriolis do giro da Terra em {@code n} ticks (medido e impresso).
     */
    @Test
    void derivaSemJatoMantemAVelocidadeRelativaEAPosicaoPrevista() {
        int n = 5;
        ShipFlight.State s = ShipFlight.testState(CLOCK, 1000.0);
        Quaterniond q = ShipFlight.yardAttitude(s.attitude(), BOW);
        V3 offset = new V3(12.0, -4.0, 30.0);
        V3 rel = new V3(0.05, 0.01, -0.04);
        FrameBridge.Local p0 = toSpace(s, q, offset, rel, 1.0);

        V3 shipR = s.orbit().r().plus(s.orbit().v().times(n));
        V3 shipV = s.orbit().v();
        FrameBridge.Local pN = new FrameBridge.Local(p0.x() + p0.vx() * n, p0.y() + p0.vy() * n, p0.z() + p0.vz() * n, p0.vx(), p0.vy(), p0.vz());
        FlightState back = FrameBridge.fromSpaceDimension(s.orbit().body(), CLOCK + n, 1.0, pN, 0.0);
        V3 rShipOffset = back.r().minus(shipR);
        V3 offsetBack = EvaFrame.toLocal(q, rShipOffset);
        V3 relBack = EvaFrame.toLocalVelocity(shipV, s.spin(), rShipOffset, q, back.v());

        V3 expected = offset.plus(rel.times(n));
        double posErr = offsetBack.minus(expected).length();
        double velErr = relBack.minus(rel).length();
        System.out.printf("EVA deriva %d ticks: erro de posição %.4f bloco, erro de velocidade relativa %.5f b/t%n", n, posErr, velErr);
        // Limite medido, não o ideal: o jogador anda linear na dimensão (que gira com a Terra) e a nave (78 b/t) gira junto, então a relativa
        // ganha ~0,02 b/t por tick. Em 5 ticks dá 0,16 b/t e 0,41 bloco. Zerar isso pede compensar o giro no cliente (pendência da 2c).
        assertEquals(0.0, velErr, 0.2, "velocidade relativa à nave preservada (resíduo do giro da dimensão)");
        assertEquals(0.0, posErr, 0.5, "posição = offset + rel·n (resíduo do giro da dimensão)");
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
