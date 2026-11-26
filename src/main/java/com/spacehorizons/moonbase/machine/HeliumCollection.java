package com.spacehorizons.moonbase.machine;

import com.spacehorizons.space.SolarSystem;
import com.spacehorizons.space.flight.BodyPhysics;

/**
 * A regra e os números do coletor de hélio-3 (D12 da F5 dos planetas distantes, sem Minecraft). O bloco {@code helium3_collector} monta na
 * NAVE (estaleiro) e, enquanto ela voa em órbita BAIXA de Júpiter, raspa a atmosfera do planeta e acumula hélio-3 num tanque interno.
 *
 * <pre>
 *  onde coleta   corpo dominante do voo = Júpiter (dentro da esfera de influência dele, não dentro da de uma lua)
 *                e altitude de 0 até {@link #ceilingAltitude()} (a altitude de saída do corpo: 5.000 da Terra x 3 raios = 15.000)
 *  taxa          {@value #PER_TICK_MB} mB por tick, gastando {@value #POWER_PER_TICK} FE por tick (15 FE por mB)
 *  tanque        {@value #TANK_CAPACITY_MB} mB (4 galões; um motor de fusão guarda 1.000)
 * </pre>
 *
 * Por que 15.000: é a altitude em que a física de voo do mod já dá o corpo por "espaço" (BodyPhysics.exitAltitude), o topo da atmosfera
 * escalado pelo raio de Júpiter. A órbita baixa que o plano usa para a captura (5.000) cabe com folga; as luas orbitam centenas de milhares
 * de blocos acima, então só a órbita baixa raspa o gás (um coletor numa órbita da Lua de Júpiter, ou no cruzeiro, não coleta).
 *
 * Por que 2 mB por tick: o extrator lunar rende 250 mB em 40 ticks (6,25 mB/t a 1,6 FE por mB) mas pede regolito minerado e a viagem à Lua. O
 * coletor rende um terço disso sozinho e a 9 vezes o custo em energia: um motor de fusão (1.000 mB) enche em 500 ticks, e com a energia de
 * Júpiter (painel a ~3,7%) o custo pede bateria ou RTG, que é o que faz a Lua ainda valer a visita.
 */
public final class HeliumCollection {
    /** Hélio-3 que o coletor junta por tick, em mB. */
    public static final int PER_TICK_MB = 2;
    /** Energia que ele gasta por tick enquanto coleta (FE). */
    public static final int POWER_PER_TICK = 30;
    /** Capacidade do tanque interno, em mB. */
    public static final int TANK_CAPACITY_MB = 4_000;
    /** Hélio-3 que sai por tick do tanque para um motor de fusão encostado, em mB. */
    public static final int FEED_PER_TICK_MB = 10;

    private HeliumCollection() {
    }

    /** A altitude máxima (blocos acima do raio) em que o coletor raspa a atmosfera de Júpiter. */
    public static double ceilingAltitude() {
        return ceilingAltitude(SolarSystem.JUPITER);
    }

    /** A altitude máxima (blocos acima do raio) em que o coletor raspa a atmosfera de {@code body}. */
    public static double ceilingAltitude(SolarSystem.Body body) {
        return BodyPhysics.of(body).exitAltitude();
    }

    /** O voo em {@code body}, a {@code altitude} blocos acima do raio do corpo, está onde o coletor funciona? */
    public static boolean collects(SolarSystem.Body body, double altitude) {
        return (body == SolarSystem.JUPITER || body == SolarSystem.SATURN)
                && altitude >= 0.0
                && altitude <= ceilingAltitude(body);
    }

    /** Resultado de um tick: o tanque e a energia novos, a situação e quanto entrou no tanque. */
    public record Step(int tankMb, int energy, MachineStatus status, int gained) {
    }

    /**
     * Um tick do coletor. {@code inZone}: o voo está na faixa de {@link #collects}. Fora dela, sem energia ou com o tanque cheio, nada entra
     * (a situação diz qual: {@code WRONG_PLANET}, {@code NO_POWER}, {@code OUTPUT_FULL}); senão entra {@value #PER_TICK_MB} mB (só o que cabe) e saem
     * {@value #POWER_PER_TICK} FE.
     */
    public static Step advance(boolean inZone, int tankMb, int energy) {
        if (!inZone) {
            return new Step(tankMb, energy, MachineStatus.WRONG_PLANET, 0);
        }
        if (tankMb >= TANK_CAPACITY_MB) {
            return new Step(tankMb, energy, MachineStatus.OUTPUT_FULL, 0);
        }
        if (energy < POWER_PER_TICK) {
            return new Step(tankMb, energy, MachineStatus.NO_POWER, 0);
        }
        int gained = Math.min(PER_TICK_MB, TANK_CAPACITY_MB - tankMb);
        return new Step(tankMb + gained, energy - POWER_PER_TICK, MachineStatus.WORKING, gained);
    }
}
