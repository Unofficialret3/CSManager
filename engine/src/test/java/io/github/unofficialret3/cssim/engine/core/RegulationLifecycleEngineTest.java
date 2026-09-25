package io.github.unofficialret3.cssim.engine.core;

import io.github.unofficialret3.cssim.engine.ai.AiWeightsLoader;
import io.github.unofficialret3.cssim.engine.ai.RoleCatalog;
import io.github.unofficialret3.cssim.engine.combat.*;
import io.github.unofficialret3.cssim.engine.economy.*;
import io.github.unofficialret3.cssim.engine.igl.IglProfile;
import io.github.unofficialret3.cssim.engine.map.*;
import io.github.unofficialret3.cssim.engine.tactics.RoundTactics;
import java.nio.file.Path;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** J-06 score truth tables (roadmap J3 &#167;8): regulation early stop, halftime side
 * swap, overtime entry/continuation/resolution and the explicit safety abort, all
 * driven through the production {@link Engine#regulationRounds} — never a fabricated
 * winner. Small format numbers (regulationRoundsPerHalf=2, overtimeRoundsPerHalf=1;
 * win targets 3 and 2) exercise the exact same state-machine code paths as the real
 * MR12 numbers with far fewer scripted rounds.
 *
 * <p>Each round's winner is controlled deterministically, not left to chance — verified
 * empirically across several seeds, not just the one committed here, since autonomous
 * scoring is genuinely probabilistic and an earlier draft of this fixture turned out to
 * depend on a lucky seed. A "CT should win" round restrains the current T roster to
 * {@code T_SPAWN} with an explicit fixed-zone {@link GameplanChoice}, which reliably
 * produces {@code TIME_EXPIRED}. A "T should win" round forces its chosen planter's
 * arrival at {@code A_SITE} directly through the real {@code Mover} path-following
 * arithmetic (the same deterministic math a driver would run, just not gated behind a
 * fresh per-tick decision that can stall for hundreds of ticks on other considerations),
 * then calls {@code startPlant} explicitly and lets the harmless-combat round run to
 * {@code BOMB_EXPLODED} — CT_SPAWN sits far enough away that CT is physically unable to
 * interfere. This lets a "team A always wins" (or any scripted pattern) be authored
 * purely from which side A currently holds, independent of the engine's own side-swap
 * bookkeeping under test.
 */
class RegulationLifecycleEngineTest {
    private static final TeamId A = new TeamId("alpha"), B = new TeamId("bravo");
    private static final List<PlayerId> TEAM_A = List.of(p(0), p(1), p(2), p(3), p(4));
    private static final List<PlayerId> TEAM_B = List.of(p(5), p(6), p(7), p(8), p(9));
    private static PlayerId p(int id) { return new PlayerId(id); }

    /** T_SPAWN and A_SITE sit adjacent near one end so the planter's forced walk (see
     * {@link #playRound}) is short; CT_SPAWN sits far across a wide MID buffer so CT is
     * physically unreachable within any round's bomb fuse — the site is decided purely
     * by which side is restrained, never by an autonomous CT foot race. */
    private static final int WIDTH = 400;
    private static GridMap map() {
        // A small, never-visited B_SITE is kept only because StandardRound.assemble's
        // hardcoded bomb-site list scores both sites unconditionally (TacticalAi's
        // DistanceConfidenceConsideration throws if either site has zero walkable cells).
        String zones = "T".repeat(10) + "A".repeat(10) + "B".repeat(10) + "M".repeat(WIDTH - 40) + "O".repeat(10);
        String cells = ".".repeat(WIDTH);
        return GridMapLoader.load("""
                {"mapId":"regulation","cellSize":32,"width":%d,"height":1,
                "legend":{".":{"walkable":true,"blocksSight":false}},
                "cells":["%s"],
                "zoneLegend":{"T":"T_SPAWN","M":"MID","A":"A_SITE","B":"B_SITE","O":"CT_SPAWN"},
                "zones":["%s"]}
                """.formatted(WIDTH, cells, zones));
    }
    /** Every catalog weapon with damage reduced to negligible — the economy's own
     * per-player default-pistol loadout (not {@link RoundSetup#weapon()}, which economy
     * mode ignores) is what players actually fight with, so this must feed
     * {@link #rules()}, not just the round's legacy shared-weapon field. */
    private static WeaponCatalog harmlessCatalog() throws Exception {
        var catalog = WeaponCatalogLoader.load(Path.of(System.getProperty("cssim.dataDir"), "weapons.json"));
        var harmless = catalog.weapons().stream().map(w -> new WeaponDefinition(w.id(), w.name(), w.category(), w.purchaseSides(),
                w.price(), 1e-9, w.armorPenetration(), w.rangeModifier(), w.headshotMultiplier(), w.roundsPerMinute())).toList();
        return new WeaponCatalog("regulation-test-harmless", harmless);
    }
    private static FullMatchSetup setup(int regRounds, int otRounds, int maxRounds) throws Exception {
        var map = map();
        var players = new ArrayList<RoundSetup.PlayerSetup>();
        for (int i = 0; i < 10; i++) players.add(new RoundSetup.PlayerSetup(new PlayerId(i), i < 5 ? Side.T : Side.CT,
                map.cellCenter(new GridPosition(i < 5 ? 2 : WIDTH - 5, 0)), Attributes.AVERAGE, Disposition.NEUTRAL));
        var weapon = new WeaponDefinition("test", "Test", WeaponCategory.RIFLE, List.of(Side.T, Side.CT), 0, 1e-9, 1, 1, 1, 600);
        var weights = AiWeightsLoader.load(Path.of(System.getProperty("cssim.dataDir"), "ai_weights.json"));
        // A CT profile (no CT plan, so no IGL designation is required) is only present so
        // Engine's tendency update — gated on roundSetup.tactics().profiles().get(Side.CT)
        // existing — actually runs; adaptability 1.0 keeps the assertions simple to read.
        var tactics = new RoundTactics(List.of(), Map.of(Side.CT, new IglProfile(List.of(), 0, 1.0)),
                Optional.empty(), new RoleCatalog("none", Map.of()));
        var round = new RoundSetup(map, weapon, players, Map.of(), weights, Map.of(), tactics);
        return new FullMatchSetup(new TeamRoster(A, TEAM_A), new TeamRoster(B, TEAM_B),
                List.of(round), new MatchFormat(1, regRounds, otRounds, maxRounds, 1_000_000));
    }
    private static EconomyRules rules() throws Exception {
        Path data = Path.of(System.getProperty("cssim.dataDir"));
        return EconomyRules.load(data.resolve("match-rules/simulator-mr12-v2.json"), harmlessCatalog());
    }
    private static Engine engine(int regRounds, int otRounds, int maxRounds) throws Exception {
        return Engine.regulationRounds(setup(regRounds, otRounds, maxRounds), 0, rules(), 42);
    }

    /** Plays exactly one round, scripting whether persistent team A wins it, independent
     * of which side A currently holds.
     * @return the side team A actually held this round — {@link Engine#roundContext()}
     *         only reflects the round just finished until the next barrier is reached,
     *         so a caller checking "did the swap happen on schedule" must use this
     *         return value, read fresh at the top of this round, not a post-hoc query. */
    private static Side playRound(Engine e, boolean first, boolean teamAWins) {
        if (first) { assertInstanceOf(MatchStart.class, e.advanceToNextDecisionPoint()); e.submit(new Acknowledge()); }
        assertInstanceOf(BuyStart.class, e.advanceToNextDecisionPoint());
        e.submitPurchases(e.roundContext(), Map.of(A, List.of(), B, List.of()));
        assertInstanceOf(RoundStart.class, e.advanceToNextDecisionPoint());
        TeamId currentT = e.roundContext().sides().terrorists();
        Side aSide = e.roundContext().sides().sideOf(A);
        boolean aIsT = currentT.equals(A);
        boolean tShouldWin = teamAWins == aIsT;
        List<PlayerId> tRoster = currentT.equals(A) ? TEAM_A : TEAM_B;
        TeamId currentCt = e.roundContext().sides().counterTerrorists();
        // Restrain T at T_SPAWN for a "CT should win" round (proven reliable: a zone-pull
        // GameplanChoice, unlike unassigned autonomy, produces TIME_EXPIRED every time).
        var hold = new LinkedHashMap<PlayerId, ZoneId>();
        for (var id : tRoster) hold.put(id, new ZoneId("T_SPAWN"));
        e.submit(e.roundContext(), currentT, tShouldWin ? new GameplanChoice(Map.of()) : new GameplanChoice(hold));
        e.submit(e.roundContext(), currentCt, new Acknowledge());
        if (tShouldWin) {
            // Autonomous "walk to objective" scoring is only a probabilistic bias, not a
            // committed path (confirmed empirically: progress toward an assigned zone can
            // stall for hundreds of ticks while other considerations keep winning the
            // per-tick action choice) — so the planter's own arrival is forced directly
            // through the real Mover path-following math, independent of the round's own
            // tick-by-tick AI decisions, before handing control back to the simulator for
            // the plant and fuse. No RNG is consumed and no engine tick advances while
            // forcing this walk: it is exactly the same deterministic arithmetic the driver
            // would run, just not gated behind a fresh decision every tick.
            var map = map();
            PlayerId planterId = tRoster.get(0);
            var planter = e.round().players().stream().filter(p -> p.id().equals(planterId)).findFirst().orElseThrow();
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
        assertEquals(tShouldWin ? RoundEndReason.BOMB_EXPLODED : RoundEndReason.TIME_EXPIRED, e.round().outcome().reason());
        return aSide;
    }

    @Test void regulationEndsEarlyOnceATeamClinchesAndScoreSurvivesTheHalftimeSwap() throws Exception {
        var e = engine(2, 1, 20);
        assertEquals(Side.T, playRound(e, true, true));   // round0: A=T, A wins (2 needed to clinch not yet met)
        assertFalse(e.isFinished());
        assertEquals(Side.T, playRound(e, false, true));  // round1: A=T, A wins -> A=2, halftime triggers (2<3)
        assertFalse(e.isFinished());
        assertEquals(2, e.mapScore().wins(A)); assertEquals(0, e.mapScore().wins(B));
        assertEquals(Side.CT, playRound(e, false, true));  // round2: halftime swapped A onto CT; A wins via timeout -> A=3, clinches early
        assertTrue(e.isFinished()); assertFalse(e.isAborted());
        assertEquals(Optional.of(A), e.mapWinner());
        assertEquals(3, e.mapScore().wins(A)); assertEquals(0, e.mapScore().wins(B));
        assertFalse(e.isOvertime());
    }

    @Test void regulationTieEntersOvertimeAndSideConditionedTendencyNeverCrossesTeams() throws Exception {
        var e = engine(2, 1, 20);
        assertEquals(Side.T, playRound(e, true, true));   // round0: A=T, A wins
        assertEquals(1, e.observedTendencies().get(A).opportunities());
        assertEquals(0, e.observedTendencies().get(B).opportunities());
        assertEquals(Side.T, playRound(e, false, true));  // round1: A=T, A wins -> A=2; halftime swap scheduled (A->CT, B->T)
        assertEquals(2, e.observedTendencies().get(A).opportunities());
        assertEquals(0, e.observedTendencies().get(B).opportunities());
        assertEquals(Side.CT, playRound(e, false, false)); // round2: halftime swap confirmed (A=CT); B=T, B wins -> B=1
        assertEquals(new RoundPressureContext(0,2,0,2,3,false), e.round().pressureContext());
        assertEquals(2, e.observedTendencies().get(A).opportunities()); // A's memory untouched by B's plants
        assertEquals(1, e.observedTendencies().get(B).opportunities());
        assertEquals(Side.CT, playRound(e, false, false)); // round3: A=CT still, B=T, B wins -> B=2, tied 2-2, target(3) unmet -> OVERTIME (no swap)
        assertEquals(2, e.observedTendencies().get(A).opportunities());
        assertEquals(2, e.observedTendencies().get(B).opportunities());
        assertTrue(e.isOvertime());
        assertEquals(2, e.mapScore().wins(A)); assertEquals(2, e.mapScore().wins(B));
        assertEquals(Side.CT, playRound(e, false, true));  // OT block0 half0: RETAIN_REGULATION_SECOND_HALF confirmed (A=CT); A wins via timeout -> block A=1
        assertFalse(e.isFinished());
        assertEquals(new RoundPressureContext(2,2,0,0,2,true), e.round().pressureContext());
        assertEquals(Side.T, playRound(e, false, true));  // OT block0 half1: OT half boundary swap confirmed (A=T); A wins -> block A=2, clinches OT
        assertTrue(e.isFinished()); assertFalse(e.isAborted());
        assertEquals(Optional.of(A), e.mapWinner());
        assertEquals(4, e.mapScore().wins(A)); assertEquals(2, e.mapScore().wins(B));
        assertEquals(0, e.overtimeBlockIndex());
    }

    @Test void tiedOvertimeBlockStartsAFreshBlockWithoutAnExtraSideSwap() throws Exception {
        var e = engine(2, 1, 20);
        playRound(e, true, true);   // round0: A=T wins
        playRound(e, false, true);  // round1: A=T wins -> A=2, halftime swap scheduled
        playRound(e, false, false); // round2: A=CT,B=T; B wins -> B=1
        assertEquals(Side.CT, playRound(e, false, false)); // round3: A=CT,B=T; B wins -> B=2, tied 2-2 -> OVERTIME, A=CT,B=T retained
        assertEquals(2, e.mapScore().wins(A)); assertEquals(2, e.mapScore().wins(B));
        assertEquals(Side.CT, playRound(e, false, false)); // OT block0 half0: A=CT,B=T retained; B wins (explosion) -> block B=1
        assertEquals(Side.T, playRound(e, false, true));  // OT block0 half1: half boundary swap confirmed (A=T); A wins (explosion) -> block A=1, tied 1-1 -> NEW BLOCK
        assertFalse(e.isFinished());
        assertEquals(1, e.overtimeBlockIndex());
        assertEquals(Side.T, playRound(e, false, true));  // OT block1 half0: RETAIN_PREVIOUS_BLOCK_SECOND_HALF confirmed (A=T, no extra swap); A wins -> block1 A=1
        assertEquals(new RoundPressureContext(3,3,0,0,2,true), e.round().pressureContext());
        assertEquals(Side.CT, playRound(e, false, true));  // OT block1 half1: half boundary swap confirmed (A=CT); A wins via timeout -> block1 A=2, clinches
        assertTrue(e.isFinished()); assertFalse(e.isAborted());
        assertEquals(Optional.of(A), e.mapWinner());
        assertEquals(5, e.mapScore().wins(A)); assertEquals(3, e.mapScore().wins(B));
        assertEquals(1, e.overtimeBlockIndex());
    }

    @Test void perpetuallyTiedOvertimeAbortsExplicitlyInsteadOfFabricatingAWinner() throws Exception {
        var e = engine(2, 1, 8); // exactly one regulation cycle (4) plus one full OT block (4) before the cap
        playRound(e, true, false);   // round0: A=T,B=CT; CT(B) wins -> B=1
        playRound(e, false, false);  // round1: A=T,B=CT; CT(B) wins -> B=2, halftime swap scheduled
        assertEquals(Side.CT, playRound(e, false, true));   // round2: swap confirmed (A=CT); CT(A) wins -> A=1
        assertFalse(e.isFinished());
        assertEquals(Side.CT, playRound(e, false, true));   // round3: A=CT still; CT(A) wins -> A=2, tied 2-2 -> OVERTIME, sides retained (A=CT,B=T)
        assertEquals(2, e.mapScore().wins(A)); assertEquals(2, e.mapScore().wins(B));
        assertTrue(e.isOvertime());
        assertEquals(Side.CT, playRound(e, false, true));   // OT block0 half0: A=CT retained; A wins via timeout -> block A=1
        assertEquals(Side.T, playRound(e, false, false));  // OT block0 half1: half boundary swap confirmed (A=T); CT(B) wins -> block B=1, tied 1-1 -> NEW BLOCK
        assertFalse(e.isFinished());
        assertEquals(1, e.overtimeBlockIndex());
        assertEquals(Side.T, playRound(e, false, false));  // OT block1 half0: no extra swap at block boundary (A=T); CT(B) wins -> block B=1
        assertEquals(Side.CT, playRound(e, false, true));   // OT block1 half1: half boundary swap confirmed (A=CT); A wins via timeout -> block A=1, tied 1-1 -> would start block2, but the cap is hit
        assertTrue(e.isFinished());
        assertTrue(e.isAborted());
        assertEquals(Optional.empty(), e.mapWinner());
    }
}
