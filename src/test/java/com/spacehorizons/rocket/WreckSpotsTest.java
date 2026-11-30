package com.spacehorizons.rocket;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.spacehorizons.rocket.wreck.WreckSpots;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WreckSpotsTest {
    @Test
    void stacksBoxesOnSolidGroundAndPreviousBoxes() {
        List<WreckSpots.Spot> spots = WreckSpots.find(0, 10, 0, 5, 10,
                (x, y, z) -> y >= 10 && x == 0 && z == 0,
                (x, y, z) -> y == 10);

        assertEquals(7, spots.size());
        for (int i = 0; i < spots.size(); i++) {
            assertEquals(new WreckSpots.Spot(0, 10 + i, 0), spots.get(i));
        }
    }

    @Test
    void dropsBoxesOntoSlopeWithinMaxDropAndSkipsTooDeepColumns() {
        Set<Long> solid = new HashSet<>();
        solid.add(key(0, 9, 0));
        solid.add(key(1, 7, 0));
        solid.add(key(2, 2, 0));

        List<WreckSpots.Spot> spots = WreckSpots.find(0, 10, 0, 4, 3,
                (x, y, z) -> z == 0 && x >= 0 && x <= 2 && !solid.contains(key(x, y, z)),
                (x, y, z) -> solid.contains(key(x, y - 1, z)));

        assertTrue(spots.contains(new WreckSpots.Spot(0, 10, 0)));
        assertTrue(spots.contains(new WreckSpots.Spot(1, 8, 0)));
        assertTrue(spots.stream().noneMatch(s -> s.x() == 2 && s.y() < 6));
    }

    @Test
    void returnsEmptyWhenNoSupportExistsInRadius() {
        List<WreckSpots.Spot> spots = WreckSpots.find(0, 50, 0, 10, 5,
                (x, y, z) -> true,
                (x, y, z) -> false);

        assertTrue(spots.isEmpty());
    }

    private static long key(int x, int y, int z) {
        return ((long) x & 0xFFFFF) | (((long) y & 0xFFFFF) << 20) | (((long) z & 0xFFFFF) << 40);
    }
}
