package com.spacehorizons.ship.eva;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.spacehorizons.space.flight.V3;

import org.junit.jupiter.api.Test;

/** Jato da EVA: impulso com inércia (sem atrito), limite de velocidade e comando cortado em módulo 1. */
class EvaJetTest {
    @Test
    void semComandoAVelocidadeNaoMuda() {
        V3 v = new V3(0.1, -0.2, 0.3);
        assertEquals(v, EvaJet.step(v, V3.ZERO));
    }

    @Test
    void impulsoCheioSomaAAceleracaoNoEixoDoComando() {
        V3 v = EvaJet.step(V3.ZERO, new V3(0.0, 0.0, 1.0));
        assertEquals(EvaJet.ACCEL, v.z(), 1e-12);
        assertEquals(0.0, v.x(), 1e-12);
        assertEquals(0.0, v.y(), 1e-12);
    }

    @Test
    void comandoAcimaDeUmNaoDaMaisQueOImpulsoCheio() {
        V3 v = EvaJet.step(V3.ZERO, new V3(3.0, 4.0, 0.0));
        assertEquals(EvaJet.ACCEL, v.length(), 1e-12);
    }

    @Test
    void inerciaMantemAVelocidadeDepoisDeSoltarOJato() {
        V3 v = V3.ZERO;
        for (int i = 0; i < 100; i++) {
            v = EvaJet.step(v, new V3(0.0, 0.0, 1.0));
        }
        V3 before = v;
        for (int i = 0; i < 500; i++) {
            v = EvaJet.step(v, V3.ZERO);
        }
        assertEquals(before, v, "sem atrito do ar: derivar não perde velocidade");
    }

    @Test
    void velocidadeMaximaCortaOImpulso() {
        V3 v = V3.ZERO;
        for (int i = 0; i < 10_000; i++) {
            v = EvaJet.step(v, new V3(0.0, 0.0, 1.0));
        }
        assertEquals(EvaJet.MAX_SPEED, v.length(), 1e-9);
    }

    @Test
    void velocidadeDeAproximacaoPermitePararNoAlvo() {
        double dist = 40.0;
        double v = EvaJet.approachSpeed(dist, 1.0);
        double stop = v * v / (2.0 * EvaJet.ACCEL);
        assertEquals(dist, stop, 1e-6, "a frenagem a partir dessa velocidade gasta exatamente a distância");
        assertEquals(EvaJet.MAX_SPEED, EvaJet.approachSpeed(1000.0, EvaJet.MAX_SPEED), 1e-12, "longe, vale o limite");
    }

    @Test
    void frenagemContrariaZeraAVelocidadeEmTempoFinito() {
        V3 v = new V3(0.0, 0.0, 0.2);
        int ticks = 0;
        while (v.z() > 0.0 && ticks < 10_000) {
            v = EvaJet.step(v, new V3(0.0, 0.0, -1.0));
            ticks++;
        }
        assertTrue(v.z() <= 0.0, "a frenagem chega a zero (ou passa dele por menos de um impulso)");
        assertTrue(ticks > 0 && ticks < 1000, "0,2 b/t a 0,0004 b/t² leva algumas centenas de ticks: " + ticks);
    }
}
