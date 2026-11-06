package com.spacehorizons.client.planetmesh;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

class LodPlanTest {
    private static final double RADIUS = 8_192.0;

    private static List<LodPlan.Key> allReady(double x, double height, double z) {
        List<LodPlan.Key> emit = new ArrayList<>();
        List<LodPlan.Key> request = new ArrayList<>();
        LodPlan.select(x, height, z, RADIUS, key -> true, emit, request);
        assertTrue(request.isEmpty());
        return emit;
    }

    private static boolean covers(LodPlan.Key key, double x, double z) {
        return x >= key.originX() && x < key.originX() + key.size() && z >= key.originZ() && z < key.originZ() + key.size();
    }

    @Test
    void thePatchesCoverEachPointExactlyOnce() {
        List<LodPlan.Key> emit = allReady(1_234.5, 10.0, -5_678.5);
        for (double dx = -6_000.0; dx <= 6_000.0; dx += 373.0) {
            for (double dz = -6_000.0; dz <= 6_000.0; dz += 373.0) {
                if (Math.hypot(dx, dz) > RADIUS) {
                    continue;
                }
                double x = 1_234.5 + dx;
                double z = -5_678.5 + dz;
                long count = emit.stream().filter(key -> covers(key, x, z)).count();
                assertEquals(1L, count, "em " + x + ", " + z);
            }
        }
    }

    @Test
    void theDetailFallsWithDistanceAndWithHeight() {
        List<LodPlan.Key> ground = allReady(0.5, 2.0, 0.5);
        LodPlan.Key under = ground.stream().filter(key -> covers(key, 0.5, 0.5)).findFirst().orElseThrow();
        assertEquals(LodPlan.MIN_LEVEL, under.level(), "no chão, o mais fino embaixo da câmera");
        LodPlan.Key far = ground.stream().filter(key -> covers(key, 6_000.0, 0.5)).findFirst().orElseThrow();
        assertTrue(far.level() > under.level() + 2, "longe, bem mais grosso: nível " + far.level());
        int high = allReady(0.5, 1_500.0, 0.5).stream().filter(key -> covers(key, 0.5, 0.5)).findFirst().orElseThrow().level();
        assertTrue(high >= LodPlan.MIN_LEVEL + 2, "a 1.500 de altura não há detalhe fino embaixo: nível " + high);
    }

    @Test
    void theBudgetHolds() {
        assertTrue(allReady(0.5, 2.0, 0.5).size() <= LodPlan.MAX_PATCHES);
    }

    @Test
    void aParentStaysUntilAllFourChildrenAreReady() {
        LodPlan.Key root = new LodPlan.Key(LodPlan.ROOT_LEVEL, 0, 0);
        Set<LodPlan.Key> ready = new HashSet<>();
        ready.add(root);
        ready.add(root.child(0));
        ready.add(root.child(1));
        ready.add(root.child(2));
        List<LodPlan.Key> emit = new ArrayList<>();
        List<LodPlan.Key> request = new ArrayList<>();
        LodPlan.select(100.5, 2.0, 100.5, 10.0, ready::contains, emit, request);
        assertEquals(List.of(root), emit);
        assertEquals(List.of(root.child(3)), request);
    }

    @Test
    void nothingReadyMeansNoPatchesAndTheRootsAreRequestedFirst() {
        List<LodPlan.Key> emit = new ArrayList<>();
        List<LodPlan.Key> request = new ArrayList<>();
        LodPlan.select(0.5, 2.0, 0.5, RADIUS, key -> false, emit, request);
        assertTrue(emit.isEmpty());
        assertFalse(request.isEmpty());
        assertTrue(request.stream().allMatch(key -> key.level() == LodPlan.ROOT_LEVEL));
    }

    @Test
    void theNormalOfFlatGroundPointsUpAndASlopeLeansAway() {
        assertEquals(127 << 8, LodPatch.packNormal(0.0, 0.0, 4.0));
        int slope = LodPatch.packNormal(8.0, 0.0, 4.0);
        assertTrue((byte) slope < 0, "subindo para +x, a normal aponta para -x");
    }
}
