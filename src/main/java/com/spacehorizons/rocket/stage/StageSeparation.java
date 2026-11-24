package com.spacehorizons.rocket.stage;

import java.util.ArrayList;
import java.util.List;

import com.spacehorizons.rocket.PortraitChange;
import com.spacehorizons.rocket.RocketPortrait;

import net.minecraft.core.BlockPos;

public final class StageSeparation {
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
}
