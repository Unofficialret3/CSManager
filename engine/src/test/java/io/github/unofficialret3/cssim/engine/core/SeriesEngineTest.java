package io.github.unofficialret3.cssim.engine.core;

import io.github.unofficialret3.cssim.engine.ai.AiWeightsLoader;
import io.github.unofficialret3.cssim.engine.ai.RoleCatalog;
import io.github.unofficialret3.cssim.engine.combat.*;
import io.github.unofficialret3.cssim.engine.economy.*;
import io.github.unofficialret3.cssim.engine.igl.IglProfile;
import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.GridMapLoader;
import io.github.unofficialret3.cssim.engine.map.GridPosition;
import io.github.unofficialret3.cssim.engine.map.MapId;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import io.github.unofficialret3.cssim.engine.tactics.RoundTactics;
import java.nio.file.Path;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** J-07 series/veto acceptance (roadmap J4 &#167;9): BO1/BO3 veto scripts, side-choice
 * ownership, early series termination, fresh per-map economy/tendency, explicit-override
 * journaling and missing-map validation — driven through the production
 * {@link Engine#series}, reusing J-06's proven deterministic round-control technique
 * (see {@code RegulationLifecycleEngineTest}) since the underlying combat/objective
 * mechanics are unchanged; the map pool here is a placeholder, not a designed map (the
 * real seven-map pool remains human "S" work, flagged in roadmap.md).
 */
class SeriesEngineTest {
    private static final TeamId A = new TeamId("alpha"), B = new TeamId("bravo");
    private static final List<PlayerId> TEAM_A = List.of(p(0), p(1), p(2), p(3), p(4));
    private static final List<PlayerId> TEAM_B = List.of(p(5), p(6), p(7), p(8), p(9));
    private static PlayerId p(int id) { return new PlayerId(id); }
    private static final int WIDTH = 400;

    private static GridMap map(String id) {
        String zones = "T".repeat(10) + "A".repeat(10) + "B".repeat(10) + "M".repeat(WIDTH - 40) + "O".repeat(10);
        String cells = ".".repeat(WIDTH);
        return GridMapLoader.load("""
                {"mapId":"%s","cellSize":32,"width":%d,"height":1,
                "legend":{".":{"walkable":true,"blocksSight":false}},
                "cells":["%s"],
                "zoneLegend":{"T":"T_SPAWN","M":"MID","A":"A_SITE","B":"B_SITE","O":"CT_SPAWN"},
                "zones":["%s"]}
                """.formatted(id, WIDTH, cells, zones));
    }
    private static WeaponCatalog harmlessCatalog() throws Exception {
        var catalog = WeaponCatalogLoader.load(Path.of(System.getProperty("cssim.dataDir"), "weapons.json"));
        var harmless = catalog.weapons().stream().map(w -> new WeaponDefinition(w.id(), w.name(), w.category(), w.purchaseSides(),
                w.price(), 1e-9, w.armorPenetration(), w.rangeModifier(), w.headshotMultiplier(), w.roundsPerMinute())).toList();
        return new WeaponCatalog("series-test-harmless", harmless);
    }
    private static RoundSetup template(String mapId) throws Exception {
        var map = map(mapId);
        var players = new ArrayList<RoundSetup.PlayerSetup>();
        for (int i = 0; i < 10; i++) players.add(new RoundSetup.PlayerSetup(new PlayerId(i), i < 5 ? Side.T : Side.CT,
                map.cellCenter(new GridPosition(i < 5 ? 2 : WIDTH - 5, 0)), Attributes.AVERAGE, Disposition.NEUTRAL));
        var weapon = new WeaponDefinition("test", "Test", WeaponCategory.RIFLE, List.of(Side.T, Side.CT), 0, 1e-9, 1, 1, 1, 600);
        var weights = AiWeightsLoader.load(Path.of(System.getProperty("cssim.dataDir"), "ai_weights.json"));
        var tactics = new RoundTactics(List.of(), Map.of(Side.CT, new IglProfile(List.of(), 0, 1.0)),
                Optional.empty(), new RoleCatalog("none", Map.of()));
        return new RoundSetup(map, weapon, players, Map.of(), weights, Map.of(), tactics);
    }
    private static FullMatchSetup setup(int poolSize, int bestOf, int regRounds, int otRounds, int maxRounds) throws Exception {
        var pool = new ArrayList<RoundSetup>();
        for (int i = 0; i < poolSize; i++) pool.add(template("placeholder_" + i));
        return new FullMatchSetup(new TeamRoster(A, TEAM_A), new TeamRoster(B, TEAM_B), pool,
                new MatchFormat(bestOf, regRounds, otRounds, maxRounds, 1_000_000));
    }
    private static EconomyRules rules() throws Exception {
        Path data = Path.of(System.getProperty("cssim.dataDir"));
        return EconomyRules.load(data.resolve("match-rules/simulator-mr12-v2.json"), harmlessCatalog());
    }
    private static VetoRules veto() throws Exception {
        return VetoRules.load(Path.of(System.getProperty("cssim.dataDir"), "match-rules/simulator-mr12-v2.json"));
    }
    private static Engine engine(int poolSize, int bestOf, Map<TeamId, List<MapId>> preferences) throws Exception {
        return Engine.series(setup(poolSize, bestOf, 2, 1, 20), rules(), veto(), preferences, 42);
    }

    /** Plays every explicit veto ban/pick by accepting the cached recommendation, so the
     * script runs to completion under the declared preferences without hand-picking maps. */
    private static void runVetoByAcceptingRecommendations(Engine e) {
        assertInstanceOf(MatchStart.class, e.advanceToNextDecisionPoint());
        e.submit(new Acknowledge());
        while (!e.isVetoResolved()) {
            var point = e.advanceToNextDecisionPoint();
            switch (point) {
                case MapVetoStart ignored -> e.submitVetoChoice(new AcceptVetoRecommendation());
                case SideChoiceStart s -> e.submitSideChoice(s.choosingTeam(), Side.CT);
                default -> fail("Unexpected decision point during veto: " + point);
            }
        }
    }

    /** Plays one round, forcing team A to always win via J-06's proven technique: an
     * explicit fixed-zone hold restrains T when A should lose (reliable TIME_EXPIRED),
     * and a forced {@code Mover} walk plus explicit {@code startPlant} forces a win when
     * A should win as T (reliable BOMB_EXPLODED; CT_SPAWN sits far enough away to never
     * interfere) — see {@code RegulationLifecycleEngineTest} for why this, and not
     * unrestrained autonomy or a zone-pull alone, is what's actually deterministic. */
    private static void playRound(Engine e) {
        assertInstanceOf(BuyStart.class, e.advanceToNextDecisionPoint());
        e.submitPurchases(e.roundContext(), Map.of(A, List.of(), B, List.of()));
        assertInstanceOf(RoundStart.class, e.advanceToNextDecisionPoint());
        TeamId currentT = e.roundContext().sides().terrorists();
        boolean aIsT = currentT.equals(A);
        List<PlayerId> tRoster = currentT.equals(A) ? TEAM_A : TEAM_B;
        var hold = new LinkedHashMap<PlayerId, ZoneId>();
        for (var id : tRoster) hold.put(id, new ZoneId("T_SPAWN"));
        e.submit(e.roundContext(), currentT, aIsT ? new GameplanChoice(Map.of()) : new GameplanChoice(hold));
        e.submit(e.roundContext(), e.roundContext().sides().counterTerrorists(), new Acknowledge());
        if (e.roundContext().roundIndex() == 0) {
            assertEquals(0, e.round().pressureContext().tScore());
            assertEquals(0, e.round().pressureContext().ctScore());
            assertEquals(0, e.round().pressureContext().importance());
            assertFalse(e.round().pressureContext().overtime());
        }
        if (aIsT) {
            // Every pool entry shares identical geometry (only the mapId label differs),
            // so any template's map() reconstruction gives the same zone/cell coordinates
            // as whichever pool entry is actually in play.
            var map = map("scratch");
            PlayerId planterId = tRoster.get(0);
            var planter = e.round().players().stream().filter(pl -> pl.id().equals(planterId)).findFirst().orElseThrow();
            var from = map.gridPositionOf(planter.mover().position());
            var to = map.walkableCellsInZone(new ZoneId("A_SITE")).get(0);
            var path = new ArrayList<GridPosition>();
            int step = to.x() >= from.x() ? 1 : -1;
            for (int x = from.x(); x != to.x() + step; x += step) path.add(new GridPosition(x, from.y()));
            planter.mover().followPath(path);
            for (int i = 0; i < path.size() * 4 + 10 && planter.mover().isMoving(); i++) planter.mover().advanceOneTick();
            assertFalse(planter.mover().isMoving(), "Forced walk did not reach the site");
            e.round().startPlant(planterId);
        }
        for (int i = 0; i < 1200 && !e.round().isOver(); i++) e.advanceOneTick();
        assertTrue(e.round().isOver(), "Round did not conclude within the tick budget");
        assertEquals(aIsT ? RoundEndReason.BOMB_EXPLODED : RoundEndReason.TIME_EXPIRED, e.round().outcome().reason());
    }
    /** Plays rounds until the current map concludes (mapWinner decided) or the whole
     * series finishes, whichever the engine reaches first. */
    private static void playCurrentMapToConclusion(Engine e) {
        while (!e.isFinished() && e.mapWinner().isEmpty()) playRound(e);
    }

    @Test void bo1PlaysExactlyOneMapAfterSixBans() throws Exception {
        var preferences = Map.of(A, List.<MapId>of(), B, List.<MapId>of());
        var e = engine(7, 1, preferences);
        runVetoByAcceptingRecommendations(e);
        assertEquals(1, e.seriesMapOrder().size());
        assertEquals(6, e.vetoJournal().size()); // 6 bans, REMAINING is not a committed step
        assertTrue(e.vetoJournal().stream().allMatch(v -> v.action() == VetoAction.A_BAN || v.action() == VetoAction.B_BAN));
        assertEquals(1, e.sideChoiceJournal().size());
        assertEquals(VetoRules.Actor.B, veto().remainingMapSideChooser());
        assertEquals(B, e.sideChoiceJournal().getFirst().team());
        while (!e.isFinished()) playRound(e);
        assertFalse(e.isAborted());
        assertEquals(Optional.of(A), e.seriesWinner());
        assertEquals(1, e.seriesScore().wins(A)); assertEquals(0, e.seriesScore().wins(B));
        assertEquals(1, e.seriesMapWinners().size());
    }

    @Test void bo5KeepsTheRemainingDeciderAfterTheFourthPick() throws Exception {
        var e = engine(7, 5, Map.of(A, List.<MapId>of(), B, List.<MapId>of()));
        runVetoByAcceptingRecommendations(e);
        assertEquals(5, e.seriesMapOrder().size(), "Four picks must retain the remaining fifth map");
        assertEquals(5, e.sideChoiceJournal().size(), "The decider needs its own side choice");
        while (!e.isFinished()) playRound(e);
        assertFalse(e.isAborted());
        assertEquals(Optional.of(A), e.seriesWinner());
        assertEquals(3, e.seriesScore().wins(A));
        assertEquals(3, e.seriesMapWinners().size());
    }

    @Test void bo3StopsAfterTwoMapWinsWithoutPlayingTheThirdSelectedMap() throws Exception {
        var e = engine(7, 3, Map.of(A, List.<MapId>of(), B, List.<MapId>of()));
        runVetoByAcceptingRecommendations(e);
        assertEquals(3, e.seriesMapOrder().size()); // fully resolved by veto...
        assertEquals(2, e.vetoJournal().stream().filter(v -> v.action() == VetoAction.A_PICK || v.action() == VetoAction.B_PICK).count());
        while (!e.isFinished()) playRound(e);
        assertFalse(e.isAborted());
        assertEquals(Optional.of(A), e.seriesWinner());
        assertEquals(2, e.seriesScore().wins(A)); assertEquals(0, e.seriesScore().wins(B));
        assertEquals(2, e.seriesMapWinners().size()); // ...but only 2 of the 3 were actually played
    }

    @Test void freshEconomyAndTendencyOpenEachNewMap() throws Exception {
        var e = engine(7, 3, Map.of(A, List.<MapId>of(), B, List.<MapId>of()));
        runVetoByAcceptingRecommendations(e);
        playCurrentMapToConclusion(e);
        assertFalse(e.isFinished()); // BO3, one map down, not yet decided
        assertNotEquals(800, e.economy().account(p(0)).money()); // map 1 accrued real award/spend history
        advanceIntoMapTwosBuyBarrier(e);
        for (var id : TEAM_A) assertEquals(800, e.economy().account(id).money());
        for (var id : TEAM_B) assertEquals(800, e.economy().account(id).money());
        assertEquals(0, e.observedTendencies().get(A).opportunities());
        assertEquals(0, e.observedTendencies().get(B).opportunities());
        assertEquals(-1, e.observedTendencies().get(A).lastUpdatedRound());
    }
    private static void advanceIntoMapTwosBuyBarrier(Engine e) {
        assertInstanceOf(BuyStart.class, e.advanceToNextDecisionPoint());
    }

    @Test void explicitOverrideIsJournaledSeparatelyFromAnAcceptedRecommendation() throws Exception {
        var e = engine(7, 1, Map.of(A, List.<MapId>of(), B, List.<MapId>of()));
        assertInstanceOf(MatchStart.class, e.advanceToNextDecisionPoint());
        e.submit(new Acknowledge());
        var first = (MapVetoStart) e.advanceToNextDecisionPoint();
        var explicitChoice = first.remainingPool().get(first.remainingPool().size() - 1); // deliberately not the recommendation
        e.submitVetoChoice(new ExplicitMapChoice(explicitChoice));
        assertEquals(AcceptedPurchases.Origin.OVERRIDE, e.vetoJournal().getFirst().origin());
        assertEquals(explicitChoice, e.vetoJournal().getFirst().map());
        var second = (MapVetoStart) e.advanceToNextDecisionPoint();
        e.submitVetoChoice(new AcceptVetoRecommendation());
        assertEquals(AcceptedPurchases.Origin.RECOMMENDED, e.vetoJournal().get(1).origin());
    }

    @Test void seriesRejectsAPoolSmallerThanVetoPoolSize() throws Exception {
        var setup = setup(6, 1, 2, 1, 20); // veto.poolSize() is 7
        assertThrows(IllegalArgumentException.class, () -> Engine.series(setup, rules(), veto(), Map.of(), 42));
    }
}
