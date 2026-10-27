package com.spacehorizons.ship.eva;

import com.spacehorizons.space.flight.V3;

/**
 * O jato do traje na EVA (fase 2c): um impulso por tick nos eixos do jogador (frente, lado, cima) e nenhum atrito do ar. A velocidade é
 * inercial: o jogador deriva até o próximo impulso contrário. O jato gasta oxigênio do traje como combustível ({@link #OXYGEN_PER_TICK}).
 *
 * <p>Função pura, sem o jogo: o cliente (que move o jogador) e o servidor (que cobra o oxigênio) usam a mesma conta.
 */
public final class EvaJet {
    /** Aceleração do jato com o comando cheio, em blocos por tick ao quadrado (0,4 b/s² no jogo). */
    public static final double ACCEL = 0.0004;
    /** Velocidade máxima que o jato dá (blocos por tick; 0,5 é 10 b/s). Acima disso o impulso não soma. */
    public static final double MAX_SPEED = 0.5;
    /** Oxigênio do traje gasto por tick com o jato ligado (unidades do tanque). */
    public static final int OXYGEN_PER_TICK = 1;

    private EvaJet() {
    }

    /**
     * Velocidade do próximo tick: a atual mais o impulso do comando. {@code command} são os eixos do jogador (x = lado, y = cima,
     * z = frente), cada um em [-1, 1]; módulo acima de 1 é cortado. Sem atrito: a velocidade só muda pelo comando e pelo limite.
     */
    public static V3 step(V3 velocity, V3 command) {
        V3 thrust = clampLength(command, 1.0).times(ACCEL);
        return clampLength(velocity.plus(thrust), MAX_SPEED);
    }

    /**
     * Velocidade de aproximação segura a {@code distance} blocos de um alvo parado: a que ainda dá para frear com o jato antes de chegar
     * ({@code v = √(2·a·d)}), limitada a {@code maxSpeed}. Sem isso o jogador passa do alvo, porque a frenagem leva {@code v²/(2a)} blocos.
     */
    public static double approachSpeed(double distance, double maxSpeed) {
        return Math.min(maxSpeed, Math.sqrt(2.0 * ACCEL * Math.max(0.0, distance)));
    }

    /** Tamanho do comando em [0, 1] (o jato não passa do impulso cheio, nem com teclas em diagonal). */
    public static double strength(V3 command) {
        return Math.min(1.0, command.length());
    }

    /** Vetor limitado a um módulo máximo (o zero continua zero). */
    static V3 clampLength(V3 v, double max) {
        double len = v.length();
        return len > max && len > 0.0 ? v.times(max / len) : v;
    }
}
