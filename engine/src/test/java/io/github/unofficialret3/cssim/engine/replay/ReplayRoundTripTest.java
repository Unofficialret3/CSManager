package io.github.unofficialret3.cssim.engine.replay;

import io.github.unofficialret3.cssim.engine.ai.AiWeights;
import io.github.unofficialret3.cssim.engine.ai.AiWeightsLoader;
import io.github.unofficialret3.cssim.engine.ai.RoleAssignment;
import io.github.unofficialret3.cssim.engine.ai.RoleCatalog;
import io.github.unofficialret3.cssim.engine.ai.RoleCatalogLoader;
import io.github.unofficialret3.cssim.engine.combat.WeaponCatalog;
import io.github.unofficialret3.cssim.engine.combat.WeaponCatalogLoader;
import io.github.unofficialret3.cssim.engine.core.AcceptedInput;
import io.github.unofficialret3.cssim.engine.core.Acknowledge;
import io.github.unofficialret3.cssim.engine.core.Attributes;
import io.github.unofficialret3.cssim.engine.core.Disposition;
import io.github.unofficialret3.cssim.engine.core.Engine;
import io.github.unofficialret3.cssim.engine.core.GameplanChoice;
import io.github.unofficialret3.cssim.engine.core.PlayerId;
import io.github.unofficialret3.cssim.engine.core.RoundSetup;
import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.GridMapLoader;
import io.github.unofficialret3.cssim.engine.map.Position;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ReplayRoundTripTest {

    private static Path dataDir() {
        return Path.of(System.getProperty("cssim.dataDir"));
    }

    private static GridMap arena01() {
        return GridMapLoader.load(dataDir().resolve("maps/arena_01.json"));
    }

    private static WeaponCatalog weapons() {
        return WeaponCatalogLoader.load(dataDir().resolve("weapons.json"));
    }

    private static RoleCatalog roles() {
        return RoleCatalogLoader.load(dataDir().resolve("roles.json"));
    }

    private static AiWeights aiWeights() {
        return AiWeightsLoader.load(dataDir().resolve("ai_weights.json"));
    }

    private static RoundSetup.PlayerSetup player(int id, Side side, GridMap map, String spawnZone, int index) {
        return player(id, side, map, spawnZone, index, Disposition.NEUTRAL);
    }

    private static RoundSetup.PlayerSetup player(
            int id, Side side, GridMap map, String spawnZone, int index, Disposition disposition) {
        var cells = map.walkableCellsInZone(new ZoneId(spawnZone));
        Position spawn = map.cellCenter(cells.get(index % cells.size()));
        return new RoundSetup.PlayerSetup(new PlayerId(id), side, spawn, new Attributes(50,50,50,50,50,50,50,50,50,77.5), disposition, false);
    }

    private static RoundSetup roundSetup(GridMap map) {
        List<RoundSetup.PlayerSetup> players = new ArrayList<>();
        // Player 1 gets a non-neutral disposition, so this fixture proves that
        // per-round content beyond the AVERAGE/NEUTRAL defaults survives the round
        // trip, not just the trivial empty case.
        Disposition aggressiveIndependent = new Disposition(0.6, -0.4, 0.2);
        players.add(player(1, Side.T, map, "T_SPAWN", 0, aggressiveIndependent));
        for (int i = 2; i <= 5; i++) players.add(player(i, Side.T, map, "T_SPAWN", i - 1));
        for (int i = 6; i <= 10; i++) players.add(player(i, Side.CT, map, "CT_SPAWN", i - 6));

        // A non-empty role assignment (pinned to a real zone on this map) and a
        // non-empty gameplan zone objective, so both fields carry real content through
        // the round trip rather than an empty map.
        Map<PlayerId, RoleAssignment> roleAssignments =
                Map.of(new PlayerId(1), RoleAssignment.pinnedTo(roles().require("Anchor"), new ZoneId("A_SITE")));
        Map<PlayerId, ZoneId> gameplanZoneObjectives = Map.of(new PlayerId(3), new ZoneId("B_SITE"));

        return new RoundSetup(map, weapons().weapons().get(0), players, roleAssignments, aiWeights(),
                gameplanZoneObjectives);
    }

    @Test
    void aPersistedAndReloadedReplayReproducesTheIdenticalEventHash(@TempDir Path dir) {
        GridMap map = arena01();
        RoundSetup setup = roundSetup(map);
        long seed = 12345L;

        // Live run through the real barrier, mixing both Decision types.
        Engine live = new Engine(setup, seed);
        live.advanceToNextDecisionPoint();
        live.submit(new io.github.unofficialret3.cssim.engine.core.Acknowledge());
        live.advanceToNextDecisionPoint();
        Map<PlayerId, ZoneId> ctChoice = Map.of(new PlayerId(6), new ZoneId("MID"));
        live.submit(Side.T, new Acknowledge());
        live.submit(Side.CT, new GameplanChoice(ctChoice));
        while (!live.isFinished()) {
            live.advanceOneTick();
        }
        String liveHash = live.state().eventStream().contentHash();
        List<AcceptedInput> liveJournal = live.journal();

        // Persist to a real file.
        Path replayFile = dir.resolve("replay.json");
        ReplayWriter.write(replayFile, setup, seed, liveJournal, roles().revision(), aiWeights().revision(),
                weapons().revision());

        // Reload against freshly, independently loaded catalogs (not the same in-memory
        // objects the live round used) - proving the round-trip goes through content
        // identifiers, not object identity.
        ReplayLoader.LoadedReplay loaded = ReplayLoader.load(replayFile, arena01(), weapons(), roles(), aiWeights());

        // Replay the loaded journal through a fresh Engine.
        Engine replay = new Engine(loaded.roundSetup(), loaded.seed());
        replay.advanceToNextDecisionPoint();
        replay.submit(new io.github.unofficialret3.cssim.engine.core.Acknowledge());
        replay.advanceToNextDecisionPoint();
        for (AcceptedInput input : loaded.journal()) {
            replay.submit(input.side(), input.decision());
        }
        while (!replay.isFinished()) {
            replay.advanceOneTick();
        }
        String replayHash = replay.state().eventStream().contentHash();

        assertEquals(liveHash, replayHash);
    }
}
