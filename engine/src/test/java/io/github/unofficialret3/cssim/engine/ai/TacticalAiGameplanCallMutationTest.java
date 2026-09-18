package io.github.unofficialret3.cssim.engine.ai;

import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.map.*;
import io.github.unofficialret3.cssim.engine.tactics.UtilityObjective;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class TacticalAiGameplanCallMutationTest {

    private static GridMap arena01() {
        java.nio.file.Path dataDir = java.nio.file.Path.of(System.getProperty("cssim.dataDir"));
        return GridMapLoader.load(dataDir.resolve("maps/arena_01.json"));
    }

    private static Player player(GridMap map, int id, Side side, ZoneId spawnZone) {
        GridPosition at = map.walkableCellsInZone(spawnZone).getFirst();
        Mover mover = new Mover(map, map.cellCenter(at), 200);
        return new Player(new PlayerId(id), side, mover, Attributes.AVERAGE);
    }

    private static AiWeights weights() {
        return new AiWeights("test-gameplan-mutation", Map.of());
    }

    @Test
    void applyGameplanZoneCallRebindsAnUnboundPlayerAtRuntime() {
        GridMap map = arena01();
        Player t = player(map, 1, Side.T, new ZoneId("T_SPAWN"));
        var tactical = new TacticalAi(map, List.of(t), new ZoneId("A_SITE"), new ZoneId("B_SITE"), weights(), new Rng(1L));

        tactical.applyGameplanZoneCall(t.id(), new ZoneId("MID"));

        boolean sawMid = false;
        for (int i = 0; i < 200; i++) {
            List<TacticalAction> candidates = tactical.candidatesForTesting(t);
            if (candidates.stream().anyMatch(c -> c instanceof Push push && push.zone().equals(new ZoneId("MID")))) {
                sawMid = true;
            }
        }
        assertTrue(sawMid, "the runtime call must be reflected in candidate generation, same as a construction-time call");
    }

    @Test
    void applyGameplanZoneCallCanRebindAnAlreadyBoundPlayerAgain() {
        GridMap map = arena01();
        Player t = player(map, 1, Side.T, new ZoneId("T_SPAWN"));
        var tactical = new TacticalAi(map, List.of(t), new ZoneId("A_SITE"), new ZoneId("B_SITE"), weights(), new Rng(1L),
                Map.of(), Map.of(t.id(), new ZoneId("MID")), Map.of());

        tactical.applyGameplanZoneCall(t.id(), new ZoneId("B_SITE"));

        boolean sawBSiteAsInjectedNonHardcodedTarget = false;
        for (int i = 0; i < 200; i++) {
            List<TacticalAction> candidates = tactical.candidatesForTesting(t);
            long bSitePushCount = candidates.stream().filter(c -> c instanceof Push push && push.zone().equals(new ZoneId("B_SITE"))).count();
            // Exactly one Push(B_SITE) candidate must ever appear (never duplicated by
            // the old MID-targeted InjectZoneCandidateRule surviving alongside a new one).
            assertTrue(bSitePushCount <= 1, "B_SITE push must never be duplicated after rebinding");
            if (bSitePushCount == 1) sawBSiteAsInjectedNonHardcodedTarget = true;
        }
        assertTrue(sawBSiteAsInjectedNonHardcodedTarget);
    }

    @Test
    void applyGameplanUtilityCallSetsAndClearsAnEntry() {
        GridMap map = arena01();
        Player t = player(map, 1, Side.T, new ZoneId("T_SPAWN"));
        var tactical = new TacticalAi(map, List.of(t), new ZoneId("A_SITE"), new ZoneId("B_SITE"), weights(), new Rng(1L));
        var objective = new UtilityObjective(UtilityKind.SMOKE, new ZoneId("MID"));

        tactical.applyGameplanUtilityCall(t.id(), Optional.of(objective));
        assertEquals(Optional.of(objective), tactical.utilityObjectiveForTesting(t.id()));

        tactical.applyGameplanUtilityCall(t.id(), Optional.empty());
        assertEquals(Optional.empty(), tactical.utilityObjectiveForTesting(t.id()));
    }

    @Test
    void constructorBehaviorIsUnchangedForAGameplanBoundPlayer() {
        GridMap map = arena01();
        Player t = player(map, 1, Side.T, new ZoneId("T_SPAWN"));
        var tactical = new TacticalAi(map, List.of(t), new ZoneId("A_SITE"), new ZoneId("B_SITE"), weights(), new Rng(1L),
                Map.of(), Map.of(t.id(), new ZoneId("MID")), Map.of());

        List<TacticalAction> candidates = tactical.candidatesForTesting(t);

        assertTrue(candidates.stream().anyMatch(c -> c instanceof Push push && push.zone().equals(new ZoneId("MID"))),
                "construction-time binding must still work exactly as it did before this task");
    }
}
