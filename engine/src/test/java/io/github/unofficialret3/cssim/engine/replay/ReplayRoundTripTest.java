package io.github.unofficialret3.cssim.engine.replay;

import io.github.unofficialret3.cssim.engine.ai.AiWeights;
import io.github.unofficialret3.cssim.engine.ai.AiWeightsLoader;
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
        var cells = map.walkableCellsInZone(new ZoneId(spawnZone));
        Position spawn = map.cellCenter(cells.get(index % cells.size()));
        return new RoundSetup.PlayerSetup(new PlayerId(id), side, spawn, Attributes.AVERAGE, Disposition.NEUTRAL, false);
    }

    private static RoundSetup roundSetup(GridMap map) {
        List<RoundSetup.PlayerSetup> players = new ArrayList<>();
        for (int i = 1; i <= 5; i++) players.add(player(i, Side.T, map, "T_SPAWN", i - 1));
        for (int i = 6; i <= 10; i++) players.add(player(i, Side.CT, map, "CT_SPAWN", i - 6));
        return new RoundSetup(map, weapons().weapons().get(0), players, Map.of(), aiWeights(), Map.of());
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
        ReplayWriter.write(replayFile, setup, seed, liveJournal, roles().revision(), aiWeights().revision());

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
