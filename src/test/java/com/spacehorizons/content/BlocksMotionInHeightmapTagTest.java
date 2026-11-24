package com.spacehorizons.content;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BlocksMotionInHeightmapTagTest {

    private static final Path TAGS_ROOT = Path.of("src/main/resources/data");

    @Test
    void blocksMotionInHeightmapCoversAllPlanetStones() throws IOException {
        Path heightmapTag = TAGS_ROOT.resolve("minecraft/tags/block/blocks_motion_in_heightmap.json");
        assertTrue(Files.exists(heightmapTag), "Missing " + heightmapTag);

        JsonObject root = JsonParser.parseString(Files.readString(heightmapTag)).getAsJsonObject();
        assertTrue(root.has("replace"), "blocks_motion_in_heightmap.json must declare replace");
        assertFalse(root.get("replace").getAsBoolean(), "blocks_motion_in_heightmap.json must use replace=false");

        Set<String> resolved = new HashSet<>();
        collectBlockTagValues(root.getAsJsonArray("values"), resolved);

        for (String stoneId : ContentIds.PLANET_STONES) {
            String fullId = "spacehorizons:" + stoneId;
            assertTrue(resolved.contains(fullId), "Missing planet stone in blocks_motion_in_heightmap: " + fullId);
        }
    }

    private static void collectBlockTagValues(JsonArray values, Set<String> out) throws IOException {
        for (JsonElement element : values) {
            String entry = element.getAsString();
            if (entry.startsWith("#spacehorizons:")) {
                String tagName = entry.substring("#spacehorizons:".length());
                Path tagPath = TAGS_ROOT.resolve("spacehorizons/tags/block/" + tagName + ".json");
                assertTrue(Files.exists(tagPath), "Referenced tag not found: " + tagPath);
                JsonObject tagObj = JsonParser.parseString(Files.readString(tagPath)).getAsJsonObject();
                collectBlockTagValues(tagObj.getAsJsonArray("values"), out);
            } else {
                out.add(entry);
            }
        }
    }
}
