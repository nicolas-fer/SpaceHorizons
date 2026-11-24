package com.spacehorizons.moonbase.energy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.spacehorizons.space.SolarSystem;

/** O rendimento do painel solar pela distância ao sol e o gerador geotérmico (F5 dos planetas distantes). */
class SolarYieldTest {
    @Test
    void oRendimentoSegueOInversoDoQuadradoDaDistancia() {
        assertEquals(1.0, SolarYield.forBody(SolarSystem.EARTH), 1.0e-9);
        assertEquals(1.0, SolarYield.forBody(SolarSystem.MOON), 1.0e-9, "a Lua está à distância da Terra");
        assertEquals(0.43, SolarYield.forBody(SolarSystem.MARS), 0.01);
        assertEquals(1.9, SolarYield.forBody(SolarSystem.VENUS), 0.1, "~190% em Vênus");
        assertEquals(0.13, SolarYield.forBody(SolarSystem.CERES), 0.01, "~13% em Ceres");
        assertEquals(0.037, SolarYield.forBody(SolarSystem.JUPITER), 0.002, "3,7% em Júpiter");
        for (SolarSystem.Body moon : new SolarSystem.Body[] {SolarSystem.IO, SolarSystem.EUROPA, SolarSystem.GANYMEDE, SolarSystem.CALLISTO}) {
            assertEquals(SolarYield.forBody(SolarSystem.JUPITER), SolarYield.forBody(moon), 1.0e-12, "uma lua vale o planeta que ela orbita");
        }
        assertEquals(0.011, SolarYield.forBody(SolarSystem.SATURN), 0.001, "1,1% em Saturno");
        assertEquals(SolarYield.forBody(SolarSystem.SATURN), SolarYield.forBody(SolarSystem.TITAN), 1.0e-12, "Titã vale Saturno");
        assertEquals(SolarYield.MAX, SolarYield.forBody(SolarSystem.MERCURY), 1.0e-12, "Mercúrio (~667%) fica no teto de 300%");
    }

    @Test
    void oPainelLongeDoSolGeraFracaoEOCarryAcumula() {
        double perTick = EnergyMath.solarEnergy(1.0, true, SolarYield.forBody(SolarSystem.JUPITER));
        assertEquals(0.3, perTick, 0.02, "8 FE/t x 3,7% = ~0,3 FE/t");
        assertEquals(8.0, EnergyMath.solarEnergy(1.0, true, 1.0), 1.0e-9, "na Terra, o de sempre");
        assertEquals(0.0, EnergyMath.solarEnergy(1.0, false, 1.0), "coberto");
        assertEquals(0.0, EnergyMath.solarEnergy(0.01, true, 1.0), "sol no horizonte");
        double carry = 0.0;
        int total = 0;
        for (int tick = 0; tick < 1_000; tick++) {
            carry += perTick;
            int whole = (int) Math.floor(carry);
            carry -= whole;
            total += whole;
        }
        assertEquals(1_000 * perTick, total, 1.0, "nada se perde na soma");
    }

    @Test
    void oGeotermicoDaOCalorDoPlanetaMaisOCalorDaLavaAteODobro() {
        assertEquals(0, EnergyMath.geothermalOutput(0.0));
        assertEquals(EnergyMath.GEOTHERMAL_OUTPUT_PER_TICK, EnergyMath.geothermalOutput(1.0));
        assertEquals(2 * EnergyMath.GEOTHERMAL_OUTPUT_PER_TICK, EnergyMath.geothermalOutput(2.0));
        assertEquals(2 * EnergyMath.GEOTHERMAL_OUTPUT_PER_TICK, EnergyMath.geothermalOutput(5.0), "teto");
        assertTrue(EnergyMath.GEOTHERMAL_OUTPUT_PER_TICK > EnergyMath.PANEL_OUTPUT_PER_TICK, "mais que o painel a pino");
    }
}
