package io.github.unofficialret3.cssim.engine.replay;

import io.github.unofficialret3.cssim.engine.ai.AiWeightsLoader;
import io.github.unofficialret3.cssim.engine.ai.RoleCatalog;
import io.github.unofficialret3.cssim.engine.combat.*;
import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.economy.*;
import io.github.unofficialret3.cssim.engine.igl.IglProfile;
import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.GridMapLoader;
import io.github.unofficialret3.cssim.engine.map.GridPosition;
import io.github.unofficialret3.cssim.engine.map.MapId;
import io.github.unofficialret3.cssim.engine.tactics.RoundTactics;
import java.nio.file.Path;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** J-08 full-series replay (roadmap J5 &#167;10.2): a genuine second engine, driven purely
 * from the serialized journals against content-verified rules/catalogs, reproduces the
 * exact same canonical event hash as the original run — and rejects tampered content or
 * mismatched supplied rules before ever driving a round. Reuses J-07's proven
 * deterministic round-control fixture ({@code SeriesEngineTest}) since replay itself
 * doesn't care how a round's winner was produced, only that the journal faithfully
 * reproduces it.
 */
class FullMatchReplayTest {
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
        return new WeaponCatalog("replay-test-harmless", harmless);
    }
    private static RoleCatalog roles() { return new RoleCatalog("none", Map.of()); }
    private static RoundSetup template(String mapId) throws Exception {
        var map = map(mapId);
        var players = new ArrayList<RoundSetup.PlayerSetup>();
        for (int i = 0; i < 10; i++) players.add(new RoundSetup.PlayerSetup(new PlayerId(i), i < 5 ? Side.T : Side.CT,
                map.cellCenter(new GridPosition(i < 5 ? 2 : WIDTH - 5, 0)), new Attributes(50,50,50,50,50,50,50,50,50,i < 5 ? 20 : 80), Disposition.NEUTRAL));
        var weapon = new WeaponDefinition("test", "Test", WeaponCategory.RIFLE, List.of(Side.T, Side.CT), 0, 1e-9, 1, 1, 1, 600);
        var weights = AiWeightsLoader.load(Path.of(System.getProperty("cssim.dataDir"), "ai_weights.json"));
        var tactics = new RoundTactics(List.of(), Map.of(Side.CT, new IglProfile(List.of(), 0, 1.0)), Optional.empty(), roles());
        return new RoundSetup(map, weapon, players, Map.of(), weights, Map.of(), tactics);
    }
    private static FullMatchSetup setup(int poolSize, int bestOf) throws Exception {
        var pool = new ArrayList<RoundSetup>();
        for (int i = 0; i < poolSize; i++) pool.add(template("placeholder_" + i));
        return new FullMatchSetup(new TeamRoster(A, TEAM_A), new TeamRoster(B, TEAM_B), pool,
                new MatchFormat(bestOf, 2, 1, 20, 1_000_000));
    }
    private static Map<MapId, RoundSetup> availableContent(FullMatchSetup setup) {
        var result = new LinkedHashMap<MapId, RoundSetup>();
        for (var round : setup.mapPool()) result.put(round.map().mapId(), round);
        return result;
    }
    private static EconomyRules rules() throws Exception {
        Path data = Path.of(System.getProperty("cssim.dataDir"));
        return EconomyRules.load(data.resolve("match-rules/simulator-mr12-v2.json"), harmlessCatalog());
    }
    private static VetoRules veto() throws Exception {
        return VetoRules.load(Path.of(System.getProperty("cssim.dataDir"), "match-rules/simulator-mr12-v2.json"));
    }
    private static io.github.unofficialret3.cssim.engine.ai.AiWeights weights() throws Exception {
        return AiWeightsLoader.load(Path.of(System.getProperty("cssim.dataDir"), "ai_weights.json"));
    }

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
    /** J-06/J-07's proven deterministic round-control technique; see
     * {@code RegulationLifecycleEngineTest} for why this, not unrestrained autonomy or
     * a zone-pull alone, is actually reliable across seeds. */
    /** Plain {@link Acknowledge} on both sides, ticked to natural conclusion — no
     * forced movement, no manual {@code startPlant}. Replay verification needs the
     * round's outcome to come <em>only</em> from the seed and the journaled decisions;
     * J-06/J-07's proven "force a specific winner" technique manipulates a player's
     * {@code Mover} directly, outside the decision/journal protocol entirely, so a
     * faithful replay of the journal alone could never reproduce it — using it here
     * would make this test fail for the wrong reason. Which side wins is irrelevant to
     * what this test checks; only that both runs reach the identical outcome. */
    private static void playRound(Engine e) {
        assertInstanceOf(BuyStart.class, e.advanceToNextDecisionPoint());
        e.submitPurchases(e.roundContext(), Map.of(A, List.of(), B, List.of()));
        assertInstanceOf(RoundStart.class, e.advanceToNextDecisionPoint());
        e.submit(e.roundContext(), A, new Acknowledge());
        e.submit(e.roundContext(), B, new Acknowledge());
        while (!e.round().isOver()) e.advanceOneTick();
    }

    /** Whatever the match's real outcome is — decisive or an explicit safety abort —
     * is irrelevant to what this test checks: only that a completely independent
     * second engine, driven purely from the serialized journals, reproduces it exactly.
     * An abort is itself a legitimate, deterministic outcome replay must reproduce
     * faithfully too, not just a decisive win (J-prework &#167;10.2/&#167;13: "never fabricate
     * a winner", including on replay). */
    @Test void bo3ReplaysToAnIdenticalOutcomeWhicheverOneActuallyHappened() throws Exception {
        var setup = setup(7, 3);
        var rules = rules(); var veto = veto(); var weapons = harmlessCatalog(); var weights = weights();
        var original = Engine.series(setup, rules, veto, Map.of(), 42);
        runVetoByAcceptingRecommendations(original);
        while (!original.isFinished()) playRound(original);

        String json = FullMatchReplay.write(original, setup, 42, rules, veto, weapons, roles(), weights);
        var loaded = FullMatchReplay.read(json, availableContent(setup), rules, veto, weapons, roles(), weights);
        assertFalse(loaded.finalEventHash().isBlank());
        var replayed = FullMatchReplay.replay(loaded, rules, veto);

        assertTrue(replayed.isFinished());
        assertEquals(original.isAborted(), replayed.isAborted());
        assertEquals(original.state().eventStream().contentHash(), replayed.state().eventStream().contentHash());
        assertEquals(original.seriesScore().wins(A), replayed.seriesScore().wins(A));
        assertEquals(original.seriesScore().wins(B), replayed.seriesScore().wins(B));
        assertEquals(original.seriesWinner(), replayed.seriesWinner());
        assertEquals(original.seriesMapWinners(), replayed.seriesMapWinners());
    }

    @Test void tamperedVetoChoiceIsRejectedByTheEnginesOwnValidation() throws Exception {
        var setup = setup(7, 1);
        var rules = rules(); var veto = veto(); var weapons = harmlessCatalog(); var weights = weights();
        var original = Engine.series(setup, rules, veto, Map.of(), 42);
        runVetoByAcceptingRecommendations(original);
        while (!original.isFinished()) playRound(original);

        String json = FullMatchReplay.write(original, setup, 42, rules, veto, weapons, roles(), weights);
        var loaded = FullMatchReplay.read(json, availableContent(setup), rules, veto, weapons, roles(), weights);
        // Tamper at the decoded-record level, not by splicing JSON text (fragile and
        // easy to get subtly wrong): point the second ban at the map the first ban
        // already removed. The ledger has no purchase to reject here (BO1's decisive
        // round always buys nothing in this fixture), so this exercises the veto
        // barrier's own "still in the remaining pool" check instead — the engine's real
        // validation, not a bespoke replay-side one.
        var tamperedVeto = new ArrayList<>(loaded.vetoJournal());
        var firstBan = tamperedVeto.get(0);
        var secondBan = tamperedVeto.get(1);
        tamperedVeto.set(1, new AcceptedVeto(secondBan.stepIndex(), secondBan.team(), secondBan.action(), firstBan.map(), secondBan.origin()));
        var tampered = new FullMatchReplay.LoadedFullMatchReplay(loaded.setup(), loaded.seed(), tamperedVeto,
                loaded.sideChoiceJournal(), loaded.purchaseJournal(), loaded.matchJournal(), loaded.finalEventHash());
        assertThrows(IllegalArgumentException.class, () -> FullMatchReplay.replay(tampered, rules, veto));
    }

    @Test void mismatchedEconomyRulesIsRejectedBeforeAnyEngineStateExists() throws Exception {
        var setup = setup(7, 1);
        var rules = rules(); var veto = veto(); var weapons = harmlessCatalog(); var weights = weights();
        var original = Engine.series(setup, rules, veto, Map.of(), 42);
        runVetoByAcceptingRecommendations(original);
        while (!original.isFinished()) playRound(original);
        String json = FullMatchReplay.write(original, setup, 42, rules, veto, weapons, roles(), weights);

        var data = Path.of(System.getProperty("cssim.dataDir"));
        var differentRules = EconomyRules.load(data.resolve("match-rules/simulator-mr12-v1.json"), harmlessCatalog());
        assertThrows(IllegalArgumentException.class,
                () -> FullMatchReplay.read(json, availableContent(setup), differentRules, veto, weapons, roles(), weights));
    }

    @Test void missingMapContentIsRejected() throws Exception {
        var setup = setup(7, 1);
        var rules = rules(); var veto = veto(); var weapons = harmlessCatalog(); var weights = weights();
        var original = Engine.series(setup, rules, veto, Map.of(), 42);
        runVetoByAcceptingRecommendations(original);
        while (!original.isFinished()) playRound(original);
        String json = FullMatchReplay.write(original, setup, 42, rules, veto, weapons, roles(), weights);

        var incompleteContent = new LinkedHashMap<>(availableContent(setup));
        incompleteContent.remove(new MapId("placeholder_0"));
        assertThrows(IllegalArgumentException.class,
                () -> FullMatchReplay.read(json, incompleteContent, rules, veto, weapons, roles(), weights));
    }
    @Test void rejectsChangedPressurePolicyAndPreJ09Schema() throws Exception {
        var setup = setup(7,1);
        var rules = rules(); var veto = veto(); var weapons = harmlessCatalog(); var weights = weights();
        var original = Engine.series(setup,rules,veto,Map.of(),42);
        runVetoByAcceptingRecommendations(original);
        String json = FullMatchReplay.write(original,setup,42,rules,veto,weapons,roles(),weights);
        for (String changed : List.of(json.replace("J09-pressure-v1", "J09-pressure-tampered"),
                json.replaceFirst("\"schemaVersion\":2", "\"schemaVersion\":1"))) {
            assertNotEquals(json,changed);
            assertThrows(IllegalArgumentException.class,
                    () -> FullMatchReplay.read(changed,availableContent(setup),rules,veto,weapons,roles(),weights));
        }
        var content = new LinkedHashMap<>(availableContent(setup));
        var round = setup.mapPool().get(0);
        var changedPlayers = round.players().stream().map(p -> new RoundSetup.PlayerSetup(p.id(),p.side(),p.spawn(),
                Attributes.AVERAGE,p.disposition(),p.isDesignatedIgl())).toList();
        content.put(round.map().mapId(),new RoundSetup(round.map(),round.weapon(),changedPlayers,
                round.roleAssignments(),round.aiWeights(),round.gameplanZoneObjectives(),round.tactics()));
        assertThrows(IllegalArgumentException.class,
                () -> FullMatchReplay.read(json,content,rules,veto,weapons,roles(),weights));
    }

}
