package io.github.unofficialret3.cssim.engine.tactics;

import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.map.*;
import io.github.unofficialret3.cssim.engine.map.analysis.MapAnalysis;
import io.github.unofficialret3.cssim.engine.map.analysis.MapAnalysisJson;
import io.github.unofficialret3.cssim.engine.map.analysis.TemplateEligibility;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class Map1To7TemplateInstantiationTest {

    private static final Path DATA_DIR = Path.of(System.getProperty("cssim.dataDir", "../data"));
    private static final List<String> PER_SITE_TEMPLATE_IDS =
            List.of("t-push", "t-split", "ct-heavy", "ct-explore", "ct-retake");
    private static final List<String> GLOBAL_TEMPLATE_IDS = List.of("ct-heavy-mid");

    @ParameterizedTest
    @ValueSource(strings = {"Map1", "Map2", "Map3", "Map4", "Map5", "Map6", "Map7"})
    void everyEligibleTemplateInstantiatesIntoAWalkableReachablePlan(String mapName) throws IOException {
        Path mapFile = DATA_DIR.resolve("maps/" + mapName + ".json");
        Path analysisFile = DATA_DIR.resolve("maps/analysis/" + mapName + ".analysis.json");
        GridMap baseMap = GridMapLoader.load(Files.readString(mapFile));
        MapAnalysis analysis = MapAnalysisJson.loadStamped(analysisFile, mapFile);
        GridMap augmentedMap = baseMap.withDerivedZones(TemplateInstantiator.buildDerivedZoneMap(analysis));

        StringBuilder matrix = new StringBuilder(mapName).append(":\n");
        int instantiated = 0;

        for (TemplateEligibility e : analysis.eligibility()) {
            matrix.append("  ").append(e.templateId()).append(e.site().map(s -> "/" + s).orElse(""))
                    .append(": ").append(e.eligible() ? "eligible" : "ineligible (" + e.reason() + ")").append('\n');
            if (!e.eligible()) continue;
            // t-default is not standalone-instantiable (its transitions target merged-context
            // phase ids like "t-push-a-execute" that only exist after instantiateDefault's
            // prefixing) - per TemplateInstantiator.instantiateStandalone's own javadoc, it
            // handles "every template except t-default". t-default's eligibility is still
            // printed above for the human-reviewed matrix, and is exercised separately by
            // tDefaultMergesCleanlyOnEveryMap via instantiateDefault.
            if (!PER_SITE_TEMPLATE_IDS.contains(e.templateId()) && !GLOBAL_TEMPLATE_IDS.contains(e.templateId())) {
                continue;
            }
            String templateFile = e.templateId() + ".json";
            GameplanTemplate template = TemplateJson.load(DATA_DIR.resolve("tactics/templates/" + templateFile));
            Optional<ZoneId> site = e.site().map(ZoneId::new);

            GameplanPlan plan = TemplateInstantiator.instantiateStandalone(template, analysis, site,
                    baseMap.mapId(), "gate2-v1");
            assertPlanIsWalkableAndReachable(plan, augmentedMap, mapName + "/" + e.templateId() + e.site().orElse(""));
            instantiated++;
        }
        System.out.println(matrix);
        assertTrue(instantiated > 0, mapName + ": no eligible per-site/global template instantiated at all");
    }

    @Test
    void tDefaultMergesCleanlyOnEveryMap() throws IOException {
        for (String mapName : List.of("Map1", "Map2", "Map3", "Map4", "Map5", "Map6", "Map7")) {
            Path mapFile = DATA_DIR.resolve("maps/" + mapName + ".json");
            Path analysisFile = DATA_DIR.resolve("maps/analysis/" + mapName + ".analysis.json");
            GridMap baseMap = GridMapLoader.load(Files.readString(mapFile));
            MapAnalysis analysis = MapAnalysisJson.loadStamped(analysisFile, mapFile);
            GridMap augmentedMap = baseMap.withDerivedZones(TemplateInstantiator.buildDerivedZoneMap(analysis));

            GameplanTemplate defaultTemplate = TemplateJson.load(DATA_DIR.resolve("tactics/templates/t-default.json"));
            GameplanTemplate pushTemplate = TemplateJson.load(DATA_DIR.resolve("tactics/templates/t-push.json"));
            GameplanTemplate splitTemplate = TemplateJson.load(DATA_DIR.resolve("tactics/templates/t-split.json"));

            GameplanPlan plan = TemplateInstantiator.instantiateDefault(defaultTemplate, pushTemplate, splitTemplate,
                    analysis, baseMap.mapId(), "gate2-v1");
            assertPlanIsWalkableAndReachable(plan, augmentedMap, mapName + "/t-default");
            assertTrue(plan.phases().stream().filter(p -> p.id().equals("gather")).findFirst().orElseThrow()
                    .transitions().size() > 0, mapName + ": Default has zero mid-round options - check t-push/t-split eligibility");
        }
    }

    private static void assertPlanIsWalkableAndReachable(GameplanPlan plan, GridMap map, String label) {
        ZoneId spawn = new ZoneId(plan.side() + "_SPAWN");
        List<GridPosition> spawnCells = map.walkableCellsInZone(spawn);
        for (GameplanPhase phase : plan.phases()) {
            for (GameplanSlot slot : phase.definition().slots()) {
                List<GridPosition> cells = map.walkableCellsInZone(slot.zoneObjective());
                assertFalse(cells.isEmpty(), label + ": phase " + phase.id() + " targets an empty zone " + slot.zoneObjective());
                boolean reachable = spawnCells.stream().anyMatch(spawnCell ->
                        cells.stream().anyMatch(target -> Pathfinder.findPath(map, spawnCell, target).isPresent()));
                assertTrue(reachable, label + ": phase " + phase.id() + "'s zone " + slot.zoneObjective()
                        + " is not reachable from " + spawn);
            }
        }
    }
}
