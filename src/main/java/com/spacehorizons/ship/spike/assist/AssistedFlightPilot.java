package com.spacehorizons.ship.spike.assist;

import org.joml.Quaterniond;
import org.joml.Vector3d;

import com.spacehorizons.ship.ShipFlight;
import com.spacehorizons.space.SolarSystem;
import com.spacehorizons.space.flight.BodyPhysics;
import com.spacehorizons.space.flight.FlightState;
import com.spacehorizons.space.flight.HorizontalBurn;
import com.spacehorizons.space.flight.LunarPlanner;
import com.spacehorizons.space.flight.RocketStats;
import com.spacehorizons.space.flight.TransferPlanner;
import com.spacehorizons.space.flight.V3;

public final class AssistedFlightPilot {
    public enum Phase {
        WAITING_WINDOW,
        ALIGNING_TLI,
        BURNING_TLI,
        COASTING,
        ALIGNING_CORRECTION,
        BURNING_CORRECTION,
        ARRIVED,
        REFUSED,
        ABORTED
    }

    public static final double ALIGNMENT_TOLERANCE_DEG = 5.0;
    public static final double DEFAULT_LUNAR_PERIAPSIS_ALTITUDE = 500.0;
    public static final double DEFAULT_CORRECTION_MARGIN_DV = 0.25;
    private static final int[] CORRECTION_SCHEDULE_TICKS = {250, 6_000, 12_000, 16_000};

    private final SolarSystem.Body target;
    private final RocketStats stats;
    private final double targetPeriapsisAltitude;
    private final double correctionMarginDv;

    private Phase phase = Phase.WAITING_WINDOW;
    private boolean checkedFuel = false;
    private double refusedMissingDv = 0.0;
    private double refusedRequiredDv = 0.0;
    private double refusedAvailableDv = 0.0;
    private double tliRemainingDv = 0.0;
    private int coastTicks = 0;
    private int nextCorrectionIndex = 0;
    private V3 correctionDirection = V3.ZERO;
    private double correctionRemainingDv = 0.0;
    private double totalDeltaVSpent = 0.0;

    public AssistedFlightPilot(SolarSystem.Body target, RocketStats stats) {
        this(target, stats, DEFAULT_LUNAR_PERIAPSIS_ALTITUDE, DEFAULT_CORRECTION_MARGIN_DV);
    }

    public AssistedFlightPilot(SolarSystem.Body target, RocketStats stats, double targetPeriapsisAltitude, double correctionMarginDv) {
        this.target = target;
        this.stats = stats;
        this.targetPeriapsisAltitude = targetPeriapsisAltitude;
        this.correctionMarginDv = correctionMarginDv;
    }

    public Phase phase() {
        return this.phase;
    }

    public boolean isRefused() {
        return this.phase == Phase.REFUSED;
    }

    public double refusedMissingDv() {
        return this.refusedMissingDv;
    }

    public double refusedRequiredDv() {
        return this.refusedRequiredDv;
    }

    public double refusedAvailableDv() {
        return this.refusedAvailableDv;
    }

    public double totalDeltaVSpent() {
        return this.totalDeltaVSpent;
    }

    public ShipFlight.Command step(ShipFlight.State state, double clock, double clockRate) {
        if (this.target != SolarSystem.MOON) {
            this.phase = Phase.ABORTED;
            return ShipFlight.Command.IDLE;
        }
        FlightState orbit = state.orbit();
        if (!this.checkedFuel) {
            this.checkedFuel = true;
            if (!checkFuelSufficiency(orbit, clock, clockRate)) {
                return ShipFlight.Command.IDLE;
            }
        }
        return switch (this.phase) {
            case WAITING_WINDOW -> stepWaitingWindow(state, orbit, clock, clockRate);
            case ALIGNING_TLI -> stepAligningTli(state, orbit);
            case BURNING_TLI -> stepBurningTli(state, orbit);
            case COASTING -> stepCoasting(state, orbit, clock);
            case ALIGNING_CORRECTION -> stepAligningCorrection(state, orbit);
            case BURNING_CORRECTION -> stepBurningCorrection(state, orbit);
            case ARRIVED, REFUSED, ABORTED -> ShipFlight.Command.IDLE;
        };
    }

    private boolean checkFuelSufficiency(FlightState orbit, double clock, double clockRate) {
        if (orbit.body() == SolarSystem.MOON) {
            this.phase = Phase.ARRIVED;
            return true;
        }
        double tliDv;
        TransferPlanner.Plan plan = TransferPlanner.moon(orbit, clock, clockRate);
        if (plan != null && plan.usable()) {
            tliDv = plan.tliDeltaV();
        } else {
            tliDv = estimateHohmannDv(orbit);
        }
        double required = tliDv + this.correctionMarginDv;
        double available = this.stats.deltaV(orbit.fuelMb());
        if (available < required) {
            this.phase = Phase.REFUSED;
            this.refusedRequiredDv = required;
            this.refusedAvailableDv = available;
            this.refusedMissingDv = required - available;
            return false;
        }
        return true;
    }

    private static double estimateHohmannDv(FlightState orbit) {
        BodyPhysics bp = BodyPhysics.of(orbit.body());
        double r = orbit.r().length();
        double d = SolarSystem.EARTH_MOON_DISTANCE;
        double needed = Math.sqrt(bp.mu() * (2.0 / r - 2.0 / (r + d)));
        return Math.max(0.0, needed - orbit.v().length());
    }

    private ShipFlight.Command stepWaitingWindow(ShipFlight.State state, FlightState orbit, double clock, double clockRate) {
        if (orbit.body() == SolarSystem.MOON) {
            this.phase = Phase.ARRIVED;
            return ShipFlight.Command.IDLE;
        }
        TransferPlanner.Plan plan = TransferPlanner.moon(orbit, clock, clockRate);
        if (plan != null && plan.usable() && plan.burnNow()) {
            this.tliRemainingDv = plan.tliDeltaV();
            this.phase = Phase.ALIGNING_TLI;
            return stepAligningTli(state, orbit);
        }
        return steerTowards(state, orbit.v().unit(), 0.0);
    }

    private ShipFlight.Command stepAligningTli(ShipFlight.State state, FlightState orbit) {
        V3 dir = tliDirection(orbit);
        if (angleDegrees(state, dir) <= ALIGNMENT_TOLERANCE_DEG) {
            this.phase = Phase.BURNING_TLI;
            return stepBurningTli(state, orbit);
        }
        return steerTowards(state, dir, 0.0);
    }

    private ShipFlight.Command stepBurningTli(ShipFlight.State state, FlightState orbit) {
        double remaining = this.tliRemainingDv;
        V3 dir = tliDirection(orbit);
        if (remaining <= 0.01 || orbit.fuelMb() <= 1.0) {
            this.phase = Phase.COASTING;
            this.coastTicks = 0;
            this.nextCorrectionIndex = 0;
            return steerTowards(state, orbit.v().unit(), 0.0);
        }
        if (angleDegrees(state, dir) > ALIGNMENT_TOLERANCE_DEG * 2.0) {
            this.phase = Phase.ALIGNING_TLI;
            return steerTowards(state, dir, 0.0);
        }
        double accel = this.stats.acceleration(orbit.fuelMb(), 1.0);
        double throttle = accel > 1.0e-9 ? Math.max(0.04, Math.min(1.0, remaining / accel)) : 0.0;
        double dvStep = Math.min(remaining, accel * throttle);
        this.tliRemainingDv -= dvStep;
        this.totalDeltaVSpent += dvStep;
        return steerTowards(state, dir, throttle);
    }

    private V3 tliDirection(FlightState orbit) {
        return orbit.v().unit();
    }

    private ShipFlight.Command stepCoasting(ShipFlight.State state, FlightState orbit, double clock) {
        if (orbit.body() == SolarSystem.MOON) {
            this.phase = Phase.ARRIVED;
            return ShipFlight.Command.IDLE;
        }
        this.coastTicks++;
        if (this.nextCorrectionIndex < CORRECTION_SCHEDULE_TICKS.length
                && this.coastTicks >= CORRECTION_SCHEDULE_TICKS[this.nextCorrectionIndex]) {
            this.nextCorrectionIndex++;
            LunarPlanner.Correction corr = LunarPlanner.correction(orbit, clock, this.targetPeriapsisAltitude, true, V3.ZERO, 40_000);
            if (corr != null && corr.deltaV().length() > 0.005) {
                this.correctionDirection = corr.deltaV().unit();
                this.correctionRemainingDv = corr.deltaV().length();
                this.phase = Phase.ALIGNING_CORRECTION;
                return stepAligningCorrection(state, orbit);
            }
        }
        return steerTowards(state, orbit.v().unit(), 0.0);
    }

    private ShipFlight.Command stepAligningCorrection(ShipFlight.State state, FlightState orbit) {
        if (orbit.body() == SolarSystem.MOON) {
            this.phase = Phase.ARRIVED;
            return ShipFlight.Command.IDLE;
        }
        if (angleDegrees(state, this.correctionDirection) <= ALIGNMENT_TOLERANCE_DEG) {
            this.phase = Phase.BURNING_CORRECTION;
            return stepBurningCorrection(state, orbit);
        }
        return steerTowards(state, this.correctionDirection, 0.0);
    }

    private ShipFlight.Command stepBurningCorrection(ShipFlight.State state, FlightState orbit) {
        if (orbit.body() == SolarSystem.MOON) {
            this.phase = Phase.ARRIVED;
            return ShipFlight.Command.IDLE;
        }
        if (this.correctionRemainingDv <= 0.005 || orbit.fuelMb() <= 1.0) {
            this.phase = Phase.COASTING;
            return steerTowards(state, orbit.v().unit(), 0.0);
        }
        double accel = this.stats.acceleration(orbit.fuelMb(), 1.0);
        double throttle = accel > 1.0e-9 ? Math.max(0.04, Math.min(1.0, this.correctionRemainingDv / accel)) : 0.0;
        double dvStep = Math.min(this.correctionRemainingDv, accel * throttle);
        this.correctionRemainingDv -= dvStep;
        this.totalDeltaVSpent += dvStep;
        return steerTowards(state, this.correctionDirection, throttle);
    }

    public static double angleDegrees(ShipFlight.State state, V3 targetDir) {
        V3 forward = ShipFlight.forward(state.attitude());
        double dot = Math.max(-1.0, Math.min(1.0, forward.dot(targetDir.unit())));
        return Math.toDegrees(Math.acos(dot));
    }

    private static ShipFlight.Command steerTowards(ShipFlight.State state, V3 targetDir, double throttle) {
        V3 dir = targetDir.unit();
        Vector3d local = new Quaterniond(state.attitude()).conjugate().transform(new Vector3d(dir.x(), dir.y(), dir.z()));
        double kp = 4.0;
        double kd = 12.0;
        V3 spin = state.spin();
        double pitch = clamp(-kp * local.z + kd * spin.x());
        double yaw = clamp(kp * local.x + kd * spin.z());
        double roll = clamp(-kd * spin.y());
        return new ShipFlight.Command(pitch, yaw, roll, throttle, false);
    }

    private static double clamp(double v) {
        return Math.max(-1.0, Math.min(1.0, v));
    }
}
