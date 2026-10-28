package com.spacehorizons.ship.eva;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.spacehorizons.ship.ShipFlight;
import com.spacehorizons.space.SolarSystem;
import com.spacehorizons.space.flight.BodyPhysics;
import com.spacehorizons.space.flight.FrameBridge;
import com.spacehorizons.space.flight.Kepler;
import com.spacehorizons.space.flight.V3;

import org.junit.jupiter.api.Test;

/**
 * A ligação do jogador livre à nave (fase 2c) com o corpo real da Terra: o relativo à nave (posição e velocidade nos eixos do estaleiro)
 * vai para a dimensão de espaço e volta igual; a deriva sem jato é exata no relativo; e a pose extrapolada do cliente bate com a nave
 * propagada de verdade.
 */
class EvaBridgeTest {
    private static final double CLOCK = 1000.0;
    private static final double RATE = 1.0;
    private static final int BOW = 0;

    private static double dist(FrameBridge.Local a, FrameBridge.Local b) {
        return Math.sqrt(Math.pow(a.x() - b.x(), 2) + Math.pow(a.y() - b.y(), 2) + Math.pow(a.z() - b.z(), 2));
    }

    @Test
    void idaEVoltaDaLigacaoDevolveOMesmoRelativo() {
        ShipFlight.State s = ShipFlight.testState(CLOCK, 1000.0);
        EvaLink.Frame f = EvaLink.Frame.of(s, CLOCK, RATE, BOW);
        V3 offset = new V3(12.0, -4.0, 30.0);
        V3 rel = new V3(0.05, 0.01, -0.04);
        EvaLink.Rel back = f.relative(f.at(offset, rel));

        assertEquals(offset.x(), back.rel().x(), 0.01, "x do ponto");
        assertEquals(offset.y(), back.rel().y(), 0.01, "y do ponto");
        assertEquals(offset.z(), back.rel().z(), 0.01, "z do ponto");
        assertEquals(rel.x(), back.relVel().x(), 1e-6, "vx relativa");
        assertEquals(rel.y(), back.relVel().y(), 1e-6, "vy relativa");
        assertEquals(rel.z(), back.relVel().z(), 1e-6, "vz relativa");
    }

    /**
     * Sem jato, o relativo anda linear em eixos da nave ({@code rel0 + relVel0·n}, exato). A posição no espaço é a da nave propagada de verdade
     * ({@link Kepler}, a órbita analítica contra a qual o integrador é testado) mais a atitude vezes {@code rel}. O cliente, com a pose do último
     * pacote extrapolada {@code n} ticks, chega ao mesmo ponto; e a ida de volta devolve o relativo com o erro medido.
     */
    @Test
    void derivaSemJatoFicaLigadaAoRelativoAteCincoEDuzentosTicks() {
        V3 rel0 = new V3(12.0, -4.0, 30.0);
        V3 relVel0 = new V3(0.05, 0.01, -0.04);
        ShipFlight.State s0 = ShipFlight.testState(CLOCK, 1000.0);
        EvaLink.Frame f0 = EvaLink.Frame.of(s0, CLOCK, RATE, BOW);
        double mu = BodyPhysics.of(SolarSystem.EARTH).mu();
        double r = s0.orbit().r().length();
        System.out.printf("EVA maré a 512 blocos (órbita de 30 mil blocos): %.3e b/t2%n", 2.0 * mu * 512.0 / (r * r * r));

        for (int n : new int[] {5, 200}) {
            V3 relN = rel0;
            for (int i = 0; i < n; i++) {
                relN = relN.plus(relVel0);
            }
            Kepler.State truth = Kepler.propagate(mu, s0.orbit().r(), s0.orbit().v(), n);
            ShipFlight.State sN = s0.withOrbit(s0.orbit().withRV(truth.r(), truth.v()));
            EvaLink.Frame fN = EvaLink.Frame.of(sN, CLOCK + n * RATE, RATE, BOW);

            FrameBridge.Local server = fN.at(relN, relVel0);
            FrameBridge.Local client = f0.advanced(n).at(relN, relVel0);
            double posErr = dist(server, client);
            EvaLink.Rel back = fN.relative(server);
            double relErr = back.rel().minus(relN).length();
            double velErr = back.relVel().minus(relVel0).length();
            System.out.printf("EVA ligada %d ticks: erro cliente-servidor %.6f bloco, ida e volta: rel %.6f bloco, relVel %.7f b/t%n", n,
                    posErr, relErr, velErr);

            assertEquals(0.0, posErr, 0.01, "a pose extrapolada do cliente é a da nave (" + n + " ticks)");
            assertTrue(relErr < 0.1, "ida ao estaleiro devolve o relativo a menos de 0,1 bloco (" + n + " ticks)");
            assertTrue(velErr < 0.05, "ida ao estaleiro devolve a velocidade relativa a menos de 0,05 b/t (" + n + " ticks)");
        }
    }

    /** O comando do mundo vira o do estaleiro e volta (a conversão é rotação, então é a inversa exata), e o módulo se preserva. */
    @Test
    void comandoDoMundoVaiAosEixosDoEstaleiroEVolta() {
        ShipFlight.State s = ShipFlight.testState(CLOCK, 1000.0);
        EvaLink.Frame f = EvaLink.Frame.of(s, CLOCK, RATE, BOW);
        V3 rel = new V3(12.0, -4.0, 30.0);
        V3 world = new V3(0.3, -0.2, 0.9);
        V3 yard = f.worldToYard(rel, world);
        V3 back = f.yardToWorld(rel, yard);
        assertEquals(world.x(), back.x(), 1e-9, "x");
        assertEquals(world.y(), back.y(), 1e-9, "y");
        assertEquals(world.z(), back.z(), 1e-9, "z");
        assertEquals(world.length(), yard.length(), 1e-9, "módulo preservado");
    }

    /** A conversão do ponto da nave para o espaço é isométrica também com o relógio parado (taxa 0) e em outro relógio (a EVA mede distâncias). */
    @Test
    void conversaoDoEstaleiroEIsometricaComRelogioParadoEmOutroInstante() {
        for (double[] cr : new double[][] {{6000.0, 0.0}, {6000.0, 1.0}, {1000.0, 0.0}}) {
            ShipFlight.State s = ShipFlight.testState(cr[0], 1000.0);
            EvaLink.Frame f = EvaLink.Frame.of(s, cr[0], cr[1], BOW);
            V3 rel = new V3(65.67, -12.12, 18.57);
            FrameBridge.Local p = f.at(rel, V3.ZERO);
            FrameBridge.Local c = FrameBridge.toSpaceDimension(s.orbit().body(), cr[0], cr[1], s.orbit().r(), s.orbit().v());
            double d = dist(p, c);
            System.out.printf("EVA isometria clock=%.0f rate=%.0f: |rel|=%.4f, distância no espaço=%.4f%n", cr[0], cr[1], rel.length(), d);
            assertEquals(rel.length(), d, 0.01, "isometria com clock=" + cr[0] + " rate=" + cr[1]);
        }
    }

    @Test
    void noEspacoOJogadorFicaAOffsetDaNaveEmTamanho() {
        ShipFlight.State s = ShipFlight.testState(CLOCK, 1000.0);
        EvaLink.Frame f = EvaLink.Frame.of(s, CLOCK, RATE, BOW);
        V3 offset = new V3(12.0, -4.0, 30.0);
        FrameBridge.Local player = f.at(offset, V3.ZERO);
        FrameBridge.Local ship = FrameBridge.toSpaceDimension(s.orbit().body(), CLOCK, RATE, s.orbit().r(), s.orbit().v());
        assertEquals(offset.length(), dist(player, ship), 0.01, "a distância no espaço é a do offset na nave");
    }

    /**
     * A entidade ligada fica na âncora mais o relativo andado (limitada, mesmo com a nave andando milhares de blocos na dimensão), e a posição
     * virtual é a da nave mais a atitude vezes o relativo ({@code virtual − nave = yardToWorld(rel, rel)}).
     */
    @Test
    void ancoraMaisRelMantemAEntidadeLimitadaEAVirtualEAPoseMaisAtitude() {
        V3 rel0 = new V3(12.0, -4.0, 30.0);
        V3 relVel0 = new V3(0.05, 0.01, -0.04);
        ShipFlight.State s0 = ShipFlight.testState(CLOCK, 1000.0);
        EvaLink.Frame f0 = EvaLink.Frame.of(s0, CLOCK, RATE, BOW);
        EvaLink.Anchor anchor = EvaLink.Anchor.of(f0, new EvaLink.Rel(rel0, relVel0));
        V3 anchorPos = anchor.entity(rel0);
        FrameBridge.Local at0 = f0.at(rel0, V3.ZERO);
        assertEquals(at0.x(), anchorPos.x(), 1e-6, "a entidade começa onde o jogador estava (x)");
        assertEquals(at0.y(), anchorPos.y(), 1e-6, "a entidade começa onde o jogador estava (y)");
        assertEquals(at0.z(), anchorPos.z(), 1e-6, "a entidade começa onde o jogador estava (z)");

        double mu = BodyPhysics.of(SolarSystem.EARTH).mu();
        for (int n : new int[] {200, 2000}) {
            V3 relN = rel0.plus(relVel0.times(n));
            Kepler.State truth = Kepler.propagate(mu, s0.orbit().r(), s0.orbit().v(), n);
            ShipFlight.State sN = s0.withOrbit(s0.orbit().withRV(truth.r(), truth.v()));
            double clockN = CLOCK + n * RATE;
            EvaLink.Frame fN = EvaLink.Frame.of(sN, clockN, RATE, BOW);

            V3 entity = anchor.entity(relN);
            double drift = entity.minus(anchorPos).length();
            assertTrue(drift <= relN.minus(rel0).length() + 1e-6, "a entidade anda só o relativo (" + n + " ticks): " + drift);
            assertTrue(drift < 600.0, "a entidade fica perto da âncora (" + n + " ticks): " + drift);

            FrameBridge.Local ship0 = FrameBridge.toSpaceDimension(s0.orbit().body(), CLOCK, RATE, s0.orbit().r(), s0.orbit().v());
            FrameBridge.Local shipN = FrameBridge.toSpaceDimension(sN.orbit().body(), clockN, RATE, truth.r(), truth.v());
            if (n == 2000) {
                assertTrue(dist(ship0, shipN) > 1000.0, "a nave anda milhares de blocos na dimensão em 2000 ticks: " + dist(ship0, shipN));
            }

            V3 virtual = fN.virtualAt(relN);
            V3 shipPos = shipN.position();
            V3 offset = virtual.minus(shipPos);
            V3 expected = fN.yardToWorld(relN, relN);
            assertEquals(relN.length(), offset.length(), 0.01, "a posição virtual está à distância |rel| da nave (" + n + " ticks)");
            assertEquals(expected.x(), offset.x(), 0.01, "virtual − nave = pose + atitude·rel (x, " + n + " ticks)");
            assertEquals(expected.y(), offset.y(), 0.01, "virtual − nave = pose + atitude·rel (y, " + n + " ticks)");
            assertEquals(expected.z(), offset.z(), 0.01, "virtual − nave = pose + atitude·rel (z, " + n + " ticks)");
        }
    }

    /** A âncora atravessa a rede (o cliente recebe a mesma origem e os mesmos eixos, e a entidade sai igual). */
    @Test
    void ancoraAtravessaARedeIgual() {
        ShipFlight.State s = ShipFlight.testState(CLOCK, 1000.0);
        EvaLink.Frame f = EvaLink.Frame.of(s, CLOCK, RATE, BOW);
        EvaLink.Rel rel = new EvaLink.Rel(new V3(12.0, -4.0, 30.0), new V3(0.05, 0.01, -0.04));
        EvaLink.Anchor a = EvaLink.Anchor.of(f, rel);
        io.netty.buffer.ByteBuf buf = io.netty.buffer.Unpooled.buffer();
        EvaLink.writeAnchor(buf, a);
        EvaLink.Anchor back = EvaLink.readAnchor(buf);
        V3 probe = new V3(3.0, 1.0, -2.0);
        assertEquals(a.entity(probe).x(), back.entity(probe).x(), 0.0, "x");
        assertEquals(a.entity(probe).y(), back.entity(probe).y(), 0.0, "y");
        assertEquals(a.entity(probe).z(), back.entity(probe).z(), 0.0, "z");
        assertEquals(0, buf.readableBytes(), "a âncora lê exatamente o que escreveu");
    }

    @Test
    void validacaoRecusaSaltoAcimaDoLimiteDoJato() {
        EvaLink.Rel prev = EvaLink.Rel.ZERO;

        // um salto de 5 blocos num tick não é do jato (o relativo anda no máximo a velocidade permitida por tick): corta no limite
        EvaLink.Rel jump = EvaLink.accept(prev, new EvaLink.Rel(new V3(5.0, 0.0, 0.0), V3.ZERO), 1);
        assertTrue(jump.rel().length() <= EvaJet.ACCEL + 1e-6, "o salto é cortado ao limite do jato: " + jump.rel().length());

        // o que o jato faz de verdade passa intacto
        V3 legitVel = new V3(0.0, 0.0, EvaJet.ACCEL);
        EvaLink.Rel legit = EvaLink.accept(prev, new EvaLink.Rel(legitVel, legitVel), 1);
        assertEquals(legitVel.z(), legit.rel().z(), 1e-9, "um passo do jato não é cortado");
        assertEquals(legitVel.z(), legit.relVel().z(), 1e-9, "a velocidade do jato não é cortada");

        // a velocidade relativa não sobe mais que o jato por tick, nem passa do limite
        EvaLink.Rel speed = EvaLink.accept(prev, new EvaLink.Rel(V3.ZERO, new V3(0.0, 0.0, 1.0)), 1);
        assertEquals(EvaJet.ACCEL, speed.relVel().length(), 1e-5, "a velocidade sobe no máximo pelo jato");

        // com o pacote atrasado (dois ticks sem leitura), o limite do deslocamento cresce com os ticks
        EvaLink.Rel late = EvaLink.accept(prev, new EvaLink.Rel(new V3(0.0, 0.0, 2 * EvaJet.ACCEL), new V3(0.0, 0.0, EvaJet.ACCEL)), 2);
        assertEquals(2 * EvaJet.ACCEL, late.rel().z(), 1e-6, "dois ticks de lag dão dois passos");
    }
}
