package io.github.unofficialret3.cssim.engine.tactics;

import io.github.unofficialret3.cssim.engine.ai.RoleCatalog;
import io.github.unofficialret3.cssim.engine.ai.RoleCatalogLoader;
import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.core.UtilityKind;
import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.GridMapLoader;
import io.github.unofficialret3.cssim.engine.map.MapId;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class GameplanLoaderTest {

    private static GridMap arena01() {
        Path dataDir = Path.of(System.getProperty("cssim.dataDir"));
        return GridMapLoader.load(dataDir.resolve("maps/arena_01.json"));
    }

    private static RoleCatalog roles() {
        Path dataDir = Path.of(System.getProperty("cssim.dataDir"));
        return RoleCatalogLoader.load(dataDir.resolve("roles.json"));
    }

    private static String validJson() {
        return """
                {
                  "schemaVersion": 1,
                  "id": "measured-default",
                  "revision": "p3-v1",
                  "mapId": "arena_01",
                  "side": "T",
                  "displayName": "Measured Default",
                  "tags": ["DEFAULT", "SLOW_TEMPO"],
                  "slots": [
                    {"role": "Anchor", "zoneObjective": "A_SITE"},
                    {"role": "Support", "zoneObjective": "A_SITE", "utilityObjective": {"kind": "SMOKE", "zone": "A_SITE"}},
                    {"zoneObjective": "MID"},
                    {"role": "Entry", "zoneObjective": "B_SITE"},
                    {"role": "Lurker", "zoneObjective": "B_SITE"}
                  ]
                }
                """;
    }

    @Test
    void loadsAValidPlan() {
        GameplanDefinition plan = GameplanLoader.load(validJson(), arena01(), roles());

        assertEquals("measured-default", plan.id());
        assertEquals(new MapId("arena_01"), plan.mapId());
        assertEquals(Side.T, plan.side());
        assertEquals(java.util.Set.of(TacticArchetype.DEFAULT, TacticArchetype.SLOW_TEMPO), plan.tags());
        assertEquals(5, plan.slots().size());
        assertEquals("", plan.slots().get(2).role());
        assertEquals(new ZoneId("MID"), plan.slots().get(2).zoneObjective());
        assertTrue(plan.slots().get(1).utilityObjective().isPresent());
        assertEquals(UtilityKind.SMOKE, plan.slots().get(1).utilityObjective().get().kind());
    }

    @Test
    void rejectsWrongSlotCount() {
        String json = validJson().replaceFirst("\\{\"role\": \"Lurker\".*?\\}\n\\s*\\]", "]");
        assertThrows(IllegalArgumentException.class, () -> GameplanLoader.load(json, arena01(), roles()));
    }

    @Test
    void rejectsAMapIdThatDoesNotMatchTheLoadedMap() {
        String json = validJson().replace("\"arena_01\"", "\"control_01\"");
        assertThrows(IllegalArgumentException.class, () -> GameplanLoader.load(json, arena01(), roles()));
    }

    @Test
    void rejectsAnUnknownRole() {
        String json = validJson().replace("\"Anchor\"", "\"NotARole\"");
        assertThrows(IllegalArgumentException.class, () -> GameplanLoader.load(json, arena01(), roles()));
    }

    @Test
    void rejectsAZoneWithNoWalkableCells() {
        String json = validJson().replace("\"MID\"", "\"NOT_A_ZONE\"");
        assertThrows(IllegalArgumentException.class, () -> GameplanLoader.load(json, arena01(), roles()));
    }

    @Test
    void rejectsMolotovUtilityObjectives() {
        String json = validJson().replace("\"kind\": \"SMOKE\"", "\"kind\": \"MOLOTOV\"");
        assertThrows(IllegalArgumentException.class, () -> GameplanLoader.load(json, arena01(), roles()));
    }

    @Test
    void rejectsAnUnknownTag() {
        String json = validJson().replace("\"DEFAULT\"", "\"NOT_A_TAG\"");
        assertThrows(IllegalArgumentException.class, () -> GameplanLoader.load(json, arena01(), roles()));
    }

    @Test
    void rejectsUnknownTopLevelFields() {
        String json = validJson().replace("\"schemaVersion\": 1,", "\"schemaVersion\": 1, \"bogus\": true,");
        assertThrows(IllegalArgumentException.class, () -> GameplanLoader.load(json, arena01(), roles()));
    }
}
