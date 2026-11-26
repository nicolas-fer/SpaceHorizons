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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BlocksMotionInHeightmapTagTest {

    private static final Path TAGS_ROOT = Path.of("src/main/resources/data");

    @Test
    void blocksMotionInHeightmapCoversAllPlanetStones() throws IOException {
        assertCoversAllPlanetStones("blocks_motion_in_heightmap.json");
    }

    @Test
    void blocksMotionInHeightmapNoLeavesCoversAllPlanetStones() throws IOException {
        assertCoversAllPlanetStones("blocks_motion_in_heightmap_no_leaves.json");
    }

    /** MOTION_BLOCKING_NO_LEAVES só enxerga a própria tag: as duas listas têm de andar juntas. */
    @Test
    void bothHeightmapTagsListTheSameValues() throws IOException {
        assertEquals(readTag("blocks_motion_in_heightmap.json").getAsJsonArray("values"),
                readTag("blocks_motion_in_heightmap_no_leaves.json").getAsJsonArray("values"),
                "blocks_motion_in_heightmap.json and blocks_motion_in_heightmap_no_leaves.json diverged");
    }

    private static void assertCoversAllPlanetStones(String fileName) throws IOException {
        Set<String> resolved = new HashSet<>();
        collectBlockTagValues(readTag(fileName).getAsJsonArray("values"), resolved);

        for (String stoneId : ContentIds.PLANET_STONES) {
            String fullId = "spacehorizons:" + stoneId;
            assertTrue(resolved.contains(fullId), "Missing planet stone in " + fileName + ": " + fullId);
        }
    }

    private static JsonObject readTag(String fileName) throws IOException {
        Path tag = TAGS_ROOT.resolve("minecraft/tags/block/" + fileName);
        assertTrue(Files.exists(tag), "Missing " + tag);

        JsonObject root = JsonParser.parseString(Files.readString(tag)).getAsJsonObject();
        assertTrue(root.has("replace"), fileName + " must declare replace");
        assertFalse(root.get("replace").getAsBoolean(), fileName + " must use replace=false");
        return root;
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
