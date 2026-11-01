package com.spacehorizons.space.flight;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Locale;

import org.junit.jupiter.api.Test;

import com.spacehorizons.space.SolarSystem;

/**
 * O cruzeiro Júpiter → lua (F3), sem o jogo: de uma órbita circular de 5.000 de altitude de Júpiter, uma queima prógrada de Hohmann (apoastro na órbita
 * da lua) numa janela de fase leva a nave à esfera da lua (Kepler em torno de Júpiter e a troca de esfera do {@link SoiTracker}, passo a passo), e a
 * velocidade e o tempo batem com a transferência de Hohmann da tabela da seção 2.3 do plano. O piloto em jogo desta perna não existe ainda (pendência).
 */
class JupiterCruzeiroTest {
    private static final BodyPhysics JUPITER = BodyPhysics.of(SolarSystem.JUPITER);
    private static final double R0 = JUPITER.radius() + 5_000.0;

    private record Trip(double burnClock, double dv, double entryTicks, double relativeSpeed) {
    }

    private static double phase0Of(SolarSystem.Body moon) {
        return moon == SolarSystem.IO ? Math.toRadians(0.0) : moon == SolarSystem.EUROPA ? Math.toRadians(100.0)
                : moon == SolarSystem.GANYMEDE ? Math.toRadians(200.0) : Math.toRadians(300.0);
    }

    /** A primeira janela (relógio de queima, em passos de 25 ticks) em que a transferência de Hohmann entra na esfera da lua; null se nenhuma. */
    private static Trip find(SolarSystem.Body moon) {
        double a = moon.referencePose().x();
        double aTransfer = 0.5 * (R0 + a);
        double vp = Math.sqrt(JUPITER.mu() * (2.0 / R0 - 1.0 / aTransfer));
        double dv = vp - JUPITER.circularSpeed(R0);
        double hohmann = Math.PI * Math.sqrt(aTransfer * aTransfer * aTransfer / JUPITER.mu());
        double moonPeriod = JUPITER.period(a);
        // a janela analítica: a lua chega ao apoastro (ângulo π da queima, que é em 0) quando a nave chega: ângulo da lua em t0 + hohmann = π
        double n = 2.0 * Math.PI / moonPeriod;
        double center = ((Math.PI - moon.referencePose().x() * 0.0 - phase0Of(moon)) / n - hohmann) % moonPeriod;
        if (center < 0.0) {
            center += moonPeriod;
        }
        for (double t0 = center - 3_000.0; t0 < center + 3_000.0; t0 += 25.0) {
            V3 r = new V3(R0, 0.0, 0.0);
            V3 v = new V3(0.0, 0.0, vp);
            FlightState s = new FlightState(SolarSystem.JUPITER, r, v, 0.0, 0.0, 0.0);
            for (double t = 100.0; t <= 1.3 * hohmann; t += 100.0) {
                Kepler.State k = Kepler.propagate(JUPITER.mu(), r, v, t);
                FlightState next = SoiTracker.update(s.withRV(k.r(), k.v()), t0 + t, 1.0);
                if (next.body() == moon) {
                    return new Trip(t0, dv, t, next.v().length());
                }
                if (next.body() != SolarSystem.JUPITER) {
                    break;
                }
            }
        }
        return null;
    }

    @Test
    void hohmannTransferFromLowJupiterOrbitReachesEachMoon() throws java.io.IOException {
        List<SolarSystem.Body> moons = List.of(SolarSystem.IO, SolarSystem.EUROPA, SolarSystem.GANYMEDE, SolarSystem.CALLISTO);
        // Δv de saída de Júpiter e tempo até a esfera (plano, seção 2.2 e 2.3: Hohmann 37.300, 67.150, 125.900 e 277.900 ticks até a ÓRBITA da lua)
        double[] hohmannTicks = {37_300.0, 67_150.0, 125_900.0, 277_900.0};
        StringBuilder log = new StringBuilder();
        for (int i = 0; i < moons.size(); i++) {
            Trip trip = find(moons.get(i));
            assertTrue(trip != null, "janela de " + moons.get(i).planet().id().getPath());
            // o tempo até a esfera fica perto do Hohmann até a órbita da lua (a janela mais cedo pode pegar a lua pouco antes ou depois do apoastro)
            assertTrue(trip.entryTicks() <= 1.3 * hohmannTicks[i] && trip.entryTicks() >= 0.75 * hohmannTicks[i],
                    moons.get(i).planet().id().getPath() + " entrada em " + trip.entryTicks() + " contra Hohmann " + hohmannTicks[i]);
            assertTrue(trip.dv() > 20.0 && trip.dv() < 60.0, "Δv da saída " + trip.dv());
            log.append(String.format(Locale.ROOT, "%s: queima em %.0f, Δv %.2f b/t, esfera em %.0f ticks, v relativa %.1f%n",
                    moons.get(i).planet().id().getPath(), trip.burnClock(), trip.dv(), trip.entryTicks(), trip.relativeSpeed()));
        }
        java.nio.file.Files.writeString(java.nio.file.Path.of("build/jupiter_cruzeiro.txt"), log.toString(), java.nio.charset.StandardCharsets.UTF_8);
        assertSame(SolarSystem.JUPITER, SolarSystem.IO.parent());
        assertEquals(4, moons.size());
    }
}
