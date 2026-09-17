package io.github.unofficialret3.cssim.engine.ai;

import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.map.*;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class GameplanZoneObjectiveTest {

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
        return new AiWeights("test-gameplan-zone", Map.of());
    }

    @Test
    void aBoundTPlayerGetsOnlyThePlanZoneAsAPushCandidateNotTheHardcodedSites() {
        GridMap map = arena01();
        Player t = player(map, 1, Side.T, new ZoneId("T_SPAWN"));
        Rng rng = new Rng(1L);
        var tactical = new TacticalAi(map, List.of(t), new ZoneId("A_SITE"), new ZoneId("B_SITE"), weights(), rng,
                Map.of(), Map.of(t.id(), new ZoneId("MID")), Map.of());

        List<TacticalAction> candidates = tactical.candidatesForTesting(t);

        List<ZoneId> pushZones = candidates.stream()
                .filter(Push.class::isInstance).map(c -> ((Push) c).zone()).toList();
        assertEquals(List.of(new ZoneId("MID")), pushZones);
    }

    @Test
    void aBoundCtPlayerGetsOnlyThePlanZoneAsAHoldCandidateNotTheHardcodedSites() {
        GridMap map = arena01();
        Player ct = player(map, 6, Side.CT, new ZoneId("CT_SPAWN"));
        Rng rng = new Rng(1L);
        var tactical = new TacticalAi(map, List.of(ct), new ZoneId("A_SITE"), new ZoneId("B_SITE"), weights(), rng,
                Map.of(), Map.of(ct.id(), new ZoneId("MID")), Map.of());

        List<TacticalAction> candidates = tactical.candidatesForTesting(ct);

        List<ZoneId> holdZones = candidates.stream()
                .filter(Hold.class::isInstance).map(c -> ((Hold) c).zone()).toList();
        assertEquals(List.of(new ZoneId("MID")), holdZones);
    }

    @Test
    void anUnboundPlayerStillGetsBothHardcodedSites() {
        GridMap map = arena01();
        Player t = player(map, 1, Side.T, new ZoneId("T_SPAWN"));
        Rng rng = new Rng(1L);
        var tactical = new TacticalAi(map, List.of(t), new ZoneId("A_SITE"), new ZoneId("B_SITE"), weights(), rng);

        List<TacticalAction> candidates = tactical.candidatesForTesting(t);

        List<ZoneId> pushZones = candidates.stream()
                .filter(Push.class::isInstance).map(c -> ((Push) c).zone()).toList();
        assertEquals(List.of(new ZoneId("A_SITE"), new ZoneId("B_SITE")), pushZones);
    }

    @Test
    void aBoundPlayerStoppedAtTheirNonSiteObjectiveZoneIsEligibleToReposition() {
        GridMap map = arena01();
        var midCells = map.walkableCellsInZone(new ZoneId("MID"));
        Mover mover = new Mover(map, map.cellCenter(midCells.getFirst()), 200);
        Player t = new Player(new PlayerId(1), Side.T, mover, Attributes.AVERAGE);
        Rng rng = new Rng(1L);
        var tactical = new TacticalAi(map, List.of(t), new ZoneId("A_SITE"), new ZoneId("B_SITE"), weights(), rng,
                Map.of(), Map.of(t.id(), new ZoneId("MID")), Map.of());

        List<TacticalAction> candidates = tactical.candidatesForTesting(t);

        assertTrue(candidates.stream().anyMatch(Reposition.class::isInstance),
                "a player stopped at their own non-site gameplan objective must be eligible to reposition");
    }

    @Test
    void anUnboundPlayerStoppedInMidIsNotEligibleToRepositionThere() {
        GridMap map = arena01();
        var midCells = map.walkableCellsInZone(new ZoneId("MID"));
        Mover mover = new Mover(map, map.cellCenter(midCells.getFirst()), 200);
        Player t = new Player(new PlayerId(1), Side.T, mover, Attributes.AVERAGE);
        Rng rng = new Rng(1L);
        var tactical = new TacticalAi(map, List.of(t), new ZoneId("A_SITE"), new ZoneId("B_SITE"), weights(), rng);

        List<TacticalAction> candidates = tactical.candidatesForTesting(t);

        assertFalse(candidates.stream().anyMatch(Reposition.class::isInstance),
                "an unbound player standing in MID (not a site) must not be eligible to reposition there");
    }
}
