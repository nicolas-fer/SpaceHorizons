package com.spacehorizons.ship.spike.sunlight;

import com.spacehorizons.space.SunModel;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.DataLayer;

public final class SunWindowSpike {
    private SunWindowSpike() {
    }

    public static double sunCosine(Direction windowOutwardNormal, double clockTicks) {
        double[] sunDir = new double[3];
        SunModel.directionInSpace(clockTicks, sunDir);
        double nx = windowOutwardNormal.getStepX();
        double ny = windowOutwardNormal.getStepY();
        double nz = windowOutwardNormal.getStepZ();
        return nx * sunDir[0] + ny * sunDir[1] + nz * sunDir[2];
    }

    public static int lightLevelForCosine(double cosAngle) {
        if (cosAngle <= 0.0) {
            return 0;
        }
        return Mth.clamp((int) Math.round(15.0 * cosAngle), 1, 15);
    }

    public static boolean trySkyLightPathA(ServerLevel level, BlockPos insidePos, int skyValue) {
        if (!level.dimensionType().hasSkyLight()) {
            return false;
        }
        SectionPos sectionPos = SectionPos.of(insidePos);
        DataLayer layer = new DataLayer();
        int lx = SectionPos.sectionRelative(insidePos.getX());
        int ly = SectionPos.sectionRelative(insidePos.getY());
        int lz = SectionPos.sectionRelative(insidePos.getZ());
        layer.set(lx, ly, lz, Mth.clamp(skyValue, 0, 15));
        level.getChunkSource().getLightEngine().queueSectionData(LightLayer.SKY, sectionPos, layer);
        return level.getBrightness(LightLayer.SKY, insidePos) > 0;
    }

    public static void applyBlockLightPathB(ServerLevel level, BlockPos insidePos, int lightLevel) {
        BlockState current = level.getBlockState(insidePos);
        if (lightLevel <= 0) {
            if (current.is(Blocks.LIGHT)) {
                level.setBlock(insidePos, Blocks.AIR.defaultBlockState(), 3);
            }
            return;
        }
        if (current.isAir() || current.is(Blocks.LIGHT)) {
            BlockState target = Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, Mth.clamp(lightLevel, 1, 15));
            if (!current.equals(target)) {
                level.setBlock(insidePos, target, 3);
            }
        }
    }
}
