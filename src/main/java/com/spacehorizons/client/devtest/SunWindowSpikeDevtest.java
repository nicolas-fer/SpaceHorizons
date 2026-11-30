package com.spacehorizons.client.devtest;

import java.util.ArrayList;
import java.util.List;

import com.spacehorizons.SpaceHorizons;
import com.spacehorizons.content.ModBlocks;
import com.spacehorizons.ship.ShipBuilder;
import com.spacehorizons.ship.ShipRecord;
import com.spacehorizons.ship.ShipRegistry;
import com.spacehorizons.ship.ShipYard;
import com.spacehorizons.ship.spike.sunlight.SunWindowSpike;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

final class SunWindowSpikeDevtest {
    private static final String TAG = "[AUTOTEST] SUNWINDOW ";
    private static final double CLOCK_0_DEG = 6_000.0;
    private static final double CLOCK_90_DEG = 18_000.0;

    private static int passed;
    private static int failed;
    private static ShipYard.Box box;
    private static BlockPos windowPos;
    private static BlockPos inside1;
    private static BlockPos inside16;
    private static BlockPos neighborCell;
    private static boolean pathAOk;

    private SunWindowSpikeDevtest() {
    }

    static void check(String name, boolean ok, String detail) {
        if (ok) {
            passed++;
            SpaceHorizons.LOGGER.info("{}PASS {} ({})", TAG, name, detail);
        } else {
            failed++;
            SpaceHorizons.LOGGER.error("{}FAIL {} ({})", TAG, name, detail);
        }
    }

    static void setup(Minecraft mc) {
        passed = 0;
        failed = 0;
        MinecraftServer server = mc.getSingleplayerServer();
        if (server == null) {
            check("singleplayer server available", false, "null");
            return;
        }
        server.execute(() -> {
            ServerLevel yard = ShipYard.level(server);
            ServerPlayer player = server.getPlayerList().getPlayers().get(0);
            ShipRegistry registry = ShipRegistry.get(server);
            ShipRecord rec = registry.create("sunwindow_spike", ShipBuilder.MIN_SIZE, ShipBuilder.MIN_SIZE, ShipBuilder.MIN_SIZE, player.getUUID(), 0L);
            box = rec.box();
            ShipBuilder.build(yard, box);

            for (int x = box.minX(); x <= box.maxX(); x++) {
                for (int y = box.minY(); y <= box.maxY(); y++) {
                    for (int z = box.minZ(); z <= box.maxZ(); z++) {
                        BlockPos p = new BlockPos(x, y, z);
                        BlockState s = yard.getBlockState(p);
                        if (s.is(Blocks.SEA_LANTERN) || s.is(Blocks.GLASS) || s.is(ModBlocks.SHIP_WINDOW.get())) {
                            yard.setBlock(p, Blocks.STONE_BRICKS.defaultBlockState(), 3);
                        }
                    }
                }
            }

            windowPos = new BlockPos(box.maxX(), box.minY() + 10, box.minZ() + 20);
            inside1 = windowPos.west(1);
            inside16 = windowPos.west(16);
            neighborCell = windowPos.east(16);

            yard.setBlock(windowPos, ModBlocks.SHIP_WINDOW.get().defaultBlockState(), 3);
            yard.setBlock(inside1, Blocks.AIR.defaultBlockState(), 3);
            yard.setBlock(inside16, Blocks.AIR.defaultBlockState(), 3);

            BlockPos stand = windowPos.west(4);
            player.teleportTo(yard, stand.getX() + 0.5, stand.getY(), stand.getZ() + 0.5, java.util.Set.of(), -90.0f, 0.0f, false);
        });
    }

    static void testZeroDeg(Minecraft mc) {
        MinecraftServer server = mc.getSingleplayerServer();
        if (server == null || windowPos == null) {
            return;
        }
        server.execute(() -> {
            ServerLevel yard = ShipYard.level(server);
            double cos0 = SunWindowSpike.sunCosine(Direction.EAST, CLOCK_0_DEG);
            pathAOk = SunWindowSpike.trySkyLightPathA(yard, inside1, 15);
            SpaceHorizons.LOGGER.info("{}Path A (sky_light) at 0 deg: hasSkyLight={} pathAOk={}",
                    TAG, yard.dimensionType().hasSkyLight(), pathAOk);

            int level0 = SunWindowSpike.lightLevelForCosine(cos0);
            SunWindowSpike.applyBlockLightPathB(yard, inside1, level0);
        });
    }

    static void verifyZeroDeg(Minecraft mc) {
        MinecraftServer server = mc.getSingleplayerServer();
        if (server == null || mc.level == null || windowPos == null) {
            return;
        }
        int clientBlock1 = mc.level.getBrightness(LightLayer.BLOCK, inside1);
        int clientBlock16 = mc.level.getBrightness(LightLayer.BLOCK, inside16);
        int clientNeighbor = mc.level.getBrightness(LightLayer.BLOCK, neighborCell);

        int[] serverVals = new int[3];
        server.submit(() -> {
            ServerLevel yard = ShipYard.level(server);
            serverVals[0] = yard.getBrightness(LightLayer.BLOCK, inside1);
            serverVals[1] = yard.getBrightness(LightLayer.BLOCK, inside16);
            serverVals[2] = yard.getBrightness(LightLayer.BLOCK, neighborCell);
        }).join();

        check("0deg server inside1 > 0", serverVals[0] > 0, "val=" + serverVals[0]);
        check("0deg client inside1 > 0", clientBlock1 > 0, "val=" + clientBlock1);
        check("0deg server inside16 == 0", serverVals[1] == 0, "val=" + serverVals[1]);
        check("0deg client inside16 == 0", clientBlock16 == 0, "val=" + clientBlock16);
        check("0deg server neighborCell == 0", serverVals[2] == 0, "val=" + serverVals[2]);
        check("0deg client neighborCell == 0", clientNeighbor == 0, "val=" + clientNeighbor);
    }

    static void testNinetyDeg(Minecraft mc) {
        MinecraftServer server = mc.getSingleplayerServer();
        if (server == null || windowPos == null) {
            return;
        }
        server.execute(() -> {
            ServerLevel yard = ShipYard.level(server);
            double cos90 = SunWindowSpike.sunCosine(Direction.EAST, CLOCK_90_DEG);
            int level90 = SunWindowSpike.lightLevelForCosine(cos90);
            SunWindowSpike.applyBlockLightPathB(yard, inside1, level90);
        });
    }

    static void verifyNinetyDeg(Minecraft mc) {
        MinecraftServer server = mc.getSingleplayerServer();
        if (server == null || mc.level == null || windowPos == null) {
            return;
        }
        int clientBlock1 = mc.level.getBrightness(LightLayer.BLOCK, inside1);
        int clientBlock16 = mc.level.getBrightness(LightLayer.BLOCK, inside16);
        int clientNeighbor = mc.level.getBrightness(LightLayer.BLOCK, neighborCell);

        int[] serverVals = new int[3];
        server.submit(() -> {
            ServerLevel yard = ShipYard.level(server);
            serverVals[0] = yard.getBrightness(LightLayer.BLOCK, inside1);
            serverVals[1] = yard.getBrightness(LightLayer.BLOCK, inside16);
            serverVals[2] = yard.getBrightness(LightLayer.BLOCK, neighborCell);
        }).join();

        check("90deg server inside1 == 0", serverVals[0] == 0, "val=" + serverVals[0]);
        check("90deg client inside1 == 0", clientBlock1 == 0, "val=" + clientBlock1);
        check("90deg server inside16 == 0", serverVals[1] == 0, "val=" + serverVals[1]);
        check("90deg client inside16 == 0", clientBlock16 == 0, "val=" + clientBlock16);
        check("90deg server neighborCell == 0", serverVals[2] == 0, "val=" + serverVals[2]);
        check("90deg client neighborCell == 0", clientNeighbor == 0, "val=" + clientNeighbor);
    }

    static void summary() {
        SpaceHorizons.LOGGER.info("Autoteste sunwindow: {} passaram, {} falharam", passed, failed);
    }
}
