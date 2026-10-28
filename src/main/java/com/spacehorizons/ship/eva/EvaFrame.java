package com.spacehorizons.ship.eva;

import com.spacehorizons.space.flight.V3;

import org.joml.Quaterniond;
import org.joml.Quaterniondc;
import org.joml.Vector3d;

/**
 * A conta da correia da EVA (fase 2c): leva um ponto do estaleiro (o jogador, em eixos da caixa da nave) para o referencial inercial
 * do voo, em posição e velocidade, e de volta. O referencial da nave é o de {@link com.spacehorizons.ship.ShipFlight#yardAttitude}: a
 * caixa do estaleiro é o corpo da nave, então o ponto a {@code d} do centro da caixa está a {@code Q·d} do centro de massa, e a velocidade
 * dele é a da nave, mais o giro ({@code ω × Q·d}), mais a relativa do jogador girada.
 *
 * <p>Só a parte de nave: a conversão entre o inercial e as dimensões é de {@link com.spacehorizons.space.flight.FrameBridge}, que a
 * correia chama em seguida. A ida e a volta são inversas exatas (dentro de 1e-9), com giro e com velocidade relativa.
 */
public final class EvaFrame {
    private EvaFrame() {
    }

    /** Vetor dos eixos da caixa para os inerciais (a atitude da nave aplicada ao vetor, sem translação). */
    public static V3 toInertial(Quaterniondc yardToInertial, V3 local) {
        Vector3d out = yardToInertial.transform(new Vector3d(local.x(), local.y(), local.z()));
        return new V3(out.x, out.y, out.z);
    }

    /** Vetor dos eixos inerciais para os da caixa (a inversa de {@link #toInertial}). */
    public static V3 toLocal(Quaterniondc yardToInertial, V3 inertial) {
        Quaterniond inverse = new Quaterniond(yardToInertial).conjugate().normalize();
        Vector3d out = inverse.transform(new Vector3d(inertial.x(), inertial.y(), inertial.z()));
        return new V3(out.x, out.y, out.z);
    }

    /**
     * Velocidade inercial do jogador: a da nave, mais o giro no ponto ({@code ω × offset}), mais a relativa à nave (em eixos da caixa,
     * girada para os inerciais). {@code offsetInertial} é a posição do jogador em relação ao centro da nave, já em inerciais.
     */
    public static V3 toInertialVelocity(V3 shipVelocity, V3 spin, V3 offsetInertial, Quaterniondc yardToInertial, V3 relativeLocal) {
        return shipVelocity.plus(spin.cross(offsetInertial)).plus(toInertial(yardToInertial, relativeLocal));
    }

    /** Inversa de {@link #toInertialVelocity}: a velocidade do jogador em eixos da caixa, relativa à nave. */
    public static V3 toLocalVelocity(V3 shipVelocity, V3 spin, V3 offsetInertial, Quaterniondc yardToInertial, V3 velocityInertial) {
        return toLocal(yardToInertial, velocityInertial.minus(shipVelocity).minus(spin.cross(offsetInertial)));
    }
}
