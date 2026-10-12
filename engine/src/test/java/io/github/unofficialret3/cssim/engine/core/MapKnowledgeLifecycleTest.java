package io.github.unofficialret3.cssim.engine.core;

import io.github.unofficialret3.cssim.engine.combat.WeaponCatalogLoader;
import io.github.unofficialret3.cssim.engine.combat.WeaponCatalog;
import io.github.unofficialret3.cssim.engine.combat.WeaponDefinition;
import io.github.unofficialret3.cssim.engine.economy.EconomyRules;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import io.github.unofficialret3.cssim.engine.map.GridPosition;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class MapKnowledgeLifecycleTest {
    private static final TeamId A = new TeamId("alpha"), B = new TeamId("bravo");

    private static FullMatchSetup setup(int maps, int bestOf) {
        var pool = new ArrayList<RoundSetup>();
        for (int i = 0; i < maps; i++) {
            var round = MapKnowledgeTest.setup("knowledge-" + i);
            pool.add(round.withMapKnowledge(MapKnowledgeTest.knowledge(round, i % 2)));
        }
        var ids = pool.getFirst().players().stream().map(RoundSetup.PlayerSetup::id).toList();
        return new FullMatchSetup(new TeamRoster(A, ids.subList(0, 5)), new TeamRoster(B, ids.subList(5, 10)),
                pool, new MatchFormat(bestOf, 2, 1, 30, 100_000));
    }

    private static EconomyRules rules() throws java.io.IOException {
        var data = Path.of(System.getProperty("cssim.dataDir"));
        var catalog = WeaponCatalogLoader.load(data.resolve("weapons.json"));
        var harmless = catalog.weapons().stream().map(w -> new WeaponDefinition(w.id(), w.name(), w.category(),
                w.purchaseSides(), w.price(), 1e-9, w.armorPenetration(), w.rangeModifier(), w.headshotMultiplier(),
                w.roundsPerMinute())).toList();
        return EconomyRules.load(data.resolve("match-rules/simulator-mr12-v2.json"),
                new WeaponCatalog("knowledge-test-harmless", harmless));
    }

    private static void begin(Engine engine, int poolIndex) {
        assertInstanceOf(BuyStart.class, engine.advanceToNextDecisionPoint());
        engine.submitPurchases(engine.roundContext(), Map.of(A, List.of(), B, List.of()));
        assertInstanceOf(RoundStart.class, engine.advanceToNextDecisionPoint());
        var t = engine.roundContext().sides().terrorists();
        var hold = new LinkedHashMap<PlayerId, ZoneId>();
        int first = engine.roundContext().sides().sideOf(A) == Side.T ? 0 : 5;
        for (int i = first; i < first + 5; i++) hold.put(new PlayerId(i), new ZoneId("T_SPAWN"));
        var choice = new GameplanChoice(hold);
        engine.submit(engine.roundContext(), t, choice);
        engine.submit(engine.roundContext(), engine.roundContext().sides().counterTerrorists(), new Acknowledge());
        assertEquals(choice, engine.matchJournal().stream().filter(input -> input.context().equals(engine.roundContext())
                && input.team().equals(t)).findFirst().orElseThrow().decision());
        for (int i = 0; i < 10; i++) assertEquals(poolIndex % 2 == 0 ? MapKnowledgeTest.VALUES.get(i)
                : 100 - MapKnowledgeTest.VALUES.get(i), engine.simulator().mapKnowledgeOf(new PlayerId(i)));
    }

    private static void finish(Engine engine, TeamId winner) {
        boolean tWins = engine.roundContext().sides().sideOf(winner) == Side.T;
        if (tWins) {
            // Reuses J-06's real Mover/plant technique; no fabricated events or outcomes.
            var map = MapKnowledgeTest.setup("scratch").map();
            var planter = engine.round().livingPlayers(Side.T).getFirst();
            var from = map.gridPositionOf(planter.mover().position());
            var to = map.walkableCellsInZone(new ZoneId("A_SITE")).getFirst();
            var path = new ArrayList<GridPosition>();
            for (int x = from.x(); x <= to.x(); x++) path.add(new GridPosition(x, 0));
            planter.mover().followPath(path);
            for (int i = 0; i < path.size() * 4 + 10 && planter.mover().isMoving(); i++) planter.mover().advanceOneTick();
            assertFalse(planter.mover().isMoving());
            engine.round().startPlant(planter.id());
        }
        for (int tick = 0; tick < 1200 && !engine.round().isOver(); tick++) engine.advanceOneTick();
        assertTrue(engine.round().isOver());
        assertEquals(tWins ? RoundEndReason.BOMB_EXPLODED : RoundEndReason.TIME_EXPIRED, engine.round().outcome().reason());
        assertEquals(winner, engine.roundContext().sides().teamOn(engine.round().outcome().winner()));
    }

    @Test void sideSwapOtAndTacticCopiesPreserveKnowledge() throws java.io.IOException {
        var setup = setup(1, 1);
        var engine = Engine.regulationRounds(setup, 0, rules(), 42);
        assertInstanceOf(MatchStart.class, engine.advanceToNextDecisionPoint()); engine.submit(new Acknowledge());
        begin(engine, 0); assertEquals(Side.T, engine.roundContext().sides().sideOf(A)); finish(engine, A);
        begin(engine, 0); assertEquals(1, engine.roundContext().roundIndex()); finish(engine, A);
        begin(engine, 0); assertEquals(Side.CT, engine.roundContext().sides().sideOf(A)); finish(engine, B);
        begin(engine, 0); finish(engine, B); assertTrue(engine.isOvertime());
        begin(engine, 0); assertEquals(Side.CT, engine.roundContext().sides().sideOf(A)); finish(engine, A);
        begin(engine, 0); assertEquals(Side.T, engine.roundContext().sides().sideOf(A)); finish(engine, A);
        assertTrue(engine.isFinished()); assertEquals(A, engine.mapWinner().orElseThrow());
    }

    @Test void mapChangeUsesThatMapsFrozenValues() throws java.io.IOException {
        var setup = setup(7, 3);
        var engine = Engine.series(setup, rules(), VetoRules.load(Path.of(System.getProperty("cssim.dataDir"),
                "match-rules/simulator-mr12-v2.json")), Map.of(), 42);
        assertInstanceOf(MatchStart.class, engine.advanceToNextDecisionPoint()); engine.submit(new Acknowledge());
        while (!engine.isVetoResolved()) {
            switch (engine.advanceToNextDecisionPoint()) {
                case MapVetoStart ignored -> engine.submitVetoChoice(new AcceptVetoRecommendation());
                case SideChoiceStart side -> engine.submitSideChoice(side.choosingTeam(), Side.CT);
                default -> fail("Unexpected veto barrier");
            }
        }
        var firstId = engine.seriesMapOrder().getFirst();
        int first = setup.mapPool().stream().map(r -> r.map().mapId()).toList().indexOf(firstId);
        for (int i = 0; i < 3; i++) { begin(engine, first); finish(engine, A); }
        assertFalse(engine.isFinished());
        var nextId = engine.seriesMapOrder().get(1);
        int next = setup.mapPool().stream().map(r -> r.map().mapId()).toList().indexOf(nextId);
        assertNotEquals(firstId, nextId);
        begin(engine, next);
        assertEquals(0, engine.roundContext().roundIndex());
        assertEquals(next, engine.roundContext().mapIndex());
        assertNotEquals(setup.mapPool().get(first).mapKnowledge(), setup.mapPool().get(next).mapKnowledge());
        assertNotEquals(setup.mapPool().get(first).mapKnowledge().value(new PlayerId(8)),
                setup.mapPool().get(next).mapKnowledge().value(new PlayerId(8)));
    }

    @Test void fixedLoadoutTransitionPreservesKnowledge() {
        var engine = Engine.fixedLoadoutRounds(setup(1, 1), 0, 2, 42);
        assertInstanceOf(MatchStart.class, engine.advanceToNextDecisionPoint()); engine.submit(new Acknowledge());
        for (int round = 0; round < 2; round++) {
            assertInstanceOf(RoundStart.class, engine.advanceToNextDecisionPoint());
            var hold = new LinkedHashMap<PlayerId, ZoneId>();
            for (int i = 0; i < 5; i++) hold.put(new PlayerId(i), new ZoneId("T_SPAWN"));
            engine.submit(engine.roundContext(), A, new GameplanChoice(hold));
            engine.submit(engine.roundContext(), B, new Acknowledge());
            for (int i = 0; i < 10; i++) assertEquals(MapKnowledgeTest.VALUES.get(i), engine.simulator().mapKnowledgeOf(new PlayerId(i)));
            finish(engine, A);
        }
        assertTrue(engine.isFinished());
    }
}
