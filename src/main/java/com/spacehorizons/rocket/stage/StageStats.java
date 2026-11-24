package com.spacehorizons.rocket.stage;

/**
 * Números de UM estágio do foguete, em física pura (sem Minecraft). Unidades do jogo: massas em toneladas, empuxo em
 * t·blocos/tick², velocidade de exaustão em blocos/tick (ver {@code RocketStats}).
 *
 * @param dryMassT massa seca do estágio (t): blocos que ele leva e descarta junto
 * @param fuelMassT massa de combustível dos tanques do estágio (t), somando todos os propelentes
 * @param thrust empuxo a 100% dos motores ativos do estágio (0 se não tem motor)
 * @param exhaustVelocity velocidade de exaustão efetiva dos motores ativos ({@code Isp · G0}); ignorada sem empuxo
 */
public record StageStats(double dryMassT, double fuelMassT, double thrust, double exhaustVelocity) {

    public StageStats {
        if (!(dryMassT >= 0.0) || !(fuelMassT >= 0.0) || !(thrust >= 0.0) || !(exhaustVelocity >= 0.0)
                || Double.isInfinite(dryMassT) || Double.isInfinite(fuelMassT) || Double.isInfinite(thrust)
                || Double.isInfinite(exhaustVelocity)) {
            throw new IllegalArgumentException("estágio inválido: seco=" + dryMassT + " combustível=" + fuelMassT + " empuxo=" + thrust
                    + " ve=" + exhaustVelocity);
        }
    }

    /** Massa do estágio cheio (t). */
    public double wetMassT() {
        return dryMassT + fuelMassT;
    }

    /** O estágio consegue empurrar: tem empuxo, velocidade de exaustão e combustível. */
    public boolean canBurn() {
        return thrust > 0.0 && exhaustVelocity > 0.0 && fuelMassT > 0.0;
    }
}
