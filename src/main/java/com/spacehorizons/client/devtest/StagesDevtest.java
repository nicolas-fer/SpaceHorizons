package com.spacehorizons.client.devtest;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.spacehorizons.SpaceHorizons;
import com.spacehorizons.content.ModBlocks;
import com.spacehorizons.content.ModEntities;
import com.spacehorizons.rocket.DesignReport;
import com.spacehorizons.rocket.RocketAssembler;
import com.spacehorizons.rocket.RocketBlockKind;
import com.spacehorizons.rocket.RocketCensus;
import com.spacehorizons.rocket.RocketControlPayload;
import com.spacehorizons.rocket.RocketDesign;
import com.spacehorizons.rocket.RocketEntity;
import com.spacehorizons.rocket.RocketFuelTankBlockEntity;
import com.spacehorizons.rocket.RocketKinds;
import com.spacehorizons.rocket.RocketPortrait;
import com.spacehorizons.rocket.RocketSpecs;
import com.spacehorizons.rocket.stage.SpentStageEntity;
import com.spacehorizons.rocket.stage.StagePlan;
import com.spacehorizons.rocket.stage.StageStats;
import com.spacehorizons.space.SpaceDimension;
import com.spacehorizons.space.flight.RocketStats;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

final class StagesDevtest {
    private static final String TAG = "[AUTOTEST] STAGES ";
    private static boolean registered;
    private static volatile boolean done;
    private static int passed;
    private static int failed;
    private static int phase;
    private static int phaseTicks;
    private static RocketEntity rocket;
    private static SpentStageEntity spentStage;
    private static double dryMassBefore;
    private static double yAtSep;
    private static double dvStage0Expected;
    private static double dvStage1Expected;
    private static double vBeforeLaunch;
    private static double vAtSep;
    private static StagePlan rocketPlan;
    private static double spaceInitialFuelMb;
    private static double spacePrevFuelMb;
    private static int spaceSepTick;
    private static BlockPos padPos;
    private static BlockPos cockpitPos;

    private StagesDevtest() {
    }

    static boolean done() {
        return done;
    }

    static void check(String name, boolean ok, String detail) {
        if (ok) {
            passed++;
            SpaceHorizons.LOGGER.info("{}PASSOU: {} ({})", TAG, name, detail);
        } else {
            failed++;
            SpaceHorizons.LOGGER.error("{}FALHOU: {} ({})", TAG, name, detail);
        }
    }

    static void summary() {
        SpaceHorizons.LOGGER.info("{}RESUMO: {} passou, {} falhou", TAG, passed, failed);
    }

    static void begin(Minecraft mc) {
        MinecraftServer server = mc.getSingleplayerServer();
        if (server == null) {
            check("servidor integrado ativo", false, "null");
            done = true;
            return;
        }
        server.execute(() -> {
            passed = 0;
            failed = 0;
            phase = 0;
            phaseTicks = 0;
            rocket = null;
            spentStage = null;
            done = false;
            if (!registered) {
                registered = true;
                NeoForge.EVENT_BUS.addListener(StagesDevtest::onServerTick);
            }
            setupAndLaunchEarth(server);
        });
    }

    private static void buildTwoStageRocket(ServerLevel level, BlockPos pad) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                level.setBlockAndUpdate(pad.offset(dx, 0, dz), ModBlocks.LAUNCH_PAD.get().defaultBlockState());
                for (int dy = 1; dy <= 10; dy++) {
                    level.setBlockAndUpdate(pad.offset(dx, dy, dz), Blocks.AIR.defaultBlockState());
                }
            }
        }
        level.setBlockAndUpdate(pad.offset(0, 1, 0), ModBlocks.ROCKET_ENGINE.get().defaultBlockState());
        level.setBlockAndUpdate(pad.offset(0, 2, 0), ModBlocks.ROCKET_FUEL_TANK.get().defaultBlockState());
        fillTank(level, pad.offset(0, 2, 0));
        level.setBlockAndUpdate(pad.offset(0, 3, 0), ModBlocks.ROCKET_DECOUPLER.get().defaultBlockState());
        level.setBlockAndUpdate(pad.offset(0, 4, 0), ModBlocks.ROCKET_ENGINE.get().defaultBlockState());
        level.setBlockAndUpdate(pad.offset(0, 5, 0), ModBlocks.ROCKET_FUEL_TANK.get().defaultBlockState());
        fillTank(level, pad.offset(0, 5, 0));
        level.setBlockAndUpdate(pad.offset(0, 6, 0), ModBlocks.ROCKET_COCKPIT.get().defaultBlockState());
        level.setBlockAndUpdate(pad.offset(0, 7, 0), ModBlocks.ROCKET_PARACHUTE.get().defaultBlockState());
    }

    private static void fillTank(ServerLevel level, BlockPos pos) {
        if (level.getBlockEntity(pos) instanceof RocketFuelTankBlockEntity tank) {
            tank.setFuel(RocketSpecs.TANK_CAPACITY_MB);
        }
    }

    private static void setupAndLaunchEarth(MinecraftServer server) {
        ServerLevel overworld = server.overworld();
        ServerPlayer player = server.getPlayerList().getPlayers().isEmpty() ? null : server.getPlayerList().getPlayers().get(0);
        if (player == null) {
            check("jogador presente", false, "sem jogador");
            done = true;
            return;
        }
        int y = overworld.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, 0, 0);
        padPos = new BlockPos(0, y, 0);
        cockpitPos = padPos.offset(0, 6, 0);
        buildTwoStageRocket(overworld, padPos);

        DesignReport report = RocketDesign.analyze(overworld, padPos);
        check("DesignReport encontrou o foguete", report.found(), "found=" + report.found());
        check("DesignReport tem 2 estagios", report.stages().size() == 2, "stages=" + report.stages().size());
        if (report.stages().size() == 2) {
            DesignReport.Stage s0 = report.stages().get(0);
            DesignReport.Stage s1 = report.stages().get(1);
            dvStage0Expected = s0.deltaV();
            dvStage1Expected = s1.deltaV();
        }

        try {
            rocket = RocketAssembler.assemble(overworld, cockpitPos, player);
        } catch (Exception e) {
            check("montagem do foguete de 2 estagios", false, e.getMessage());
            done = true;
            return;
        }
        check("foguete montado com 2 estagios", rocket.portrait().stageCount() == 2, "stages=" + rocket.portrait().stageCount());
        rocketPlan = stagePlanFromPortrait(rocket.portrait());
        check("DesignReport dv estagio 0 == StagePlan",
                rocketPlan.count() == 2 && Math.abs(dvStage0Expected - rocketPlan.deltaV(0)) <= 0.5,
                String.format(Locale.ROOT, "report=%.3f plan=%.3f", dvStage0Expected,
                        rocketPlan.count() > 0 ? rocketPlan.deltaV(0) : 0.0));
        check("DesignReport dv estagio 1 == StagePlan",
                rocketPlan.count() == 2 && Math.abs(dvStage1Expected - rocketPlan.deltaV(1)) <= 0.5,
                String.format(Locale.ROOT, "report=%.3f plan=%.3f", dvStage1Expected,
                        rocketPlan.count() > 1 ? rocketPlan.deltaV(1) : 0.0));
        double oneEngineThrust = rocket.stats().thrust();
        check("antes da separacao apenas 1 motor empurra", oneEngineThrust > 0 && Math.abs(oneEngineThrust - report.thrust()) < 1e-3,
                "thrust=" + oneEngineThrust + " reportThrust=" + report.thrust());

        player.teleportTo(overworld, rocket.getX(), rocket.getY(), rocket.getZ(), java.util.Set.of(), 0, 0, false);
        player.startRiding(rocket);
        vBeforeLaunch = rocket.getDeltaMovement().length();
        phase = 1;
        phaseTicks = 0;
    }

    private static void onServerTick(ServerTickEvent.Post event) {
        if (done || phase == 0) {
            return;
        }
        MinecraftServer server = event.getServer();
        ServerPlayer player = server.getPlayerList().getPlayers().isEmpty() ? null : server.getPlayerList().getPlayers().get(0);
        if (player == null) {
            done = true;
            return;
        }
        phaseTicks++;

        if (phase == 1) {
            if (rocket == null || !rocket.isAlive()) {
                check("foguete ativo no voo 1", false, "removido");
                done = true;
                return;
            }
            rocket.applyControl(new RocketControlPayload(0, 0, 0, 1.0f, (byte) 0));
            double alt = rocket.getY() - padPos.getY();
            if (alt >= 500.0) {
                dryMassBefore = rocket.stats().dryMassT();
                yAtSep = rocket.getY();
                vAtSep = rocket.getDeltaMovement().length();
                rocket.applyControl(new RocketControlPayload(0, 0, 0, 1.0f, (byte) RocketControlPayload.FLAG_STAGE));
                phase = 15;
                phaseTicks = 0;
            } else if (phaseTicks > 1200) {
                check("atingiu 500 de altitude na Terra", false, "alt=" + alt);
                done = true;
            }
        } else if (phase == 15) {
            if (rocket != null && rocket.isAlive()) {
                check("separacao na Terra reduziu estagios para 1", rocket.portrait().stageCount() == 1,
                        "stages=" + rocket.portrait().stageCount());
                check("massa seca menor apos corte", rocket.stats().dryMassT() < dryMassBefore,
                        String.format(Locale.ROOT, "%.2f -> %.2f", dryMassBefore, rocket.stats().dryMassT()));
                List<SpentStageEntity> list = rocket.level().getEntitiesOfClass(SpentStageEntity.class,
                        rocket.getBoundingBox().inflate(64.0));
                check("SpentStageEntity nasceu na Terra", list.size() == 1, "count=" + list.size());
                if (!list.isEmpty()) {
                    spentStage = list.get(0);
                    check("estagio inferior nasceu abaixo do superior (nao sobreposto)",
                            spentStage.getY() < rocket.getY(),
                            String.format(Locale.ROOT, "spentY=%.2f rocketY=%.2f", spentStage.getY(), rocket.getY()));
                }
            }
            phase = 2;
            phaseTicks = 0;
        } else if (phase == 2) {
            if (rocket != null && rocket.isAlive()) {
                float thr = phaseTicks < 20 ? 1.0f : 0.0f;
                rocket.applyControl(new RocketControlPayload(0, 0, 0, thr, (byte) 0));
            }
            if (phaseTicks == 20 && rocket != null && rocket.isAlive()) {
                check("estagio superior continua subindo apos separacao", rocket.getY() > yAtSep,
                        String.format(Locale.ROOT, "%.2f -> %.2f", yAtSep, rocket.getY()));
            }
            if (spentStage != null && !spentStage.isAlive()) {
                List<ItemEntity> items = spentStage.level().getEntitiesOfClass(ItemEntity.class,
                        new AABB(spentStage.blockPosition()).inflate(8.0));
                check("estagio inferior caiu e virou itens no impacto", !items.isEmpty(),
                        "items=" + items.size() + " pos=" + spentStage.blockPosition() + " age=" + spentStage.tickCount);
                startSpaceFlight(server, player);
            } else if (phaseTicks > 1200) {
                check("estagio inferior impactou o chao a tempo", false, "ticks=" + phaseTicks);
                startSpaceFlight(server, player);
            }
        } else if (phase == 25) {
            if (phaseTicks >= 10) {
                ServerLevel space = server.getLevel(net.minecraft.resources.ResourceKey.create(
                        net.minecraft.core.registries.Registries.DIMENSION,
                        net.minecraft.resources.Identifier.fromNamespaceAndPath("spacehorizons", "space")));
                space.getChunk(0, 0);
                ServerLevel overworld = server.overworld();
                BlockPos pad2 = new BlockPos(20, overworld.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, 20, 0), 0);
                BlockPos cockpit2 = pad2.offset(0, 6, 0);
                buildTwoStageRocket(overworld, pad2);
                RocketPortrait portrait2;
                try {
                    RocketEntity tmp = RocketAssembler.assemble(overworld, cockpit2, player);
                    portrait2 = tmp.portrait();
                    tmp.discard();
                } catch (Exception e) {
                    check("montagem do foguete 2 no espaco", false, e.getMessage());
                    done = true;
                    return;
                }
                rocket = new RocketEntity(ModEntities.ROCKET.get(), space);
                rocket.setPortrait(portrait2);
                rocket.setPos(0, 100, 0);
                rocket.flight().devtestSetSpaceStateIn(com.spacehorizons.space.SolarSystem.EARTH,
                        new com.spacehorizons.space.flight.FrameBridge.Local(0, 500000, 0, 20, 0, 0),
                        0.0, 1.0, 4000.0);
                space.addFreshEntity(rocket);
                player.startRiding(rocket);
                spentStage = null;
                spaceInitialFuelMb = -1.0;
                spacePrevFuelMb = -1.0;
                spaceSepTick = -1;
                phase = 3;
                phaseTicks = 0;
            }
        } else if (phase == 3) {
            if (spaceSepTick < 0 && rocket != null && rocket.isAlive()) {
                double fuelNow = rocket.fuelMb();
                if (spaceInitialFuelMb < 0.0) {
                    spaceInitialFuelMb = fuelNow;
                    spacePrevFuelMb = fuelNow;
                }
                boolean tankEmpty = fuelNow <= spaceInitialFuelMb - RocketSpecs.TANK_CAPACITY_MB + 1e-3;
                boolean stoppedBurning = phaseTicks > 5 && fuelNow >= spacePrevFuelMb - 1e-6;
                if (tankEmpty || stoppedBurning) {
                    double fuelBurnedMb = spaceInitialFuelMb - fuelNow;
                    double m0 = rocketPlan.initialMassT(0);
                    double burnedFraction = fuelBurnedMb / RocketSpecs.TANK_CAPACITY_MB;
                    double m1 = m0 - burnedFraction * (rocketPlan.initialMassT(0) - rocketPlan.finalMassT(0));
                    double dvSpent = rocket.stats().exhaustVelocity() * Math.log(m0 / m1);
                    check("dv gasto no estagio 0 em voo == painel (+-5%)",
                            Math.abs(dvSpent - dvStage0Expected) <= 0.05 * dvStage0Expected,
                            String.format(Locale.ROOT, "spent=%.3f panel=%.3f", dvSpent, dvStage0Expected));
                    rocket.applyControl(new RocketControlPayload(0, 0, 0, 0.0f, (byte) RocketControlPayload.FLAG_STAGE));
                    spaceSepTick = phaseTicks;
                } else if (phaseTicks > 1200) {
                    check("estagio 0 queimou ate o fim no espaco", false,
                            String.format(Locale.ROOT, "fuel=%.1f/%.1f", fuelNow, spaceInitialFuelMb));
                    done = true;
                    return;
                } else {
                    rocket.applyControl(new RocketControlPayload(0, 0, 0, 1.0f, (byte) 0));
                }
                spacePrevFuelMb = fuelNow;
            }
            if (spaceSepTick > 0 && phaseTicks == spaceSepTick + 1 && rocket != null && rocket.isAlive()) {
                List<SpentStageEntity> list = rocket.level().getEntitiesOfClass(SpentStageEntity.class,
                        rocket.getBoundingBox().inflate(64.0));
                spentStage = list.isEmpty() ? null : list.get(0);
                Vec3 rPosSep = rocket.virtualSpacePosition(1.0F);
                Vec3 sPosSep = spentStage != null ? spentStage.virtualPos() : null;
                double sepDist = (rPosSep != null && sPosSep != null) ? rPosSep.distanceTo(sPosSep)
                        : (spentStage != null ? rocket.position().distanceTo(spentStage.position()) : -1.0);
                double minSepDist = 0.5 * 2.0;
                double maxSepDist = 2.0 * rocket.getBbHeight();
                check("detrito nasceu perto do foguete no espaco",
                        list.size() == 1 && sepDist >= minSepDist && sepDist <= maxSepDist,
                        String.format(Locale.ROOT, "count=%d dist=%.2f range=[%.2f, %.2f]",
                                list.size(), sepDist, minSepDist, maxSepDist));
            }
            if (rocket == null || !rocket.isAlive() || (spaceSepTick > 0 && phaseTicks >= spaceSepTick + 1 && spentStage == null)) {
                check("foguete e detrito ativos no espaco", false, "null");
                done = true;
                return;
            }
            if (spaceSepTick > 0 && phaseTicks >= spaceSepTick + 41) {
                Vec3 rPos = rocket.virtualSpacePosition(1.0F);
                Vec3 sPos = spentStage.virtualPos();
                double dist = (rPos != null && sPos != null) ? rPos.distanceTo(sPos) : rocket.position().distanceTo(spentStage.position());
                check("distancia no espaco > 5 blocos apos 40 ticks", dist > 5.0,
                        String.format(Locale.ROOT, "dist=%.2f", dist));
                done = true;
            }
        }
    }

    private static StagePlan stagePlanFromPortrait(RocketPortrait portrait) {
        int count = portrait.stageCount();
        RocketCensus[] perStage = new RocketCensus[count];
        for (int s = 0; s < count; s++) {
            perStage[s] = RocketCensus.EMPTY;
        }
        var grid = portrait.grid();
        for (int x = 0; x < grid.sizeX; x++) {
            for (int y = 0; y < grid.sizeY; y++) {
                for (int z = 0; z < grid.sizeZ; z++) {
                    var state = portrait.get(x, y, z);
                    if (!state.isAir()) {
                        int s = portrait.stageOf(x, y, z);
                        if (s >= 0 && s < count) {
                            RocketBlockKind kind = RocketKinds.ofPortraitState(state);
                            perStage[s] = perStage[s].plus(kind, 1);
                        }
                    }
                }
            }
        }
        List<StageStats> stages = new ArrayList<>(count);
        for (RocketCensus census : perStage) {
            RocketStats stats = RocketSpecs.statsFor(census);
            stages.add(StagePlan.single(stats).stages().get(0));
        }
        return new StagePlan(stages);
    }

    private static void startSpaceFlight(MinecraftServer server, ServerPlayer player) {
        if (rocket != null && rocket.isAlive()) {
            player.stopRiding();
            rocket.discard();
            rocket = null;
        }
        ServerLevel space = server.getLevel(net.minecraft.resources.ResourceKey.create(
                net.minecraft.core.registries.Registries.DIMENSION,
                net.minecraft.resources.Identifier.fromNamespaceAndPath("spacehorizons", "space")));
        if (space == null) {
            check("dimensao spacehorizons:space existe", false, "null");
            done = true;
            return;
        }
        player.teleportTo(space, 0, 100, 0, java.util.Set.of(), 0, 0, false);
        phase = 25;
        phaseTicks = 0;
    }
}
