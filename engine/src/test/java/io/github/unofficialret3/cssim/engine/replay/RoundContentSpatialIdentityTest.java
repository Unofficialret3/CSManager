package io.github.unofficialret3.cssim.engine.replay;

import io.github.unofficialret3.cssim.engine.ai.AiWeights;
import io.github.unofficialret3.cssim.engine.combat.WeaponCategory;
import io.github.unofficialret3.cssim.engine.combat.WeaponDefinition;
import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.map.Cell;
import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.GridMapLoader;
import io.github.unofficialret3.cssim.engine.map.GridPosition;
import io.github.unofficialret3.cssim.engine.map.MapId;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Replay provenance coverage for the spatial reconstruction identity/geometry/
 * effective-zone digest {@code RoundContent.hash} now includes (roadmap §2.1-B,
 * atlas-interface-proposal.md's "Geometry identity and replay" section): a
 * derived-zone coordinate change must be detected even when every authored cell and
 * plan stays byte-identical, since {@code RoundContent}'s prior per-cell dump never
 * saw {@link GridMap#derivedZones()} at all.
 */
class RoundContentSpatialIdentityTest {

    private static final ZoneId T_SPAWN = new ZoneId("T_SPAWN");
    private static final ZoneId CT_SPAWN = new ZoneId("CT_SPAWN");
    private static final ZoneId HOLD = new ZoneId("HOLD"); // derived, not authored

    private static GridMap baseMap() {
        int width = 6;
        int height = 1;
        Cell[][] cells = new Cell[height][width];
        for (int x = 0; x < width; x++) {
            ZoneId zone = x == 0 ? T_SPAWN : x == width - 1 ? CT_SPAWN : null;
            cells[0][x] = new Cell(true, false, zone, false);
        }
        return GridMapLoader.loadForTesting(new MapId("replay-identity-test"), 32, width, height, cells);
    }

    private static WeaponDefinition weapon() {
        return new WeaponDefinition(
                "test_weapon", "Test Weapon", WeaponCategory.RIFLE, List.of(Side.T, Side.CT), 0,
                30, 0.7, 0.97, 4.0, 600);
    }

    private static RoundSetup setupWithHoldAt(GridMap base, int x) {
        GridMap withHold = base.withDerivedZones(Map.of(HOLD, List.of(new GridPosition(x, 0))));
        List<RoundSetup.PlayerSetup> players = new ArrayList<>();
        var tSpawns = withHold.walkableCellsInZone(T_SPAWN);
        var ctSpawns = withHold.walkableCellsInZone(CT_SPAWN);
        for (int slot = 0; slot < 5; slot++) {
            players.add(new RoundSetup.PlayerSetup(new PlayerId(slot + 1), Side.T,
                    withHold.cellCenter(tSpawns.get(0)), Attributes.AVERAGE, Disposition.NEUTRAL));
        }
        for (int slot = 0; slot < 5; slot++) {
            players.add(new RoundSetup.PlayerSetup(new PlayerId(slot + 6), Side.CT,
                    withHold.cellCenter(ctSpawns.get(0)), Attributes.AVERAGE, Disposition.NEUTRAL));
        }
        return new RoundSetup(withHold, weapon(), players, Map.of(), new AiWeights("test", Map.of()));
    }

    @Test
    void hashChangesWhenDerivedZoneCoordinateChangesWithAuthoredContentUnchanged() {
        GridMap base = baseMap();
        RoundSetup atX2 = setupWithHoldAt(base, 2);
        RoundSetup atX3 = setupWithHoldAt(base, 3);

        assertNotEquals(RoundContent.hash(atX2), RoundContent.hash(atX3),
                "a derived-zone coordinate change must change the replay content hash");
    }

    @Test
    void hashIsStableAcrossRepeatedComputationOfTheSameSetup() {
        RoundSetup setup = setupWithHoldAt(baseMap(), 2);
        assertEquals(RoundContent.hash(setup), RoundContent.hash(setup));
    }

    @Test
    void hashIsUnaffectedByDerivedZonesWhenNoneAreInstalled() {
        // Sanity: two setups over the identical authored map with no derived zones at
        // all still hash identically to each other (baseline determinism preserved).
        GridMap base = baseMap();
        List<RoundSetup.PlayerSetup> players = new ArrayList<>();
        var tSpawns = base.walkableCellsInZone(T_SPAWN);
        var ctSpawns = base.walkableCellsInZone(CT_SPAWN);
        for (int slot = 0; slot < 5; slot++) {
            players.add(new RoundSetup.PlayerSetup(new PlayerId(slot + 1), Side.T,
                    base.cellCenter(tSpawns.get(0)), Attributes.AVERAGE, Disposition.NEUTRAL));
        }
        for (int slot = 0; slot < 5; slot++) {
            players.add(new RoundSetup.PlayerSetup(new PlayerId(slot + 6), Side.CT,
                    base.cellCenter(ctSpawns.get(0)), Attributes.AVERAGE, Disposition.NEUTRAL));
        }
        RoundSetup first = new RoundSetup(base, weapon(), players, Map.of(), new AiWeights("test", Map.of()));
        RoundSetup second = new RoundSetup(base, weapon(), players, Map.of(), new AiWeights("test", Map.of()));
        assertEquals(RoundContent.hash(first), RoundContent.hash(second));
    }
}
