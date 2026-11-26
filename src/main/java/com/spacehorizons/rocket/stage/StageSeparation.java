package com.spacehorizons.rocket.stage;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.joml.Quaternionfc;
import org.joml.Vector3f;

import com.spacehorizons.rocket.PortraitChange;
import com.spacehorizons.rocket.RocketPortrait;
import com.spacehorizons.space.SolarSystem;
import com.spacehorizons.space.flight.FlightState;
import com.spacehorizons.space.flight.FrameBridge;
import com.spacehorizons.space.flight.FrameBridge.Local;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class StageSeparation {
    public static final double DEFAULT_SEPARATION_SPEED = 0.25;
    public static final double DEFAULT_SPAWN_OFFSET = 1.5;
    public static final double MAX_SPACE_DISTANCE = 2048.0;
    public static final long MAX_SPACE_AGE_TICKS = 12000L;
    public static final long MAX_ATMOSPHERE_AGE_TICKS = 6000L;

    private StageSeparation() {
    }

    public static List<PortraitChange> cutBottomStageChanges(RocketPortrait portrait) {
        if (portrait.isEmpty() || portrait.stageCount() <= 1) {
            return List.of();
        }
        List<PortraitChange> changes = new ArrayList<>();
        for (int y = 0; y < portrait.sizeY; y++) {
            for (int z = 0; z < portrait.sizeZ; z++) {
                for (int x = 0; x < portrait.sizeX; x++) {
                    if (!portrait.get(x, y, z).isAir() && portrait.stageOf(x, y, z) == 0) {
                        changes.add(new PortraitChange(BlockPos.asLong(x, y, z), 0, true, null));
                    }
                }
            }
        }
        return changes;
    }

    public static RocketPortrait extractBottomStagePortrait(RocketPortrait portrait) {
        if (portrait.isEmpty() || portrait.stageCount() <= 1) {
            return RocketPortrait.EMPTY;
        }
        List<PortraitChange> changes = new ArrayList<>();
        for (int y = 0; y < portrait.sizeY; y++) {
            for (int z = 0; z < portrait.sizeZ; z++) {
                for (int x = 0; x < portrait.sizeX; x++) {
                    if (!portrait.get(x, y, z).isAir() && portrait.stageOf(x, y, z) != 0) {
                        changes.add(new PortraitChange(BlockPos.asLong(x, y, z), 0, true, null));
                    }
                }
            }
        }
        if (changes.isEmpty()) {
            return RocketPortrait.EMPTY;
        }
        RocketPortrait extracted = portrait.withChanges(UUID.randomUUID(), changes);
        return extracted.isEmpty() ? RocketPortrait.EMPTY : extracted;
    }

    public static Vec3 separationImpulse(Quaternionfc attitude, double speed) {
        Vector3f back = new Vector3f(0.0F, -1.0F, 0.0F);
        attitude.transform(back);
        return new Vec3(back.x * speed, back.y * speed, back.z * speed);
    }

    public static Vec3 separationSpawnPosition(Vec3 rocketPos, Quaternionfc attitude, double offset) {
        return rocketPos.add(separationImpulse(attitude, offset));
    }

    public static Vec3 worldVelocityFromState(FlightState state, SolarSystem.@Nullable Body body, double clock, double rate) {
        if (body == null) {
            return new Vec3(state.v().x(), state.v().y(), state.v().z());
        }
        Local l = FrameBridge.toDimension(body, clock, rate, state.r(), state.v());
        return new Vec3(l.vx(), l.vy(), l.vz());
    }

    public static boolean shouldDiscardInSpace(double distanceToActiveRocket, long ageTicks) {
        if (ageTicks >= MAX_SPACE_AGE_TICKS) {
            return true;
        }
        return distanceToActiveRocket >= 0.0 && distanceToActiveRocket > MAX_SPACE_DISTANCE;
    }

    public static boolean shouldDiscardInAtmosphere(boolean chunkLoaded, long ageTicks) {
        return !chunkLoaded || ageTicks >= MAX_ATMOSPHERE_AGE_TICKS;
    }
}
