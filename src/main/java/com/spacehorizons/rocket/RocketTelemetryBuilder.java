package com.spacehorizons.rocket;

import com.spacehorizons.space.SolarSystem;
import com.spacehorizons.space.flight.AttitudeMath.SasMode;
import com.spacehorizons.space.flight.BodyPhysics;
import com.spacehorizons.space.flight.FlightState;
import com.spacehorizons.space.flight.FrameBridge;
import com.spacehorizons.space.flight.Planner;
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
     * conta só quando o par, o relógio ou o ponto da órbita mudam o bastante para o resultado mudar, e não a cada telemetria de cada foguete.
     */
    static final PlanCache PLAN_CACHE = new PlanCache();

    private RocketTelemetryBuilder() {
    }

    /** Guarda o último plano calculado de um par: vale para o mesmo par, no mesmo relógio (ou até {@link #REUSE_TICKS} depois) e no mesmo ponto da órbita. */
    static final class PlanCache {
        /** Quantos ticks de relógio o plano guardado vale (a telemetria sai a cada 4 ticks; vários pilotos no mesmo ponto dividem a conta). */
        static final double REUSE_TICKS = 2.0;
        private Planner planner;
        private double clock = Double.NaN;
        private double rx;
        private double ry;
        private double rz;
        private Planner.Plan plan;
        /** Quantas contas de verdade foram feitas (testes). */
        int computations;

        synchronized Planner.Plan get(Planner planner, FlightState s, double clock, double clockRate) {
            V3 r = s.r();
            if (this.plan != null && planner == this.planner && clock >= this.clock && clock - this.clock <= REUSE_TICKS
                    && Math.abs(r.x() - this.rx) < 1.0 && Math.abs(r.y() - this.ry) < 1.0 && Math.abs(r.z() - this.rz) < 1.0) {
                return this.plan;
            }
            this.plan = planner.plan(s, clock, clockRate);
            this.planner = planner;
            this.clock = clock;
            this.rx = r.x();
            this.ry = r.y();
            this.rz = r.z();
            this.computations++;
            return this.plan;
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
        byte destinationIndex = (byte) Math.floorMod(destination, Planner.DESTINATIONS.size());
        if (s.body() == SolarSystem.EARTH) {
            Planner.Plan mars = PLAN_CACHE.get(Planner.destinationAt(destination), s, clock, clockRate);
            marsStatus = (byte) mars.status().ordinal();
            if (mars.usable()) {
                marsPhaseNow = (float) mars.currentPhaseDeg();
                marsPhaseIdeal = (float) mars.idealPhaseDeg();
                marsDeltaV = (float) mars.injectionDeltaV();
                marsBurnNow = mars.burnNow();
                marsTimeToBurn = (float) mars.timeToWindowTicks();
                marsTransferTicks = (float) mars.transferTicks();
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
                destinationIndex, marsTransferTicks);
    }
}
