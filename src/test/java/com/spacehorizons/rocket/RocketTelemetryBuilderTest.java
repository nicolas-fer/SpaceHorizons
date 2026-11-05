package com.spacehorizons.rocket;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.spacehorizons.space.SolarSystem;
import com.spacehorizons.space.flight.AttitudeMath.SasMode;
import com.spacehorizons.space.flight.BodyPhysics;
import com.spacehorizons.space.flight.FlightState;
import com.spacehorizons.space.flight.FrameBridge;
import com.spacehorizons.space.flight.RocketStats;
import com.spacehorizons.space.flight.TransferPlanner;
import com.spacehorizons.space.flight.V3;

/** A telemetria montada a partir do estado de voo (a mesma matemática do painel). */
class RocketTelemetryBuilderTest {
    private static final BodyPhysics EARTH = BodyPhysics.of(SolarSystem.EARTH);
    private static final RocketStats STATS = RocketStats.of(4, 12, 1, 2, 1, 4, 4.0);
    private static final double CLOCK = 5_000.0;

    private static RocketTelemetryPayload build(FlightState s) {
        return RocketTelemetryBuilder.build(s, FlightMode.FLIGHT, SasMode.PROGRADE, 0.5, true, STATS, CLOCK, 1.0, false);
    }

    @Test
    void aCircularEastwardOrbitHasEqualApsesAndZeroInclination() {
        double r = EARTH.radius() + 1_000.0;
        FlightState s = new FlightState(SolarSystem.EARTH, new V3(r, 0, 0), new V3(0, 0, EARTH.circularSpeed(r)), 20_000.0, 0.1, 0.0);
        RocketTelemetryPayload t = build(s);
        assertEquals("earth", t.body());
        assertTrue(t.inSpace());
        assertEquals(1_000.0, t.altitude(), 1e-6);
        assertEquals(1_000.0, t.apoapsisAltitude(), 0.01);
        assertEquals(1_000.0, t.periapsisAltitude(), 0.01);
        assertEquals(0.0, t.inclination(), 0.01, "leste = 0 graus (polo P = -norte)");
        assertEquals(0.0, t.verticalSpeed(), 1e-6);
        // a velocidade horizontal é relativa ao CHÃO, que gira com a Terra; a orbital é a inercial
        V3 ground = s.v().minus(FrameBridge.rotationVelocity(SolarSystem.EARTH, CLOCK, 1.0, s.r()));
        assertEquals(ground.length(), t.horizontalSpeed(), 1e-6);
        assertTrue(Math.abs(t.horizontalSpeed() - EARTH.circularSpeed(r)) > 5.0, "a rotação da Terra (~28 b/t em órbita baixa) muda a velocidade relativa ao chão");
        assertEquals(EARTH.circularSpeed(r), t.orbitalSpeed(), 1e-9);
        assertTrue(t.timeToApoapsis() >= 0.0 && Double.isFinite(t.timeToApoapsis()));
        assertEquals(SasMode.PROGRADE.ordinal(), t.sasMode());
        assertEquals(FlightMode.FLIGHT.ordinal(), t.flightMode());
        assertEquals(0.5F, t.throttle());
        assertEquals(0.1F, t.heat(), 1e-6);
        // órbita equatorial para o leste (o sentido da Lua em I): o planejador a aceita, a 5° do plano dela
        assertEquals(TransferPlanner.Status.OK.ordinal(), t.plannerStatus());
    }

    @Test
    void anEllipseReportsApoapsisPeriapsisAndTheTimeToTheApoapsis() {
        // no periastro (raio 11.430) com 1,2 vezes a velocidade circular: elipse alta
        double r = EARTH.radius() + 1_000.0;
        double v = EARTH.circularSpeed(r) * 1.2;
        FlightState s = new FlightState(SolarSystem.EARTH, new V3(r, 0, 0), new V3(0, 0, v), 20_000.0, 0.0, 0.0);
        RocketTelemetryPayload t = build(s);
        assertEquals(1_000.0, t.periapsisAltitude(), 0.01);
        assertTrue(t.apoapsisAltitude() > 3_000.0, "apoastro " + t.apoapsisAltitude());
        double semiMajor = (r + (t.apoapsisAltitude() + EARTH.radius())) / 2.0;
        double period = 2.0 * Math.PI * Math.sqrt(semiMajor * semiMajor * semiMajor / EARTH.mu());
        assertEquals(period / 2.0, t.timeToApoapsis(), 1.0, "do periastro ao apoastro é meio período");
    }

    @Test
    void anEscapeTrajectoryHasNoApoapsisAndNoTimeToIt() {
        double r = EARTH.radius() + 1_000.0;
        FlightState s = new FlightState(SolarSystem.EARTH, new V3(r, 0, 0), new V3(0, 0, EARTH.escapeSpeed(r) * 1.1), 0.0, 0.0, 0.0);
        RocketTelemetryPayload t = build(s);
        assertTrue(Double.isInfinite(t.apoapsisAltitude()));
        assertTrue(Double.isNaN(t.timeToApoapsis()));
    }

    @Test
    void aVerticalAscentSplitsTheSpeedIntoVerticalOnly() {
        double r = EARTH.radius() + 300.0;
        FlightState s = new FlightState(SolarSystem.EARTH, new V3(r, 0, 0), new V3(12.0, 0, 0), STATS.fuelCapacityMb(), 0.0, 0.0);
        RocketTelemetryPayload t = build(s);
        assertEquals(12.0, t.verticalSpeed(), 1e-6);
        // subindo na vertical em I, em relação ao chão que gira o foguete anda para o oeste na velocidade da rotação
        assertEquals(FrameBridge.rotationVelocity(SolarSystem.EARTH, CLOCK, 1.0, s.r()).length(), t.horizontalSpeed(), 1e-6);
        assertTrue(t.apoapsisAltitude() > 300.0, "sobe mais");
        assertTrue(t.periapsisAltitude() < 0.0, "a órbita radial cruza o chão");
    }

    @Test
    void fuelDeltaVAndTwrComeFromTheRocketStats() {
        double r = EARTH.radius();
        FlightState s = new FlightState(SolarSystem.EARTH, new V3(r, 0, 0), V3.ZERO, STATS.fuelCapacityMb(), 0.0, 0.0);
        RocketTelemetryPayload t = build(s);
        assertEquals(STATS.fuelCapacityMb(), t.fuelMb(), 0.0);
        assertEquals(STATS.fuelCapacityMb(), t.fuelCapacityMb(), 0.0);
        assertEquals(STATS.deltaV(STATS.fuelCapacityMb()), t.deltaV(), 1e-9);
        assertEquals(STATS.twr(STATS.fuelCapacityMb(), EARTH.surfaceGravity()), t.twr(), 1e-9);
        assertTrue(t.twr() > 1.0, "o foguete de teste sai do chão");
    }

    @Test
    void aroundTheMoonThereIsNoPlannerAndTheBodyIsTheMoon() {
        BodyPhysics moon = BodyPhysics.of(SolarSystem.MOON);
        double r = moon.radius() + 400.0;
        FlightState s = new FlightState(SolarSystem.MOON, new V3(r, 0, 0), new V3(0, 0, moon.circularSpeed(r)), 5_000.0, 0.0, 0.0);
        RocketTelemetryPayload t = RocketTelemetryBuilder.build(s, FlightMode.PARACHUTE, SasMode.OFF, 0.0, false, STATS, CLOCK, 1.0, true);
        assertEquals("moon", t.body());
        assertFalse(t.inSpace());
        assertEquals(-1, t.plannerStatus());
        assertTrue(t.heldForChunks());
        assertEquals(FlightMode.PARACHUTE.ordinal(), t.flightMode());
        assertEquals(400.0, t.altitude(), 1e-6);
    }

    private static FlightState lowOrbit(double clock) {
        double r = EARTH.radius() + 5_600.0;
        double psi = Math.sqrt(EARTH.mu() / (r * r * r)) * clock;
        V3 pos = new V3(r * Math.cos(psi), 0.0, r * Math.sin(psi));
        V3 tangent = new V3(-Math.sin(psi), 0.0, Math.cos(psi));
        return new FlightState(SolarSystem.EARTH, pos, tangent.times(EARTH.circularSpeed(r)), 20_000.0, 0.0, 0.0);
    }

    private static RocketTelemetryPayload buildFor(FlightState s, double clock, int destination) {
        return RocketTelemetryBuilder.build(s, FlightMode.FLIGHT, SasMode.PROGRADE, 0.0, true, STATS, clock, 1.0, false, (byte) 0, (byte) 0, destination);
    }

    @Test
    void theInterplanetaryPlanFollowsTheChosenDestination() {
        double clock = 1_000.0;
        FlightState s = lowOrbit(clock);
        RocketTelemetryPayload mars = buildFor(s, clock, 0);
        RocketTelemetryPayload venus = buildFor(s, clock, 1);
        RocketTelemetryPayload mercury = buildFor(s, clock, 2);
        assertEquals(0, mars.marsDestination());
        assertEquals(1, venus.marsDestination());
        assertEquals(2, mercury.marsDestination());
        for (RocketTelemetryPayload t : new RocketTelemetryPayload[] {mars, venus, mercury}) {
            assertEquals(com.spacehorizons.space.flight.Planner.Status.OK.ordinal(), t.marsStatus());
            assertTrue(t.marsDeltaV() > 25.0 && t.marsDeltaV() < 40.0, "Δv da injeção: " + t.marsDeltaV());
            assertTrue(t.marsTransferTicks() > 20_000.0 && t.marsTransferTicks() < 200_000.0, "tempo de voo: " + t.marsTransferTicks());
        }
        // cada destino tem a sua fase ideal e o seu tempo de voo (Vênus e Mercúrio saem para dentro, Marte para fora)
        assertTrue(mars.marsPhaseIdeal() != venus.marsPhaseIdeal() && venus.marsPhaseIdeal() != mercury.marsPhaseIdeal());
        assertTrue(Math.abs(mars.marsTransferTicks() - mercury.marsTransferTicks()) > 1_000.0);
        // índice fora da lista dá a volta (o byte do NBT é confiável, mas nada quebra)
        int destinations = com.spacehorizons.space.flight.Planner.DESTINATIONS.size();
        assertEquals(1, buildFor(s, clock, destinations + 1).marsDestination());
        assertEquals(destinations - 1, buildFor(s, clock, -1).marsDestination());
    }

    @Test
    void thePlanIsOnlyBuiltAroundTheEarth() {
        double r = BodyPhysics.of(SolarSystem.MOON).radius() + 1_000.0;
        FlightState moon = new FlightState(SolarSystem.MOON, new V3(r, 0, 0), new V3(0, 0, BodyPhysics.of(SolarSystem.MOON).circularSpeed(r)), 20_000.0, 0.0, 0.0);
        assertEquals(-1, buildFor(moon, 1_000.0, 1).marsStatus());
    }

    @Test
    void theExpensivePlanIsReusedWithinTheWindowAndRebuiltWhenSomethingChanges() {
        RocketTelemetryBuilder.PlanCache cache = new RocketTelemetryBuilder.PlanCache();
        double clock = 2_000.0;
        FlightState s = lowOrbit(clock);
        var venus = com.spacehorizons.space.flight.Planner.EARTH_TO_VENUS;
        var first = cache.get(venus, s, clock, 1.0);
        cache.get(venus, s, clock, 1.0);
        assertEquals(1, cache.computations);
        // a nave andou na órbita (posição diferente, mesma órbita): sem conta nova
        cache.get(venus, lowOrbit(clock + 8.0), clock + 8.0, 1.0);
        assertEquals(1, cache.computations, "mesma órbita em outro ponto: reaproveita");
        cache.get(com.spacehorizons.space.flight.Planner.EARTH_TO_MERCURY, s, clock, 1.0);
        assertEquals(2, cache.computations, "outro destino: conta nova");
        cache.get(com.spacehorizons.space.flight.Planner.EARTH_TO_MERCURY, lowOrbit(clock + 50.0), clock + 50.0, 1.0);
        assertEquals(3, cache.computations, "relógio adiante demais: conta nova");
        // uma queima (0,02 b/t a mais) muda a energia: conta nova, mesmo no mesmo relógio
        FlightState burnt = lowOrbit(clock + 50.0);
        burnt = burnt.withRV(burnt.r(), burnt.v().plus(burnt.v().unit().times(0.02)));
        cache.get(com.spacehorizons.space.flight.Planner.EARTH_TO_MERCURY, burnt, clock + 51.0, 1.0);
        assertEquals(4, cache.computations, "órbita mudou de verdade: conta nova");
        // outro corpo (a Lua) não herda o plano da Terra
        double rm = BodyPhysics.of(SolarSystem.MOON).radius() + 1_000.0;
        FlightState moon = new FlightState(SolarSystem.MOON, new V3(rm, 0, 0), new V3(0, 0, BodyPhysics.of(SolarSystem.MOON).circularSpeed(rm)),
                20_000.0, 0.0, 0.0);
        cache.get(com.spacehorizons.space.flight.Planner.EARTH_TO_MERCURY, moon, clock + 52.0, 1.0);
        assertEquals(5, cache.computations, "outro corpo: conta nova");
    }

    /** Voo simulado: telemetria a cada 4 ticks por milhares de ticks; as contas caem pelo menos 5 vezes e o que o painel mostra quase não muda. */
    @Test
    void inSimulatedFlightTheComputationsDropAtLeastFiveFoldAndTheShownNumbersBarelyChange() {
        for (var planner : com.spacehorizons.space.flight.Planner.DESTINATIONS) {
            RocketTelemetryBuilder.PlanCache cache = new RocketTelemetryBuilder.PlanCache();
            int samples = 0;
            double worstPhaseNow = 0.0;
            double worstPhaseIdeal = 0.0;
            java.util.List<Double> waitErrors = new java.util.ArrayList<>();
            java.util.List<Double> baselineErrors = new java.util.ArrayList<>();
            int burnMismatches = 0;
            int compared = 0;
            for (double clock = 20.0; clock < 8_000.0; clock += 4.0) {
                FlightState s = lowOrbit(clock);
                var cached = cache.get(planner, s, clock, 1.0);
                samples++;
                if (samples % 4 != 0) {
                    continue; // a conta de verdade custa até 40 ms: compara com 1 em 4
                }
                var fresh = planner.plan(s, clock, 1.0);
                compared++;
                assertEquals(fresh.status(), cached.status());
                if (!fresh.usable()) {
                    continue;
                }
                worstPhaseNow = Math.max(worstPhaseNow, Math.abs(fresh.currentPhaseDeg() - cached.currentPhaseDeg()));
                if (!Double.isNaN(fresh.idealPhaseDeg())) {
                    worstPhaseIdeal = Math.max(worstPhaseIdeal, Math.abs(fresh.idealPhaseDeg() - cached.idealPhaseDeg()));
                }
                if (!Double.isNaN(fresh.timeToWindowTicks())) {
                    double cachedError = Math.abs(fresh.timeToWindowTicks() - cached.timeToWindowTicks());
                    waitErrors.add(cachedError);
                    // linha de base: a conta exata de 20 ticks antes, descontada do relógio (o pior caso do cache); o salto entre janelas é do próprio planejador
                    var old = planner.plan(lowOrbit(clock - 20.0), clock - 20.0, 1.0);
                    if (old.usable() && !Double.isNaN(old.timeToWindowTicks())) {
                        baselineErrors.add(Math.abs(fresh.timeToWindowTicks() - (old.timeToWindowTicks() - 20.0)));
                    }
                }
                if (fresh.burnNow() != cached.burnNow()) {
                    burnMismatches++;
                }
            }
            // sem cache seria uma conta por telemetria (samples)
            assertTrue(cache.computations * 5 <= samples, planner.destination() + ": " + cache.computations + " contas em " + samples + " telemetrias");
            assertTrue(compared > 100);
            assertEquals(0, burnMismatches, "burnNow igual ao da conta de verdade");
            assertTrue(worstPhaseNow < 0.01, "fase atual: erro máximo " + worstPhaseNow + " grau");
            assertTrue(worstPhaseIdeal < 1.0e-9, "fase ideal: erro máximo " + worstPhaseIdeal + " grau");
            // a contagem descontada pelo relógio: os saltos grandes são do planejador, que troca de janela
            // entre uma conta e outra com a mesma frequência com ou sem cache (a fração acima de 60 ticks não passa da da linha de base)
            java.util.Collections.sort(waitErrors);
            double medianWait = waitErrors.get(waitErrors.size() / 2);
            long bad = waitErrors.stream().filter(e -> e > 60.0).count();
            long baselineBad = baselineErrors.stream().filter(e -> e > 60.0).count();
            assertTrue(bad <= 1.25 * baselineBad * waitErrors.size() / Math.max(1, baselineErrors.size()) + 3, "saltos de janela: " + bad + "/" + waitErrors.size()
                    + " com cache contra " + baselineBad + "/" + baselineErrors.size() + " na linha de base");
            System.out.println("PlanCache " + planner.destination() + ": " + cache.computations + " contas em " + samples + " telemetrias; erro máximo fase atual "
                    + worstPhaseNow + " grau, fase ideal " + worstPhaseIdeal + " grau, contagem mediana " + medianWait + " ticks, saltos de janela " + bad + "/"
                    + waitErrors.size() + " (linha de base " + baselineBad + "/" + baselineErrors.size() + "), burnNow diferente " + burnMismatches);
        }
    }
}
