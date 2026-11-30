package com.spacehorizons.client.devtest;

import java.nio.file.Files;
import java.nio.file.Path;

import com.spacehorizons.SpaceHorizons;
import com.spacehorizons.content.ModBlocks;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.tutorial.TutorialSteps;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.Heightmap;

final class BlockShotsDevtest {
    private static final String TAG = "[AUTOTEST] BLOCKSHOTS CHECK ";
    static final String SHOT_FRONT = "blockshots_front.png";
    static final String SHOT_TOP45 = "blockshots_top45.png";
    static final String SHOT_BOTTOM = "blockshots_bottom.png";

    private static int passed;
    private static int failed;
    private static int baseX;
    private static int baseY;
    private static int baseZ;

    private BlockShotsDevtest() {
    }

    static void check(String label, boolean ok, String detail) {
        if (ok) {
            passed++;
            SpaceHorizons.LOGGER.info(TAG + "PASSOU {} ({})", label, detail);
        } else {
            failed++;
            SpaceHorizons.LOGGER.error(TAG + "FALHOU {} ({})", label, detail);
        }
    }

    static void summary() {
        SpaceHorizons.LOGGER.info("[AUTOTEST] BLOCKSHOTS RESUMO: {} verificações passaram, {} falharam", passed, failed);
    }

    static void setup(Minecraft mc) {
        passed = 0;
        failed = 0;
        MinecraftServer server = mc.getSingleplayerServer();
        if (server == null || mc.player == null) {
            check("servidor integrado ativo", false, "null");
            return;
        }
        server.execute(() -> {
            ServerPlayer sp = server.getPlayerList().getPlayer(mc.player.getUUID());
            if (sp == null) {
                check("jogador no servidor", false, "null");
                return;
            }
            sp.setGameMode(GameType.SPECTATOR);
            sp.getAbilities().flying = true;
            sp.onUpdateAbilities();
            ServerLevel level = sp.level();
            int px = sp.getBlockX();
            int pz = sp.getBlockZ();
            int floor = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, px, pz);
            baseX = px;
            baseY = floor + 4;
            baseZ = pz - 4;

            for (int dx = -4; dx <= 4; dx++) {
                for (int dz = -3; dz <= 5; dz++) {
                    for (int dy = -3; dy <= 5; dy++) {
                        level.setBlock(new BlockPos(baseX + dx, baseY + dy, baseZ + dz), Blocks.AIR.defaultBlockState(), 3);
                    }
                }
            }

            BlockPos pWreck = new BlockPos(baseX - 2, baseY, baseZ);
            BlockPos pDecoupler = new BlockPos(baseX - 1, baseY, baseZ);
            BlockPos pColOff = new BlockPos(baseX, baseY, baseZ);
            BlockPos pColOn = new BlockPos(baseX + 1, baseY, baseZ);
            BlockPos pIron = new BlockPos(baseX + 2, baseY, baseZ);

            level.setBlock(pWreck, ModBlocks.SHIP_WRECK.get().defaultBlockState(), 3);
            level.setBlock(pDecoupler, ModBlocks.ROCKET_DECOUPLER.get().defaultBlockState(), 3);
            level.setBlock(pColOff, ModBlocks.HELIUM3_COLLECTOR.get().defaultBlockState(), 3);
            level.setBlock(pColOn, ModBlocks.HELIUM3_COLLECTOR.get().defaultBlockState().setValue(BlockStateProperties.LIT, true), 3);
            level.setBlock(pIron, Blocks.IRON_BLOCK.defaultBlockState(), 3);

            check("ship_wreck colocado", level.getBlockState(pWreck).is(ModBlocks.SHIP_WRECK.get()), pWreck.toShortString());
            check("rocket_decoupler colocado", level.getBlockState(pDecoupler).is(ModBlocks.ROCKET_DECOUPLER.get()), pDecoupler.toShortString());
            BlockState offState = level.getBlockState(pColOff);
            check("helium3_collector desligado (lit=false)",
                    offState.is(ModBlocks.HELIUM3_COLLECTOR.get()) && !offState.getValue(BlockStateProperties.LIT),
                    offState.toString());
            BlockState onState = level.getBlockState(pColOn);
            check("helium3_collector ligado (lit=true)",
                    onState.is(ModBlocks.HELIUM3_COLLECTOR.get()) && onState.getValue(BlockStateProperties.LIT),
                    onState.toString());
            check("iron_block colocado", level.getBlockState(pIron).is(Blocks.IRON_BLOCK), pIron.toShortString());
        });
    }

    static void prepareForShots(Minecraft mc) {
        mc.options.tutorialStep = TutorialSteps.NONE;
        mc.getTutorial().stop();
    }

    static void restoreGui(Minecraft mc) {
    }

    static void ensureCollectorLit(Minecraft mc) {
        BlockPos pColOn = new BlockPos(baseX + 1, baseY, baseZ);
        BlockState litState = ModBlocks.HELIUM3_COLLECTOR.get().defaultBlockState().setValue(BlockStateProperties.LIT, true);
        if (mc.level != null) {
            mc.level.setBlock(pColOn, litState, 3);
        }
        MinecraftServer server = mc.getSingleplayerServer();
        if (server != null) {
            server.execute(() -> {
                ServerPlayer sp = mc.player != null ? server.getPlayerList().getPlayer(mc.player.getUUID()) : null;
                if (sp != null) {
                    sp.level().setBlock(pColOn, litState, 3);
                }
            });
        }
    }

    static void lookAndGrab(Minecraft mc, double dx, double dy, double dz, String fileName) {
        LocalPlayer p = mc.player;
        if (p == null) {
            return;
        }
        ensureCollectorLit(mc);
        double tx = baseX + 0.5;
        double ty = baseY + 0.5;
        double tz = baseZ + 0.5;
        double cx = tx + dx;
        double cy = ty + dy;
        double cz = tz + dz;

        double vx = tx - cx;
        double vy = ty - cy;
        double vz = tz - cz;
        double horiz = Math.sqrt(vx * vx + vz * vz);
        float yaw = (float) Math.toDegrees(Math.atan2(-vx, vz));
        float pitch = (float) Math.toDegrees(-Math.atan2(vy, horiz));

        p.setPos(cx, cy - p.getEyeHeight(), cz);
        p.setYRot(yaw);
        p.setXRot(pitch);
        p.yRotO = yaw;
        p.xRotO = pitch;
        p.setYHeadRot(yaw);

        MinecraftServer server = mc.getSingleplayerServer();
        if (server != null) {
            server.execute(() -> {
                ServerPlayer sp = server.getPlayerList().getPlayer(p.getUUID());
                if (sp != null) {
                    sp.teleportTo(cx, cy - sp.getEyeHeight(), cz);
                }
            });
        }

        if (fileName != null) {
            BlockPos pColOn = new BlockPos(baseX + 1, baseY, baseZ);
            boolean litNow = mc.level != null && mc.level.getBlockState(pColOn).getValue(BlockStateProperties.LIT);
            check("coletor ligado no print " + fileName, litNow, "lit=" + litNow);
            Screenshot.grab(mc.gameDirectory, fileName, mc.gameRenderer.mainRenderTarget(), 1,
                    msg -> SpaceHorizons.LOGGER.info("[AUTOTEST] BLOCKSHOTS print salvo: {}", msg.getString()));
        }
    }

    static void verifyOutputs(Minecraft mc) {
        Path shotsDir = mc.gameDirectory.toPath().resolve("screenshots");
        for (String name : new String[] { SHOT_FRONT, SHOT_TOP45, SHOT_BOTTOM }) {
            Path p = shotsDir.resolve(name);
            boolean exists = Files.isRegularFile(p);
            long size = 0;
            try {
                if (exists) {
                    size = Files.size(p);
                }
            } catch (Exception ignored) {
            }
            check("print gravado: " + name, exists && size > 0, p.toAbsolutePath() + " (" + size + " bytes)");
        }

        Path logPath = mc.gameDirectory.toPath().resolve("logs").resolve("latest.log");
        try {
            String log = Files.readString(logPath);
            boolean hasMissingTex = log.contains("Missing texture");
            boolean hasMissingModel = log.contains("Unable to load model");
            check("log sem Missing texture", !hasMissingTex, logPath.toAbsolutePath().toString());
            check("log sem Unable to load model", !hasMissingModel, logPath.toAbsolutePath().toString());
        } catch (Exception e) {
            check("leitura do latest.log", false, e.getMessage());
        }
    }
}
