package io.github.unofficialret3.cssim.engine.core;

import io.github.unofficialret3.cssim.engine.ai.AiWeights;
import io.github.unofficialret3.cssim.engine.combat.WeaponCategory;
import io.github.unofficialret3.cssim.engine.combat.WeaponDefinition;
import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.GridMapLoader;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EngineSubmitGameplanChoiceTest {

    private static GridMap arena01() {
        Path dataDir = Path.of(System.getProperty("cssim.dataDir"));
        return GridMapLoader.load(dataDir.resolve("maps/arena_01.json"));
    }

    private static WeaponDefinition dummyWeapon() {
        return new WeaponDefinition("test_weapon", "Test Weapon", WeaponCategory.RIFLE,
                List.of(Side.T, Side.CT), 0, 30, 0.7, 0.97, 4.0, 600);
    }

    private static RoundSetup.PlayerSetup playerSetup(GridMap map, int id, Side side, String spawnZone) {
        var cells = map.walkableCellsInZone(new ZoneId(spawnZone));
        var position = map.cellCenter(cells.get((id - 1) % cells.size()));
        return new RoundSetup.PlayerSetup(new PlayerId(id), side, position, Attributes.AVERAGE, Disposition.NEUTRAL);
    }

    private static List<RoundSetup.PlayerSetup> tenPlayers(GridMap map) {
        List<RoundSetup.PlayerSetup> players = new ArrayList<>();
        for (int i = 1; i <= 5; i++) players.add(playerSetup(map, i, Side.T, "T_SPAWN"));
        for (int i = 6; i <= 10; i++) players.add(playerSetup(map, i, Side.CT, "CT_SPAWN"));
        return players;
    }

    private static RoundSetup setup(GridMap map) {
        AiWeights zeroWeights = new AiWeights("test-p8b-wiring", Map.of());
        return new RoundSetup(map, dummyWeapon(), tenPlayers(map), Map.of(), zeroWeights);
    }

    private static final Map<PlayerId, ZoneId> MID_FOR_EVERY_T = Map.of(
            new PlayerId(1), new ZoneId("MID"), new PlayerId(2), new ZoneId("MID"),
            new PlayerId(3), new ZoneId("MID"), new PlayerId(4), new ZoneId("MID"),
            new PlayerId(5), new ZoneId("MID"));

    private static double averageMidPresenceTicksViaEngine(
            RoundSetup roundSetup, Decision tDecision, Decision ctDecision, Side sideToMeasure, long seedBase, int seeds) {
        GridMap map = roundSetup.map();
        long totalMidTicks = 0;
        for (int s = 0; s < seeds; s++) {
            long seed = seedBase + s;
            Engine engine = new Engine(roundSetup, seed);
            engine.submit(new DummyController().decide(engine.advanceToNextDecisionPoint()));
            engine.advanceToNextDecisionPoint();
            engine.submit(Side.T, tDecision);
            engine.submit(Side.CT, ctDecision);
            RoundState round = engine.round();
            RoundSimulator simulator = engine.simulator();

            for (int tick = 0; tick < 200 && !round.isOver(); tick++) {
                simulator.advanceOneTick();
                for (Player player : round.players()) {
                    if (player.side() != sideToMeasure || !player.alive()) continue;
                    var cell = map.gridPositionOf(player.mover().position());
                    var zone = map.cellAt(cell.x(), cell.y()).zoneId();
                    if (zone != null && zone.equals(new ZoneId("MID"))) totalMidTicks++;
                }
            }
        }
        return totalMidTicks / (double) seeds;
    }

    /** Same technique as {@link #averageMidPresenceTicksViaEngine}, but measures a fixed
     *  zone for a specific subset of players (identified by {@link PlayerId}) rather than
     *  every player on a whole side - needed to distinguish "this player individually has
     *  no objective" from "this player's whole side happens to have a lower average". */
    private static double averageZonePresenceTicksForPlayersViaEngine(
            RoundSetup roundSetup, Decision tDecision, Decision ctDecision,
            List<PlayerId> playersToMeasure, String zoneName, long seedBase, int seeds) {
        GridMap map = roundSetup.map();
        ZoneId zone = new ZoneId(zoneName);
        long totalZoneTicks = 0;
        for (int s = 0; s < seeds; s++) {
            long seed = seedBase + s;
            Engine engine = new Engine(roundSetup, seed);
            engine.submit(new DummyController().decide(engine.advanceToNextDecisionPoint()));
            engine.advanceToNextDecisionPoint();
            engine.submit(Side.T, tDecision);
            engine.submit(Side.CT, ctDecision);
            RoundState round = engine.round();
            RoundSimulator simulator = engine.simulator();

            for (int tick = 0; tick < 200 && !round.isOver(); tick++) {
                simulator.advanceOneTick();
                for (Player player : round.players()) {
                    if (!playersToMeasure.contains(player.id()) || !player.alive()) continue;
                    var cell = map.gridPositionOf(player.mover().position());
                    var cellZone = map.cellAt(cell.x(), cell.y()).zoneId();
                    if (cellZone != null && cellZone.equals(zone)) totalZoneTicks++;
                }
            }
        }
        return totalZoneTicks / (double) seeds;
    }

    @Test
    void aSubmittedGameplanChoiceMeasurablyChangesTheChoosingSidesBehavior() {
        GridMap map = arena01();
        RoundSetup roundSetup = setup(map);

        double baseline = averageMidPresenceTicksViaEngine(
                roundSetup, new Acknowledge(), new Acknowledge(), Side.T, 200L, 10);
        double withChoice = averageMidPresenceTicksViaEngine(
                roundSetup, new GameplanChoice(MID_FOR_EVERY_T), new Acknowledge(), Side.T, 200L, 10);

        assertTrue(withChoice > baseline,
                () -> "expected the T-side GameplanChoice (" + withChoice
                        + " avg MID ticks) to exceed the all-Acknowledge baseline (" + baseline + ")");
    }

    @Test
    void aCtSubmittedGameplanChoiceAlsoMeasurablyChangesItsOwnBehavior() {
        GridMap map = arena01();
        RoundSetup roundSetup = setup(map);

        double baseline = averageMidPresenceTicksViaEngine(
                roundSetup, new Acknowledge(), new Acknowledge(), Side.CT, 300L, 10);
        Map<PlayerId, ZoneId> midForEveryCt = Map.of(
                new PlayerId(6), new ZoneId("MID"), new PlayerId(7), new ZoneId("MID"),
                new PlayerId(8), new ZoneId("MID"), new PlayerId(9), new ZoneId("MID"),
                new PlayerId(10), new ZoneId("MID"));
        double withChoice = averageMidPresenceTicksViaEngine(
                roundSetup, new Acknowledge(), new GameplanChoice(midForEveryCt), Side.CT, 300L, 10);

        assertTrue(withChoice > baseline,
                () -> "expected the CT-side GameplanChoice (" + withChoice
                        + " avg MID ticks) to exceed the all-Acknowledge baseline (" + baseline + ")");
    }

    @Test
    void allAcknowledgeRoundsAreReproducible() {
        GridMap map = arena01();
        RoundSetup roundSetup = setup(map);

        // Two independent measurements of the identical all-Acknowledge scenario must
        // agree exactly (same seeds, same decisions) - proving the merge logic for this
        // case is deterministic. (The actual backward-compat claim - that an Acknowledged
        // side's players genuinely inherit roundSetup's own pre-seeded gameplanZoneObjectives
        // through the barrier - is proven separately, with non-empty content, by
        // anAcknowledgingSideInheritsTheRoundSetupsPreSeededGameplanZoneObjectives below.)
        double first = averageMidPresenceTicksViaEngine(
                roundSetup, new Acknowledge(), new Acknowledge(), Side.T, 400L, 10);
        double second = averageMidPresenceTicksViaEngine(
                roundSetup, new Acknowledge(), new Acknowledge(), Side.T, 400L, 10);

        assertEquals(first, second, 1e-9);
    }

    @Test
    void anAcknowledgingSideInheritsTheRoundSetupsPreSeededGameplanZoneObjectives() {
        GridMap map = arena01();
        RoundSetup baselineSetup = setup(map);
        AiWeights zeroWeights = new AiWeights("test-p8b-fallback", Map.of());
        RoundSetup preSeededSetup = new RoundSetup(map, dummyWeapon(), tenPlayers(map), Map.of(),
                zeroWeights, MID_FOR_EVERY_T);

        // Neither side submits a GameplanChoice here - both Acknowledge. The only way
        // preSeededSetup's MID_FOR_EVERY_T can reach TacticalAi is via
        // withCommittedGameplanChoices()'s Acknowledge fallback branch, falling back to
        // roundSetup.gameplanZoneObjectives() itself - and this drives that fallback
        // through the real Engine.submit barrier, not around it via StandardRound.assemble
        // directly (contrast StandardRoundGameplanWiringTest, which proves the same map
        // reaches TacticalAi but bypasses Engine/GameplanChoice/Acknowledge entirely).
        double baseline = averageMidPresenceTicksViaEngine(
                baselineSetup, new Acknowledge(), new Acknowledge(), Side.T, 700L, 10);
        double withPreSeededObjectives = averageMidPresenceTicksViaEngine(
                preSeededSetup, new Acknowledge(), new Acknowledge(), Side.T, 700L, 10);

        assertTrue(withPreSeededObjectives > baseline,
                () -> "expected the pre-seeded RoundSetup's gameplanZoneObjectives (" + withPreSeededObjectives
                        + " avg MID ticks) to exceed the empty-map baseline (" + baseline
                        + " avg MID ticks) once acknowledged through Engine");
    }

    @Test
    void aPartialGameplanChoiceGivesUnnamedPlayersNoObjectiveInsteadOfTheDiscardedOriginal() {
        GridMap map = arena01();
        AiWeights zeroWeights = new AiWeights("test-p8b-full-replace", Map.of());
        List<RoundSetup.PlayerSetup> players = tenPlayers(map);
        Map<PlayerId, ZoneId> allTToASite = Map.of(
                new PlayerId(1), new ZoneId("A_SITE"), new PlayerId(2), new ZoneId("A_SITE"),
                new PlayerId(3), new ZoneId("A_SITE"), new PlayerId(4), new ZoneId("A_SITE"),
                new PlayerId(5), new ZoneId("A_SITE"));
        RoundSetup setupWithDiscardedASiteEntries = new RoundSetup(map, dummyWeapon(), players, Map.of(),
                zeroWeights, allTToASite);
        RoundSetup setupWithNoOriginalEntriesAtAll = new RoundSetup(map, dummyWeapon(), players, Map.of(),
                zeroWeights, Map.of());

        Map<PlayerId, ZoneId> midForPlayers1To3 = Map.of(
                new PlayerId(1), new ZoneId("MID"), new PlayerId(2), new ZoneId("MID"), new PlayerId(3), new ZoneId("MID"));
        List<PlayerId> unnamedPlayers = List.of(new PlayerId(4), new PlayerId(5));
        GameplanChoice partialChoice = new GameplanChoice(midForPlayers1To3);

        // Both scenarios submit the exact same T decision (a GameplanChoice naming only
        // players 1-3) and the exact same CT decision (Acknowledge) - the only difference
        // is whether the RoundSetup passed to Engine originally carried a (to-be-discarded)
        // A_SITE entry for players 4 and 5. Holding the submitted decisions identical rules
        // out combat-dynamics confounds (players 1-3's own target zone is unchanged between
        // scenarios either way): full-replace semantics mean withCommittedGameplanChoices()
        // never even looks at roundSetup.gameplanZoneObjectives() for a player whose side
        // submitted a GameplanChoice, so the two merged setups - and therefore this whole
        // deterministic simulation - must come out byte-for-byte identical. The pre-fix
        // per-player overlay bug would instead let setupWithDiscardedASiteEntries' original
        // A_SITE entry leak through for players 4 and 5, measurably diverging from the
        // setup that never had one to leak.
        double aSiteWithDiscardedOriginal = averageZonePresenceTicksForPlayersViaEngine(
                setupWithDiscardedASiteEntries, partialChoice, new Acknowledge(), unnamedPlayers, "A_SITE", 800L, 10);
        double aSiteWithNoOriginalAtAll = averageZonePresenceTicksForPlayersViaEngine(
                setupWithNoOriginalEntriesAtAll, partialChoice, new Acknowledge(), unnamedPlayers, "A_SITE", 800L, 10);

        assertEquals(aSiteWithNoOriginalAtAll, aSiteWithDiscardedOriginal, 1e-9,
                () -> "expected players 4 and 5's A_SITE presence to be identical regardless of whether roundSetup"
                        + " originally carried a discarded A_SITE entry for them (" + aSiteWithDiscardedOriginal
                        + " vs. " + aSiteWithNoOriginalAtAll + "), proving full-replace semantics rather than a"
                        + " per-player overlay of the discarded original map");
    }

    @Test
    void aGameplanChoiceNamingAPlayerFromTheOtherSideThrowsAndLeavesTheBarrierResubmittable() {
        GridMap map = arena01();
        RoundSetup roundSetup = setup(map);
        Engine engine = new Engine(roundSetup, 500L);
        engine.submit(new DummyController().decide(engine.advanceToNextDecisionPoint()));
        engine.advanceToNextDecisionPoint();

        // PlayerId 6 is on Side.CT, not Side.T.
        Map<PlayerId, ZoneId> wrongSidePlayer = Map.of(new PlayerId(6), new ZoneId("MID"));
        assertThrows(IllegalArgumentException.class,
                () -> engine.submit(Side.T, new GameplanChoice(wrongSidePlayer)));

        // The rejected submission must not have been buffered - T can still submit a
        // valid decision afterward.
        engine.submit(Side.T, new Acknowledge());
        engine.submit(Side.CT, new Acknowledge());
        assertFalse(engine.round().isOver());
    }

    @Test
    void journalRecordsExactlyTheSubmittedDecisions() {
        GridMap map = arena01();
        RoundSetup roundSetup = setup(map);
        Engine engine = new Engine(roundSetup, 600L);
        engine.submit(new DummyController().decide(engine.advanceToNextDecisionPoint()));
        engine.advanceToNextDecisionPoint();
        GameplanChoice tChoice = new GameplanChoice(MID_FOR_EVERY_T);
        Acknowledge ctAcknowledge = new Acknowledge();

        engine.submit(Side.T, tChoice);
        engine.submit(Side.CT, ctAcknowledge);

        List<AcceptedInput> journal = engine.journal();
        AcceptedInput tEntry = journal.stream().filter(entry -> entry.side() == Side.T).findFirst().orElseThrow();
        AcceptedInput ctEntry = journal.stream().filter(entry -> entry.side() == Side.CT).findFirst().orElseThrow();
        assertEquals(tChoice, tEntry.decision());
        assertEquals(ctAcknowledge, ctEntry.decision());
    }
}
