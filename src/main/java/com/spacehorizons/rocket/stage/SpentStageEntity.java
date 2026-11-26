package com.spacehorizons.rocket.stage;

import java.util.List;
import java.util.UUID;

import org.joml.Quaternionf;
import org.joml.Quaternionfc;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

import com.mojang.serialization.Codec;
import com.spacehorizons.SpaceHorizons;
import com.spacehorizons.planet.PlanetDefinition;
import com.spacehorizons.planet.Planets;
import com.spacehorizons.rocket.RocketCrash;
import com.spacehorizons.rocket.RocketEntity;
import com.spacehorizons.rocket.RocketPortrait;
import com.spacehorizons.space.SolarSystem;
import com.spacehorizons.space.flight.BodyPhysics;
import com.spacehorizons.space.SpaceDimension;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.entity.IEntityWithComplexSpawn;

public class SpentStageEntity extends Entity implements IEntityWithComplexSpawn {
    private static final Codec<List<Float>> QUATERNION_CODEC = Codec.FLOAT.listOf(4, 4);
    private static final double DRAG_COEFF = 0.004;

    private RocketPortrait portrait = RocketPortrait.EMPTY;
    private final Quaternionf attitude = new Quaternionf();
    private long ageTicks = 0L;
    private @Nullable UUID ownerRocketId;
    private @Nullable Vec3 virtualPos;
    private Vec3 virtualVel = Vec3.ZERO;

    public SpentStageEntity(EntityType<? extends SpentStageEntity> type, Level level) {
        super(type, level);
        this.noPhysics = false;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
    }

    public RocketPortrait portrait() {
        return this.portrait;
    }

    public void setPortrait(RocketPortrait portrait) {
        this.portrait = portrait == null ? RocketPortrait.EMPTY : portrait;
        this.refreshDimensions();
    }

    public Quaternionfc attitude() {
        return this.attitude;
    }

    public void setAttitude(Quaternionfc attitude) {
        this.attitude.set(attitude);
    }

    public void setOwnerRocket(@Nullable UUID ownerRocketId) {
        this.ownerRocketId = ownerRocketId;
    }

    public void setVirtualSpaceState(Vec3 pos, Vec3 vel) {
        this.virtualPos = pos;
        this.virtualVel = vel;
    }

    public @Nullable Vec3 virtualPos() {
        return this.virtualPos;
    }

    public Vector3f pivotLocal() {
        if (this.portrait.isEmpty()) {
            return new Vector3f();
        }
        return new Vector3f(this.portrait.sizeX * 0.5F, this.portrait.sizeY * 0.5F, this.portrait.sizeZ * 0.5F);
    }

    @Override
    public EntityDimensions getDimensions(Pose pose) {
        if (this.portrait.isEmpty()) {
            return super.getDimensions(pose);
        }
        float w = Math.max(1.0F, Math.max(this.portrait.sizeX, this.portrait.sizeZ));
        float h = Math.max(1.0F, this.portrait.sizeY);
        return EntityDimensions.scalable(w, h);
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        return false;
    }

    @Override
    public void tick() {
        super.tick();
        if (!(this.level() instanceof ServerLevel level)) {
            return;
        }
        if (this.portrait.isEmpty()) {
            this.discard();
            return;
        }
        this.ageTicks++;
        if (SpaceDimension.is(level)) {
            tickSpace(level);
        } else {
            tickAtmosphere(level);
        }
    }

    private void tickSpace(ServerLevel level) {
        double dist = -1.0;
        if (this.ownerRocketId != null) {
            Entity owner = level.getEntity(this.ownerRocketId);
            if (owner != null) {
                if (this.virtualPos != null && owner instanceof RocketEntity r && r.isVirtual()) {
                    Vec3 ownerVirtual = r.virtualSpacePosition(1.0F);
                    if (ownerVirtual != null) {
                        dist = ownerVirtual.distanceTo(this.virtualPos);
                    }
                } else {
                    dist = owner.position().distanceTo(this.position());
                }
            }
        }
        if (StageSeparation.shouldDiscardInSpace(dist, this.ageTicks)) {
            this.discard();
            return;
        }
        if (this.virtualPos != null) {
            this.virtualPos = this.virtualPos.add(this.virtualVel);
        } else {
            Vec3 vel = this.getDeltaMovement();
            this.setPos(this.getX() + vel.x, this.getY() + vel.y, this.getZ() + vel.z);
        }
    }

    private void tickAtmosphere(ServerLevel level) {
        boolean loaded = level.hasChunk(this.blockPosition().getX() >> 4, this.blockPosition().getZ() >> 4);
        if (StageSeparation.shouldDiscardInAtmosphere(loaded, this.ageTicks)) {
            this.discard();
            return;
        }
        PlanetDefinition planet = Planets.forLevel(level).orElse(null);
        SolarSystem.Body body = planet == null ? null : SolarSystem.bodyOf(planet).orElse(null);
        double gravity = body != null ? BodyPhysics.of(body).surfaceGravity() : 0.08;
        double density = body != null ? BodyPhysics.of(body).atmosphere().density(this.getY()) : 0.0;

        Vec3 vel = this.getDeltaMovement();
        double drag = Math.max(0.0, 1.0 - DRAG_COEFF * density * vel.length());
        Vec3 nextVel = new Vec3(vel.x * drag, (vel.y - gravity) * drag, vel.z * drag);
        this.setDeltaMovement(nextVel);
        this.move(MoverType.SELF, nextVel);

        if (this.onGround() || this.verticalCollision) {
            RocketCrash.crashPortrait(level, this.portrait, this.position(), nextVel.length(), null);
            this.discard();
        }
    }

    @Override
    public void writeSpawnData(RegistryFriendlyByteBuf buffer) {
        RocketPortrait.write(buffer, this.portrait);
        buffer.writeFloat(this.attitude.x);
        buffer.writeFloat(this.attitude.y);
        buffer.writeFloat(this.attitude.z);
        buffer.writeFloat(this.attitude.w);
    }

    @Override
    public void readSpawnData(RegistryFriendlyByteBuf buffer) {
        this.setPortrait(RocketPortrait.read(buffer));
        this.attitude.set(buffer.readFloat(), buffer.readFloat(), buffer.readFloat(), buffer.readFloat());
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        output.store("Portrait", CompoundTag.CODEC, this.portrait.save());
        output.store("Attitude", QUATERNION_CODEC, List.of(this.attitude.x, this.attitude.y, this.attitude.z, this.attitude.w));
        output.putLong("AgeTicks", this.ageTicks);
        if (this.ownerRocketId != null) {
            output.putString("OwnerRocket", this.ownerRocketId.toString());
        }
        if (this.virtualPos != null) {
            output.putDouble("VirtualX", this.virtualPos.x);
            output.putDouble("VirtualY", this.virtualPos.y);
            output.putDouble("VirtualZ", this.virtualPos.z);
            output.putDouble("VirtualVx", this.virtualVel.x);
            output.putDouble("VirtualVy", this.virtualVel.y);
            output.putDouble("VirtualVz", this.virtualVel.z);
        }
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        input.read("Portrait", CompoundTag.CODEC).ifPresent(tag -> {
            try {
                this.setPortrait(RocketPortrait.load(input.lookup(), tag));
            } catch (IllegalArgumentException e) {
                SpaceHorizons.LOGGER.error("Retrato do estágio solto corrompido", e);
            }
        });
        input.read("Attitude", QUATERNION_CODEC).ifPresent(q -> this.attitude.set(q.get(0), q.get(1), q.get(2), q.get(3)));
        this.ageTicks = input.getLongOr("AgeTicks", 0L);
        String ownerStr = input.getStringOr("OwnerRocket", "");
        if (!ownerStr.isEmpty()) {
            try {
                this.ownerRocketId = UUID.fromString(ownerStr);
            } catch (IllegalArgumentException ignored) {
                this.ownerRocketId = null;
            }
        }
        if (input.getDoubleOr("VirtualX", Double.NaN) == input.getDoubleOr("VirtualX", Double.NaN)) {
            double vx = input.getDoubleOr("VirtualX", 0.0);
            double vy = input.getDoubleOr("VirtualY", 0.0);
            double vz = input.getDoubleOr("VirtualZ", 0.0);
            this.virtualPos = new Vec3(vx, vy, vz);
            this.virtualVel = new Vec3(
                    input.getDoubleOr("VirtualVx", 0.0),
                    input.getDoubleOr("VirtualVy", 0.0),
                    input.getDoubleOr("VirtualVz", 0.0));
        }
    }
}
