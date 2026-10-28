package com.spacehorizons.ship.eva;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.spacehorizons.space.flight.V3;

import org.joml.Quaterniond;
import org.junit.jupiter.api.Test;

/** Correia da EVA (a parte de nave): ida e volta do referencial da caixa para o inercial são inversas, com giro e velocidade relativa. */
class EvaFrameTest {
    private static void assertSame(V3 expected, V3 actual) {
        assertEquals(expected.x(), actual.x(), 1e-9, "x");
        assertEquals(expected.y(), actual.y(), 1e-9, "y");
        assertEquals(expected.z(), actual.z(), 1e-9, "z");
    }

    @Test
    void posicaoVaiEVoltaSemPerda() {
        Quaterniond q = new Quaterniond().rotateAxis(0.7, 1, 0, 0).rotateAxis(-1.3, 0, 1, 0).rotateAxis(0.4, 0, 0, 1).normalize();
        V3 local = new V3(12.5, -3.0, 40.0);
        V3 inertial = EvaFrame.toInertial(q, local);
        assertSame(local, EvaFrame.toLocal(q, inertial));
        assertEquals(local.length(), inertial.length(), 1e-9, "a rotação não muda o tamanho do vetor");
    }

    @Test
    void velocidadeVaEVoltaComGiroDaNaveENaveEmMovimento() {
        Quaterniond q = new Quaterniond().rotateAxis(2.1, 0, 1, 0).rotateAxis(0.3, 1, 0, 0).normalize();
        V3 shipV = new V3(0.8, -0.1, 0.4);
        V3 spin = new V3(0.01, 0.02, -0.005);
        V3 offset = EvaFrame.toInertial(q, new V3(0.0, 10.0, 50.0));
        V3 relative = new V3(0.05, 0.0, -0.1);
        V3 inertial = EvaFrame.toInertialVelocity(shipV, spin, offset, q, relative);
        assertSame(relative, EvaFrame.toLocalVelocity(shipV, spin, offset, q, inertial));
    }

    @Test
    void giroAcrescentaAVelocidadeDoPontoLongeDoCentro() {
        V3 spin = new V3(0.0, 0.0, 0.01);
        V3 offset = new V3(100.0, 0.0, 0.0);
        V3 v = EvaFrame.toInertialVelocity(V3.ZERO, spin, offset, new Quaterniond(), V3.ZERO);
        assertEquals(1.0, v.y(), 1e-12, "ω × r com ω em z e r em x dá +y");
    }
}
