package com.spacehorizons.ship;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.joml.Quaterniond;
import org.junit.jupiter.api.Test;

import com.spacehorizons.planet.PlanetDefinition;
import com.spacehorizons.space.SolarSystem;
import com.spacehorizons.space.flight.AttitudeMath.SasMode;
import com.spacehorizons.space.flight.FlightState;
import com.spacehorizons.space.flight.V3;
import com.spacehorizons.space.flight.Zones;

/** Gatilho único da subida e a conversão do estado de voo da entidade no da nave (sem o jogo). */
class ShipAscentTest {
    private static final double EPS = 1e-9;
    private static final PlanetDefinition EARTH = SolarSystem.EARTH.planet();

    @Test
    void gatilhoSoDisparaUmaVezNaAltitudeDeSaida() {
        assertFalse(ShipAscent.shouldConvert(true, true, false, false));
        assertTrue(ShipAscent.shouldConvert(true, true, true, false));
        assertFalse(ShipAscent.shouldConvert(true, true, true, true));
        assertFalse(ShipAscent.shouldConvert(false, true, true, false));
        assertFalse(ShipAscent.shouldConvert(true, false, true, false));
    }

    @Test
    void estadoDeVooViraEstadoDaNaveSemMudarDeReferencial() {
        FlightState orbit = new FlightState(SolarSystem.EARTH, new V3(1.0e6, 2.0e6, 3.0e6), new V3(-4.0, 5.0, 6.0), 1234.5, 0.0, 0.0);
        Quaterniond attitude = new Quaterniond(0.0, 0.0, 0.0, 1.0);
        V3 spin = new V3(0.1, 0.2, 0.3);

        ShipFlight.State state = ShipAscent.flightState(orbit, attitude, spin, SasMode.OFF, 0.75);

        assertSame(orbit, state.orbit());
        assertEquals(0.75, state.throttle(), EPS);
        assertEquals(SasMode.OFF, state.sas());
        assertEquals(0.2, state.spin().y(), EPS);
        assertEquals(1.0, state.attitude().w, EPS);
        assertNotSame(attitude, state.attitude());
        attitude.set(0.0, 1.0, 0.0, 0.0);
        assertEquals(1.0, state.attitude().w, EPS);
    }

    @Test
    void oAceleradorDaSubidaEhCopiado() {
        FlightState orbit = new FlightState(SolarSystem.EARTH, new V3(1.0e6, 2.0e6, 3.0e6), new V3(-4.0, 5.0, 6.0), 1234.5, 0.0, 0.0);
        for (double throttle : new double[] {0.0, 0.5, 1.0}) {
            ShipFlight.State state = ShipAscent.flightState(orbit, new Quaterniond(), new V3(0.0, 0.0, 0.0), SasMode.OFF, throttle);
            assertEquals(throttle, state.throttle(), EPS);
        }
    }

    @Test
    void saiCedoA1500AcimaDoTerreno() {
        double terrain = EARTH.seaLevel() + 100.0;
        double y = terrain + 1500.0;
        assertTrue(ShipAscent.shouldLeave(EARTH, y, terrain));
    }

    @Test
    void naoSaiAbaixoDoPisoDeAltitude() {
        double terrain = EARTH.seaLevel() - 1000.0;
        double y = EARTH.seaLevel() + 900.0;
        assertFalse(ShipAscent.shouldLeave(EARTH, y, terrain));
    }

    @Test
    void sempreSaiNaAltitudeAbsolutaDeSaida() {
        double y = Zones.exitAltitude(EARTH) + EARTH.seaLevel() + 1.0;
        double terrain = y - 100.0;
        assertTrue(ShipAscent.shouldLeave(EARTH, y, terrain));
    }
}
