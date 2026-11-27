package com.spacehorizons.rocket;

import com.spacehorizons.space.SolarSystem;
import com.spacehorizons.space.flight.AttitudeMath.SasMode;
import com.spacehorizons.space.flight.BodyPhysics;
import com.spacehorizons.space.flight.FlightState;
import com.spacehorizons.space.flight.FrameBridge;
import com.spacehorizons.space.flight.Planner;
import com.spacehorizons.space.flight.RouteHazard;
import com.spacehorizons.space.flight.Orbit;
import com.spacehorizons.space.flight.RocketStats;
import com.spacehorizons.space.flight.TransferPlanner;
import com.spacehorizons.space.flight.V3;

/**
 * Monta a telemetria do painel a partir do estado de voo (lógica pura): órbita (apoastro, periastro, inclinação, tempo até o
 * apoastro), velocidades, combustível e delta-v, TWR local e o planejador da Lua quando em órbita da Terra.
 */
public final class RocketTelemetryBuilder {
    /**
     * O plano do painel custa de 1 a 40 ms por conta (a tabela de fase ideal de cada par é montada na primeira vez e guardada): o cache refaz a
     * conta só quando o par, o destino, a órbita ou o relógio mudam o bastante para o resultado mudar, e não a cada telemetria de cada foguete.
     */
    static final PlanCache PLAN_CACHE = new PlanCache();

    private RocketTelemetryBuilder() {
    }

    /**
     * Guarda o último plano calculado de um par e o reaproveita por até {@link #REUSE_TICKS} de relógio, desde que a órbita seja a mesma (energia
     * e momento angular específicos e raio quase iguais: uma queima muda a energia, o voo livre não). O que o painel mostra é corrigido a cada
     * telemetria sem refazer a conta: a fase atual do destino (uma chamada barata ao relógio), a fase ideal do ponto da órbita (uma consulta à
     * tabela já montada) e a contagem até a janela, que desconta o relógio decorrido. Perto da janela (ou com a queima valendo) a conta é refeita.
     */
    static final class PlanCache {
        /**
         * Quantos ticks de relógio o plano guardado vale: 1 s. O painel mostra a contagem em segundos inteiros e a fase em décimos de grau, e a
         * fase do destino anda ~0,0003 grau por tick, então nada que vem da conta pesada muda de modo visível em 20 ticks; o que muda mais
         * depressa (o ponto da nave na órbita) vem da consulta barata.
         */
        static final double REUSE_TICKS = 20.0;
        /** Tolerância relativa da energia e do momento angular específicos: uma queima de 0,01 b/t já passa disso por uma ordem de grandeza. */
        static final double ORBIT_TOLERANCE = 1.0e-4;
        /** Quanto o raio pode variar (blocos) numa órbita elíptica: o plano trata a órbita como circular no raio de agora. */
        static final double RADIUS_TOLERANCE = 100.0;
        private Planner planner;
        private SolarSystem.Body body;
        private double clock = Double.NaN;
        private double clockRate;
        private double energy;
        private double momentum;
        private double radius;
        private Planner.Plan plan;
        /** Quantas contas de verdade foram feitas (testes). */
        int computations;

        synchronized Planner.Plan get(Planner planner, FlightState s, double clock, double clockRate) {
            double mu = BodyPhysics.of(s.body()).mu();
            double r = s.r().length();
            double energy = 0.5 * s.v().lengthSquared() - mu / r;
            double momentum = s.r().cross(s.v()).length();
            if (this.plan != null && planner == this.planner && s.body() == this.body && clockRate == this.clockRate
                    && clock >= this.clock && clock - this.clock <= REUSE_TICKS
                    && Math.abs(energy - this.energy) <= ORBIT_TOLERANCE * Math.abs(this.energy)
                    && Math.abs(momentum - this.momentum) <= ORBIT_TOLERANCE * this.momentum
                    && Math.abs(r - this.radius) <= RADIUS_TOLERANCE) {
                Planner.Plan reused = advance(planner, s, clock);
                if (reused != null) {
                    return reused;
                }
            }
            this.plan = planner.plan(s, clock, clockRate);
            this.planner = planner;
            this.body = s.body();
            this.clock = clock;
            this.clockRate = clockRate;
            this.energy = energy;
            this.momentum = momentum;
            this.radius = r;
            this.computations++;
            return this.plan;
        }

        /** O plano guardado posto em dia para {@code clock}, ou null se está perto demais da janela (ou fora de órbita) para valer sem refazer. */
        private Planner.Plan advance(Planner planner, FlightState s, double clock) {
            Planner.Plan p = this.plan;
            if (!p.usable()) {
                return p;
            }
            double ideal = planner.idealPhaseDeg(s);
            if (p.burnNow() || Double.isNaN(ideal) != Double.isNaN(p.idealPhaseDeg())) {
                return null;
            }
            double current = Math.toDegrees(planner.phaseAhead(clock));
            double error = Double.NaN;
            if (!Double.isNaN(ideal)) {
                error = (current - ideal) % 360.0;
                error = error > 180.0 ? error - 360.0 : error <= -180.0 ? error + 360.0 : error;
                if (Math.abs(error) <= Planner.WINDOW_HALF_ANGLE_DEG + 1.0) {
                    return null;
                }
            }
            double wait = p.timeToWindowTicks() - (clock - this.clock);
            if (!Double.isNaN(wait) && wait < 2.0 * REUSE_TICKS) {
                return null;
            }
            return new Planner.Plan(p.status(), p.prograde(), current, ideal, error, p.injectionDeltaV(), p.transferTicks(), wait, false,
                    p.burnAngleDeg());
        }
    }

    /**
     * A telemetria do estado {@code s} no relógio {@code clock} (taxa {@code clockRate}). {@code mode} é o modo de voo,
     * {@code sas} o do SAS, {@code throttle} o acelerador aplicado, {@code inSpace} se o foguete está na dimensão de espaço e
     * {@code held} se o passo está segurado esperando chunks.
     */
    public static RocketTelemetryPayload build(FlightState s, FlightMode mode, SasMode sas, double throttle, boolean inSpace,
            RocketStats stats, double clock, double clockRate, boolean held) {
        return build(s, mode, sas, throttle, inSpace, stats, clock, clockRate, held, (byte) 0, (byte) 0);
    }

    /** Idem, com o estado da pré-carga do local de pouso ({@code landingState} 0, 1 ou 2 e a porcentagem de chunks carregados). */
    public static RocketTelemetryPayload build(FlightState s, FlightMode mode, SasMode sas, double throttle, boolean inSpace,
            RocketStats stats, double clock, double clockRate, boolean held, byte landingState, byte landingPercent) {
        return build(s, mode, sas, throttle, inSpace, stats, clock, clockRate, held, landingState, landingPercent, 0);
    }

    /**
     * Idem, com o destino escolhido no painel ({@code destination}: índice em {@link Planner#DESTINATIONS}, Marte, Vênus ou Mercúrio): o plano
     * interplanetário da telemetria (campos {@code mars*}) é o do par Terra → destino, com a janela, o Δv da injeção e o tempo de voo.
     */
    public static RocketTelemetryPayload build(FlightState s, FlightMode mode, SasMode sas, double throttle, boolean inSpace,
            RocketStats stats, double clock, double clockRate, boolean held, byte landingState, byte landingPercent, int destination) {
        BodyPhysics bp = BodyPhysics.of(s.body());
        V3 r = s.r();
        V3 up = r.unit();
        V3 groundRelative = s.v().minus(FrameBridge.rotationVelocity(s.body(), clock, clockRate, r));
        double radial = groundRelative.dot(up);
        double horizontal = groundRelative.minus(up.times(radial)).length();

        Orbit orbit = Orbit.of(s, clock);
        double apoapsis = orbit.bound() ? orbit.apoapsis() - bp.radius() : Double.POSITIVE_INFINITY;
        double periapsis = orbit.periapsis() - bp.radius();
        double timeToApoapsis = orbit.bound() ? orbit.timeTo(Math.PI) : Double.NaN;

        byte plannerStatus = -1;
        float phaseNow = 0.0F;
        float phaseIdeal = 0.0F;
        float tliDeltaV = 0.0F;
        boolean burnNow = false;
        if (s.body() == SolarSystem.EARTH) {
            TransferPlanner.Plan plan = TransferPlanner.moon(s, clock, clockRate);
            plannerStatus = (byte) plan.status().ordinal();
            if (plan.usable()) {
                phaseNow = (float) plan.currentPhaseDeg();
                phaseIdeal = (float) plan.idealPhaseDeg();
                tliDeltaV = (float) plan.tliDeltaV();
                burnNow = plan.burnNow();
            }
        }
        byte marsStatus = -1;
        float marsPhaseNow = 0.0F;
        float marsPhaseIdeal = Float.NaN;
        float marsDeltaV = 0.0F;
        boolean marsBurnNow = false;
        float marsTimeToBurn = Float.NaN;
        float marsTransferTicks = Float.NaN;
        String marsHazardBody = "";
        byte destinationIndex = (byte) Math.floorMod(destination, Planner.DESTINATIONS.size());
        Planner marsPlanner = Planner.destinationAt(destination);
        if (s.body() == SolarSystem.EARTH) {
            Planner.Plan mars = PLAN_CACHE.get(marsPlanner, s, clock, clockRate);
            marsStatus = (byte) mars.status().ordinal();
            if (mars.usable()) {
                marsPhaseNow = (float) mars.currentPhaseDeg();
                marsPhaseIdeal = (float) mars.idealPhaseDeg();
                marsDeltaV = (float) mars.injectionDeltaV();
                marsBurnNow = mars.burnNow();
                marsTimeToBurn = (float) mars.timeToWindowTicks();
                marsTransferTicks = (float) mars.transferTicks();
                if (mars.burnNow()) {
                    FlightState postBurn = s.withRV(s.r(), s.v().plus(s.v().unit().times(mars.injectionDeltaV())));
                    RouteHazard.Hazard hazard = RouteHazard.firstHazard(marsPlanner, postBurn, clock, mars.transferTicks(), true);
                    if (hazard != null) {
                        marsHazardBody = hazard.body().planet().id().getPath();
                    }
                }
            }
        } else if (s.body() == SolarSystem.SUN) {
            Planner.Arrival arrival = marsPlanner.arrival(s, clock, marsPlanner.horizon());
            if (arrival != null) {
                marsTransferTicks = (float) arrival.ticksToEntry();
                RouteHazard.Hazard hazard = RouteHazard.firstHazard(marsPlanner, s, clock, arrival.ticksToEntry(), true);
                if (hazard != null) {
                    marsHazardBody = hazard.body().planet().id().getPath();
                }
            }
        }
        // o foguete químico (Tier 1) com a conta de sempre; com motores do Tier 2, a carga por combustível (o painel mostra o total com massa)
        boolean chemical = stats.chemicalOnly() && s.fuel().onlyChemical();
        double fuelMb = chemical ? s.fuelMb() : s.fuel().propellantMb();
        double deltaV = chemical ? stats.deltaV(s.fuelMb()) : stats.deltaV(s.fuel());
        double twr = chemical ? stats.twr(s.fuelMb(), bp.gravityAt(r.length())) : stats.twr(s.fuel(), bp.gravityAt(r.length()));
        return new RocketTelemetryPayload(s.body().planet().id().getPath(), inSpace, bp.altitude(r.length()), radial, horizontal,
                s.v().length(), apoapsis, periapsis, Math.toDegrees(orbit.inclination()), timeToApoapsis, fuelMb,
                stats.fuelCapacityMb(), deltaV, twr, (float) throttle,
                (byte) sas.ordinal(), (byte) mode.ordinal(), (float) s.heat(), (float) s.chute(), plannerStatus, phaseNow, phaseIdeal,
                tliDeltaV, burnNow, held, landingState, landingPercent, marsStatus, marsPhaseNow, marsPhaseIdeal, marsDeltaV, marsBurnNow, marsTimeToBurn,
                destinationIndex, marsTransferTicks, marsHazardBody);
    }
}
