package io.github.unofficialret3.cssim.engine.core;

import io.github.unofficialret3.cssim.engine.ai.*;
import io.github.unofficialret3.cssim.engine.combat.*;
import io.github.unofficialret3.cssim.engine.economy.*;
import io.github.unofficialret3.cssim.engine.igl.*;
import io.github.unofficialret3.cssim.engine.map.*;
import io.github.unofficialret3.cssim.engine.tactics.*;
import java.nio.file.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** J-05 production-integration evidence: cached recommendations flow through the real
 * {@link Engine#submitBuyDecisions} barrier into actual equipped {@link Player}s, and
 * an explicit override is journaled separately from an accepted recommendation. Mode
 * selection itself (full/force/eco/save/AWPer/gift/capacity) is exercised directly
 * against the production {@link EconomyLedger} in {@code BuyPlannerTest}. */
class BuyPlannerEngineTest {
    private static final TeamId A = new TeamId("alpha"), B = new TeamId("bravo");
    private static PlayerId p(int id) { return new PlayerId(id); }

    private static FullMatchSetup setup(int startMoney) throws Exception {
        var map = GridMapLoader.load("""
                {"mapId":"repeated","cellSize":32,"width":14,"height":1,
                "legend":{".":{"walkable":true,"blocksSight":false},"#":{"walkable":false,"blocksSight":true}},
                "cells":["............#."],
                "zoneLegend":{"T":"T_SPAWN","M":"MID","A":"A_SITE","B":"B_SITE","#":null,"O":"CT_SPAWN"},
                "zones":["TTTMMMAAABBB#O"]}
                """);
        var players = new ArrayList<RoundSetup.PlayerSetup>();
        for (int i = 0; i < 10; i++) players.add(new RoundSetup.PlayerSetup(new PlayerId(i), i < 5 ? Side.T : Side.CT,
                map.cellCenter(new GridPosition(i < 5 ? 1 : 13, 0)), Attributes.AVERAGE, Disposition.NEUTRAL, i == 5));
        var slots = new ArrayList<GameplanSlot>();
        for (int i = 0; i < 5; i++) slots.add(new GameplanSlot("", new ZoneId("CT_SPAWN"), Optional.empty()));
        var definition = new GameplanDefinition("wait", "1", map.mapId(), Side.CT, "wait", Set.of(TacticArchetype.DEFAULT), slots);
        var plan = new GameplanPlan("wait", "1", map.mapId(), Side.CT, "wait", List.of(
                new GameplanPhase("start", definition, List.of(new PhaseTransition("done", new ElapsedRoundTicksAtLeast(100), TransitionKind.PRE_AGREED))),
                new GameplanPhase("done", definition, List.of())), "start");
        var tactics = new RoundTactics(List.of(plan), Map.of(Side.CT, new IglProfile(List.of(), 0, 0.8)), Optional.empty(), new RoleCatalog("none", Map.of()));
        var weapon = new WeaponDefinition("test", "Test", WeaponCategory.RIFLE, List.of(Side.T, Side.CT), 0, .01, 1, 1, 1, 600);
        var weights = AiWeightsLoader.load(Path.of(System.getProperty("cssim.dataDir"), "ai_weights.json"));
        var round = new RoundSetup(map, weapon, players, Map.of(), weights, Map.of(), tactics);
        return new FullMatchSetup(new TeamRoster(A, players.subList(0, 5).stream().map(RoundSetup.PlayerSetup::id).toList()),
                new TeamRoster(B, players.subList(5, 10).stream().map(RoundSetup.PlayerSetup::id).toList()),
                List.of(round), new MatchFormat(1, 12, 3, 300, 10000));
    }
    private static EconomyRules rules(int startMoney) throws Exception {
        Path data = Path.of(System.getProperty("cssim.dataDir"));
        String json = Files.readString(data.resolve("match-rules/simulator-mr12-v2.json")).replace("\"startMoney\": 800", "\"startMoney\": " + startMoney);
        return EconomyRules.load(json, WeaponCatalogLoader.load(data.resolve("weapons.json")));
    }
    private static BuyPolicy policy() throws Exception {
        return BuyPolicy.load(Path.of(System.getProperty("cssim.dataDir"), "match-rules/buy-policy-v1.json"));
    }
    private static Engine engine(int startMoney) throws Exception {
        return Engine.economyRounds(setup(startMoney), 0, 1, rules(startMoney), 42);
    }
    private static void openBuy(Engine e) {
        assertInstanceOf(MatchStart.class, e.advanceToNextDecisionPoint()); e.submit(new Acknowledge());
        assertInstanceOf(BuyStart.class, e.advanceToNextDecisionPoint());
    }
    private static void startTactics(Engine e) {
        assertInstanceOf(RoundStart.class, e.advanceToNextDecisionPoint());
        e.submit(e.roundContext(), A, new Acknowledge()); e.submit(e.roundContext(), B, new Acknowledge());
    }

    @Test void recommendationsAreCachedOncePerBarrierAndCoverBothTeams() throws Exception {
        var e = engine(9000); openBuy(e);
        var policy = policy();
        var first = e.buyRecommendations(policy);
        var second = e.buyRecommendations(policy);
        assertSame(first, second);
        assertEquals(Set.of(A, B), first.keySet());
        assertEquals(BuyPlanner.Mode.FULL, first.get(A).mode());
        assertEquals(BuyPlanner.Mode.FULL, first.get(B).mode());
    }

    @Test void acceptedRecommendationRealEquipsPlayersWithNoInventedUtility() throws Exception {
        var e = engine(9000); openBuy(e);
        var policy = policy();
        var recommendation = e.buyRecommendations(policy).get(A);
        e.submitBuyDecisions(e.roundContext(), policy, Map.of(A, new AcceptBuyRecommendation(), B, new AcceptBuyRecommendation()));
        startTactics(e);
        var p0 = e.round().players().stream().filter(pl -> pl.id().equals(p(0))).findFirst().orElseThrow();
        String expectedPrimary = recommendation.items().stream()
                .filter(l -> l.purchase().recipient().equals(p(0)) && l.purchase().kind() == Purchase.Kind.WEAPON)
                .map(l -> l.purchase().weaponId()).findFirst().orElseThrow();
        assertEquals(expectedPrimary, p0.loadout().orElseThrow().primary());
        int expectedSmokes = (int) recommendation.items().stream()
                .filter(l -> l.purchase().recipient().equals(p(0)) && l.purchase().kind() == Purchase.Kind.SMOKE).count();
        assertEquals(expectedSmokes, p0.loadout().orElseThrow().smokes());
        for (var team : List.of(A, B)) assertEquals(AcceptedPurchases.Origin.RECOMMENDED,
                e.purchaseJournal().stream().filter(j -> j.team().equals(team)).findFirst().orElseThrow().origin());
    }

    @Test void explicitOverrideIsJournaledSeparatelyFromAnAcceptedRecommendation() throws Exception {
        var e = engine(9000); openBuy(e);
        var policy = policy();
        var explicit = List.of(new Purchase(p(0), p(0), Purchase.Kind.KEVLAR, ""));
        e.submitBuyDecisions(e.roundContext(), policy, Map.of(A, new ExplicitPurchases(explicit), B, new AcceptBuyRecommendation()));
        var journalA = e.purchaseJournal().stream().filter(j -> j.team().equals(A)).findFirst().orElseThrow();
        var journalB = e.purchaseJournal().stream().filter(j -> j.team().equals(B)).findFirst().orElseThrow();
        assertEquals(AcceptedPurchases.Origin.OVERRIDE, journalA.origin());
        assertEquals(explicit, journalA.purchases());
        assertEquals(AcceptedPurchases.Origin.RECOMMENDED, journalB.origin());
        assertFalse(journalB.purchases().isEmpty());
    }
}
