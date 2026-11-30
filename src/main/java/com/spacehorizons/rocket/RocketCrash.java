package com.spacehorizons.rocket;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.jspecify.annotations.Nullable;

import com.spacehorizons.SpaceHorizons;
import com.spacehorizons.content.ModBlocks;
import com.spacehorizons.rocket.wreck.ShipWreckBlockEntity;
import com.spacehorizons.rocket.wreck.WreckRule;
import com.spacehorizons.rocket.wreck.WreckSpots;
import com.spacehorizons.space.flight.LandingRules;
import com.spacehorizons.worldgen.GhostZone;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * A batida do foguete: sem explosão de terreno, os blocos do retrato e os itens de dentro de baús e máquinas viram itens no ponto do
 * impacto e o piloto toma dano proporcional à velocidade ({@link LandingRules#impactDamage}), como uma queda. A entidade some. Acima do
 * limite de {@link WreckRule} (nave grande) as pilhas vão para caixas de destroços em vez de ficarem soltas.
 *
 * <p>Fluidos e energia (tanques de combustível, mB e FE) se perdem na batida.
 */
public final class RocketCrash {
    private RocketCrash() {
    }

    /** Resultado da batida, para o log e os testes. */
    record Outcome(int itemStacks, int items, int boxes, double damage, @Nullable ServerPlayer pilot) {
    }

    /**
     * Desfaz o foguete em {@code at} (o centro da caixa já assentado no ponto de impacto). {@code speed} é a velocidade do
     * impacto (blocos/tick). O piloto sai em pé ao lado do foguete antes do dano.
     */
    static Outcome crash(ServerLevel level, RocketEntity rocket, @Nullable ServerPlayer pilot, Vec3 at, double speed) {
        Outcome outcome = crashPortrait(level, rocket.portrait(), at, speed, pilot);
        rocket.discard();
        return outcome;
    }

    public static Outcome crashPortrait(ServerLevel level, RocketPortrait portrait, Vec3 at, double speed, @Nullable ServerPlayer pilot) {
        double damage = LandingRules.impactDamage(speed);
        if (pilot != null) {
            // o assento sai dos blocos antes de eles virarem itens; "pousado" faz o foguete devolver o ponto de saída no chão
            pilot.stopRiding();
            pilot.resetFallDistance();
            if (damage > 0.0) {
                pilot.hurtServer(level, level.damageSources().fall(), (float) damage);
            }
        }
        Map<Item, Integer> drops = new LinkedHashMap<>();
        for (int y = 0; y < portrait.sizeY; y++) {
            for (int z = 0; z < portrait.sizeZ; z++) {
                for (int x = 0; x < portrait.sizeX; x++) {
                    BlockState state = portrait.get(x, y, z);
                    if (state.isAir()) {
                        continue;
                    }
                    Item item = state.getBlock().asItem();
                    if (item != net.minecraft.world.item.Items.AIR) {
                        drops.merge(item, 1, Integer::sum);
                    }
                }
            }
        }
        List<ItemStack> stacks = new ArrayList<>();
        int total = 0;
        for (Map.Entry<Item, Integer> entry : drops.entrySet()) {
            int left = entry.getValue();
            total += left;
            int max = new ItemStack(entry.getKey()).getMaxStackSize();
            while (left > 0) {
                int count = Math.min(left, max);
                left -= count;
                stacks.add(new ItemStack(entry.getKey(), count));
            }
        }
        for (CompoundTag nbt : portrait.blockEntities().values()) {
            for (ItemStack stack : readContainerItems(nbt, level.registryAccess())) {
                total += stack.getCount();
                stacks.add(stack);
            }
        }
        int stackCount = stacks.size();
        WreckRule.Plan<ItemStack> plan = WreckRule.split(stacks);
        List<ItemStack> loose = new ArrayList<>(plan.loose());
        int boxes = placeWrecks(level, at, portrait.sizeY, plan.boxes(), loose);
        for (ItemStack stack : loose) {
            ItemEntity drop = new ItemEntity(level, at.x + (level.getRandom().nextDouble() - 0.5) * 2.0, at.y + 0.5,
                    at.z + (level.getRandom().nextDouble() - 0.5) * 2.0, stack,
                    (level.getRandom().nextDouble() - 0.5) * 0.2, 0.2, (level.getRandom().nextDouble() - 0.5) * 0.2);
            level.addFreshEntity(drop);
        }
        SpaceHorizons.LOGGER.info("Foguete bateu a {} blocos/tick em {}: {} blocos viraram {} pilhas de itens ({} caixas de destroços, {} pilhas soltas), dano ao piloto={} PV",
                String.format(java.util.Locale.ROOT, "%.2f", speed), at, total, stackCount, boxes, loose.size(),
                String.format(java.util.Locale.ROOT, "%.1f", damage));
        return new Outcome(stackCount, total, boxes, damage, pilot);
    }

    /**
     * Põe as caixas perto do impacto, só onde há ar ou bloco substituível (e ninguém dentro): nenhum outro bloco do mundo é apagado. As
     * pilhas das caixas que não couberam (ou que não puderam ser criadas) vão para {@code loose}. Devolve quantas caixas ficaram no mundo.
     */
    private static int placeWrecks(ServerLevel level, Vec3 at, int maxDrop, List<List<ItemStack>> boxes, List<ItemStack> loose) {
        if (boxes.isEmpty()) {
            return 0;
        }
        BlockPos center = BlockPos.containing(at);
        List<WreckSpots.Spot> found = new ArrayList<>(WreckSpots.find(center.getX(), center.getY(), center.getZ(), maxDrop, boxes.size(),
                (x, y, z) -> takesWreck(level, new BlockPos(x, y, z)),
                (x, y, z) -> hasSolidSupport(level, new BlockPos(x, y, z))));
        if (found.size() < boxes.size()) {
            List<WreckSpots.Spot> lavaSpots = WreckSpots.find(center.getX(), center.getY(), center.getZ(), maxDrop,
                    boxes.size() - found.size(),
                    (x, y, z) -> !found.contains(new WreckSpots.Spot(x, y, z)) && takesWreck(level, new BlockPos(x, y, z)),
                    (x, y, z) -> isLavaBelow(level, new BlockPos(x, y, z)));
            found.addAll(lavaSpots);
        }
        List<WreckSpots.Spot> spots = found.isEmpty()
                ? WreckSpots.find(center.getX(), center.getY(), center.getZ(), maxDrop, boxes.size(),
                        (x, y, z) -> takesWreck(level, new BlockPos(x, y, z)))
                : found;
        int placed = 0;
        for (int i = 0; i < boxes.size(); i++) {
            List<ItemStack> content = boxes.get(i);
            if (i < spots.size()) {
                WreckSpots.Spot spot = spots.get(i);
                BlockPos pos = new BlockPos(spot.x(), spot.y(), spot.z());
                if (isLavaBelow(level, pos)) {
                    level.setBlockAndUpdate(pos.below(), Blocks.BASALT.defaultBlockState());
                }
                if (level.setBlockAndUpdate(pos, ModBlocks.SHIP_WRECK.get().defaultBlockState())
                        && level.getBlockEntity(pos) instanceof ShipWreckBlockEntity wreck) {
                    for (int slot = 0; slot < content.size(); slot++) {
                        wreck.setItem(slot, content.get(slot));
                    }
                    placed++;
                    continue;
                }
            }
            loose.addAll(content);
        }
        return placed;
    }

    private static boolean takesWreck(ServerLevel level, BlockPos pos) {
        return level.isInWorldBounds(pos) && level.getWorldBorder().isWithinBounds(pos) && level.isLoaded(pos)
                && !GhostZone.blocks(level, pos.getX(), pos.getZ()) && level.getBlockState(pos).canBeReplaced()
                && !level.getFluidState(pos).is(FluidTags.LAVA)
                && level.getEntitiesOfClass(LivingEntity.class, new AABB(pos)).isEmpty();
    }

    private static boolean hasSolidSupport(ServerLevel level, BlockPos pos) {
        BlockPos below = pos.below();
        return level.getBlockState(below).isFaceSturdy(level, below, Direction.UP);
    }

    private static boolean isLavaBelow(ServerLevel level, BlockPos pos) {
        return level.getFluidState(pos.below()).is(FluidTags.LAVA);
    }

    static List<ItemStack> readContainerItems(@Nullable CompoundTag nbt, HolderLookup.Provider registries) {
        if (nbt == null || nbt.isEmpty()) {
            return List.of();
        }
        NonNullList<ItemStack> items = NonNullList.withSize(256, ItemStack.EMPTY);
        try {
            ContainerHelper.loadAllItems(TagValueInput.create(ProblemReporter.DISCARDING, registries, nbt), items);
        } catch (Exception e) {
            SpaceHorizons.LOGGER.debug("Ignorando NBT de contêiner inválido na batida: {}", e.getMessage());
            return List.of();
        }
        List<ItemStack> out = new ArrayList<>();
        for (ItemStack stack : items) {
            if (!stack.isEmpty()) {
                out.add(stack);
            }
        }
        return out;
    }
}
