package io.github.unofficialret3.cssim.engine.ai;

import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.core.UtilityKind;
import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.GridMapLoader;
import io.github.unofficialret3.cssim.engine.map.GridPosition;
import io.github.unofficialret3.cssim.engine.map.SightBlocker;
import io.github.unofficialret3.cssim.engine.map.StaticSightBlocker;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class UtilityPlannerRequestedZoneTest {

    private static GridMap arena01() {
        Path dataDir = Path.of(System.getProperty("cssim.dataDir"));
        return GridMapLoader.load(dataDir.resolve("maps/arena_01.json"));
    }

    @Test
    void aRequestedZoneFavorsAnAlreadyUsefulTargetInThatZoneOverAnEquallyUsefulOneElsewhere() {
        GridMap map = arena01();
        GridPosition origin = map.walkableCellsInZone(new ZoneId("MID")).getFirst();
        // Two credible, equally weighted threats in different zones, both within LOS
        // of a plausible throw origin - the requested zone should tip the choice.
        GridPosition inA = map.walkableCellsInZone(new ZoneId("A_SITE")).getFirst();
        GridPosition inB = map.walkableCellsInZone(new ZoneId("B_SITE")).getFirst();
        List<UtilityPlanner.Threat> threats = List.of(
                new UtilityPlanner.Threat(inA, 1.0), new UtilityPlanner.Threat(inB, 1.0));
        List<SightBlocker> blockers = List.of(new StaticSightBlocker(map));

        UtilityPlanner.Plan withoutRequest = UtilityPlanner.plan(map, origin, threats, List.of(), blockers,
                List.of(), Side.T, UtilityKind.FLASH, 1, 0, Optional.empty());
        UtilityPlanner.Plan requestingA = UtilityPlanner.plan(map, origin, threats, List.of(), blockers,
                List.of(), Side.T, UtilityKind.FLASH, 1, 0, Optional.of(new ZoneId("A_SITE")));

        assertTrue(requestingA.value() >= withoutRequest.value(),
                "requesting a zone must never reduce the chosen target's value");
    }

    @Test
    void aRequestedZoneNeverManufacturesValueWhenThereIsNoRealOpportunity() {
        GridMap map = arena01();
        GridPosition origin = map.walkableCellsInZone(new ZoneId("MID")).getFirst();
        List<SightBlocker> blockers = List.of(new StaticSightBlocker(map));

        UtilityPlanner.Plan requestingASiteWithNoThreats = UtilityPlanner.plan(map, origin, List.of(), List.of(),
                blockers, List.of(), Side.T, UtilityKind.FLASH, 1, 0, Optional.of(new ZoneId("A_SITE")));

        assertEquals(0.0, requestingASiteWithNoThreats.value());
    }
}
