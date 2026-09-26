package io.github.unofficialret3.cssim.engine.core;

import io.github.unofficialret3.cssim.engine.combat.WeaponCategory;
import io.github.unofficialret3.cssim.engine.combat.WeaponDefinition;
import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.GridMapLoader;
import io.github.unofficialret3.cssim.engine.map.GridPosition;
import io.github.unofficialret3.cssim.engine.map.Mover;
import io.github.unofficialret3.cssim.engine.map.SightBlocker;
import io.github.unofficialret3.cssim.engine.map.StaticSightBlocker;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import io.github.unofficialret3.cssim.engine.perception.BeliefState;
import io.github.unofficialret3.cssim.engine.perception.EnemyBelief;
import io.github.unofficialret3.cssim.engine.perception.InfoSource;
import io.github.unofficialret3.cssim.engine.perception.Perception;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RoundSimulatorTest {

    private static GridMap openMap(int width) {
        String json = """
                {
                  "mapId": "test",
                  "cellSize": 32,
                  "width": %d,
                  "height": 1,
                  "legend": { ".": { "walkable": true, "blocksSight": false } },
                  "cells": ["%s"],
                  "zoneLegend": { ".": null },
                  "zones": ["%s"]
                }
                """.formatted(width, ".".repeat(width), ".".repeat(width));
        return GridMapLoader.load(json);
    }

    /** Unlike {@link #openMap}, every cell belongs to one real named zone - needed for
     * belief state to ever match a contact's zone (a zoneless map can only ever produce
     * {@link BeliefState#NO_INFORMATION_EXPECTATION}, see {@code RoundTelemetryTest}). */
    private static GridMap singleZoneMap(int width) {
        String json = """
                {
                  "mapId": "test",
                  "cellSize": 32,
                  "width": %d,
                  "height": 1,
                  "legend": { ".": { "walkable": true, "blocksSight": false } },
                  "cells": ["%s"],
                  "zoneLegend": { ".": "Z" },
                  "zones": ["%s"]
                }
                """.formatted(width, ".".repeat(width), ".".repeat(width));
        return GridMapLoader.load(json);
    }

    private static GridMap wallSeparatedMap() {
        String json = """
                {
                  "mapId": "test",
                  "cellSize": 32,
                  "width": 5,
                  "height": 1,
                  "legend": {
                    ".": { "walkable": true, "blocksSight": false },
                    "#": { "walkable": false, "blocksSight": true }
                  },
                  "cells": ["..#.."],
                  "zoneLegend": { ".": null, "#": null },
                  "zones": ["....."]
                }
                """;
        return GridMapLoader.load(json);
    }

    private static WeaponDefinition weapon() {
        return new WeaponDefinition(
                "test_weapon", "Test Weapon", WeaponCategory.RIFLE, List.of(Side.T, Side.CT), 0,
                30, 0.7, 0.97, 4.0, 600);
    }

    private static Player player(GridMap map, int id, Side side, GridPosition at, Attributes attributes) {
        Mover mover = new Mover(map, map.cellCenter(at), 100.0);
        return new Player(new PlayerId(id), side, mover, attributes);
    }

    private static Player player(
            GridMap map, int id, Side side, GridPosition at, Attributes attributes, boolean isDesignatedIgl) {
        Mover mover = new Mover(map, map.cellCenter(at), 100.0);
        return new Player(new PlayerId(id), side, mover, attributes, Disposition.NEUTRAL, isDesignatedIgl);
    }

    @Test
    void adjacentPlayersFightAndTheRoundEndsByElimination() {
        GridMap map = openMap(10);
        List<SightBlocker> blockers = List.of(new StaticSightBlocker(map));
        Player t = player(map, 1, Side.T, new GridPosition(4, 0), Attributes.AVERAGE);
        Player ct = player(map, 2, Side.CT, new GridPosition(5, 0), Attributes.AVERAGE);
        List<Player> players = List.of(t, ct);

        RoundRules rules = new RoundRules(300, 32, 100, 400, List.of());
        RoundState round = new RoundState(rules, map, players, t.id());
        RoundDriver ai = stationary(players);
        Engine engine = new Engine(new MatchSetup(map.mapId()), 7L);
        RoundSimulator simulator = new RoundSimulator(engine, round, map, blockers, weapon(), ai);

        simulator.runToCompletion();

        assertTrue(round.isOver());
        assertEquals(RoundEndReason.ELIMINATION, round.outcome().reason());
        // exactly one of the two is alive - the round couldn't end by elimination otherwise
        assertTrue(t.alive() != ct.alive());

        List<Event> events = engine.state().eventStream().events();
        assertTrue(events.stream().anyMatch(Kill.class::isInstance), "expected at least one Kill event");
        assertEquals(1, events.stream().filter(RoundEnded.class::isInstance).count());
        // the RoundEnded event must be the very last one emitted
        assertTrue(events.get(events.size() - 1) instanceof RoundEnded);
    }

    @Test
    void aClusterOfTeammatesCanProduceMultipleKillsInOneRound() {
        GridMap map = openMap(10);
        List<SightBlocker> blockers = List.of(new StaticSightBlocker(map));
        Attributes strong = new Attributes(100, 100, 100, 100, 100, 100, 50);
        Attributes weak = new Attributes(0, 0, 0, 0, 0, 0, 50);
        Player t = player(map, 1, Side.T, new GridPosition(4, 0), strong);
        Player ct1 = player(map, 2, Side.CT, new GridPosition(5, 0), weak);
        Player ct2 = player(map, 3, Side.CT, new GridPosition(6, 0), weak);
        List<Player> players = List.of(t, ct1, ct2);

        RoundRules rules = new RoundRules(300, 32, 100, 400, List.of());
        RoundState round = new RoundState(rules, map, players, t.id());
        RoundDriver ai = stationary(players);
        Engine engine = new Engine(new MatchSetup(map.mapId()), 3L);
        RoundSimulator simulator = new RoundSimulator(engine, round, map, blockers, weapon(), ai);

        simulator.runToCompletion();

        assertTrue(round.isOver());
        long kills = engine.state().eventStream().events().stream().filter(Kill.class::isInstance).count();
        assertTrue(kills >= 2, "expected at least 2 kills (original engagement + a trade attempt), got " + kills);
    }

    @Test
    void timeExpiresWhenAWallPreventsAnyContact() {
        GridMap map = wallSeparatedMap();
        List<SightBlocker> blockers = List.of(new StaticSightBlocker(map));
        Player t = player(map, 1, Side.T, new GridPosition(0, 0), Attributes.AVERAGE);
        Player ct = player(map, 2, Side.CT, new GridPosition(4, 0), Attributes.AVERAGE);
        List<Player> players = List.of(t, ct);

        RoundRules rules = new RoundRules(20, 32, 100, 400, List.of());
        RoundState round = new RoundState(rules, map, players, t.id());
        // Both HOLD (index 0 -> GO_A normally, but with a wall between start/site there
        // may be no path at all; either way neither can ever see past the wall).
        PlaceholderAi ai = new PlaceholderAi(map, players, new GridPosition(0, 0), new GridPosition(4, 0));
        Engine engine = new Engine(new MatchSetup(map.mapId()), 11L);
        RoundSimulator simulator = new RoundSimulator(engine, round, map, blockers, weapon(), ai);

        simulator.runToCompletion();

        assertTrue(round.isOver());
        assertEquals(RoundEndReason.TIME_EXPIRED, round.outcome().reason());
        assertTrue(t.alive() && ct.alive(), "neither should have died - they never had contact");
    }

    @Test
    void expectationReflectsRecordedBeliefInsteadOfAFlatPlaceholder() {
        GridMap map = singleZoneMap(10);
        List<SightBlocker> blockers = List.of(new StaticSightBlocker(map));
        Player t = player(map, 1, Side.T, new GridPosition(4, 0), Attributes.AVERAGE);
        Player ct = player(map, 2, Side.CT, new GridPosition(5, 0), Attributes.AVERAGE);
        List<Player> players = List.of(t, ct);

        RoundRules rules = new RoundRules(300, 32, 100, 400, List.of());
        RoundState round = new RoundState(rules, map, players, t.id());
        PlaceholderAi ai = new PlaceholderAi(map, players, new GridPosition(9, 0), new GridPosition(0, 0));
        Engine engine = new Engine(new MatchSetup(map.mapId()), 7L);
        RoundSimulator simulator = new RoundSimulator(engine, round, map, blockers, weapon(), ai);

        double cold = simulator.expectationOfForTest(t, ct);
        assertEquals(BeliefState.NO_INFORMATION_EXPECTATION, cold, 1e-9,
                "a fresh contact with no prior belief should be an ambush, not a coin flip");

        ZoneId ctZone = Perception.zoneOf(map, ct);
        simulator.beliefStateOf(t.id())
                .update(new EnemyBelief(ct.id(), ctZone, 0, Perception.SIGHT_CONFIDENCE, InfoSource.SIGHT));
        double warned = simulator.expectationOfForTest(t, ct);

        assertTrue(warned > cold, "a fresh, zone-matching sighting should raise expectation above the no-information floor");
        assertEquals(1.0, warned, 1e-9, "a full-confidence SIGHT belief should mean full expectation");
    }

    @Test
    void directContactRecordsAMutualSightBelief() {
        GridMap map = singleZoneMap(10);
        List<SightBlocker> blockers = List.of(new StaticSightBlocker(map));
        Player t = player(map, 1, Side.T, new GridPosition(4, 0), Attributes.AVERAGE);
        Player ct = player(map, 2, Side.CT, new GridPosition(5, 0), Attributes.AVERAGE);
        List<Player> players = List.of(t, ct);

        RoundRules rules = new RoundRules(300, 32, 100, 400, List.of());
        RoundState round = new RoundState(rules, map, players, t.id());
        PlaceholderAi ai = new PlaceholderAi(map, players, new GridPosition(9, 0), new GridPosition(0, 0));
        Engine engine = new Engine(new MatchSetup(map.mapId()), 7L);
        RoundSimulator simulator = new RoundSimulator(engine, round, map, blockers, weapon(), ai);

        simulator.advanceOneTick();

        // Observe mutual sight before the later death invalidates the loser's position.
        boolean tKnowsCt = simulator.beliefStateOf(t.id()).beliefAbout(ct.id()).isPresent();
        boolean ctKnowsT = simulator.beliefStateOf(ct.id()).beliefAbout(t.id()).isPresent();
        assertTrue(tKnowsCt && ctKnowsT, "a resolved contact must record a mutual sight belief for both sides");
    }

    /** Final kills clear stale positions immediately, even when there will be no next tick. */
    @Test void eliminationClearsDeadEnemyBeliefsForEveryObserver() {
        GridMap map = singleZoneMap(10);
        Player t = player(map, 1, Side.T, new GridPosition(4, 0), Attributes.AVERAGE);
        Player ct = player(map, 2, Side.CT, new GridPosition(5, 0), Attributes.AVERAGE);
        var players = List.of(t, ct);
        var round = new RoundState(new RoundRules(300, 32, 100, 400, List.of()), map, players, t.id());
        var engine = new Engine(new MatchSetup(map.mapId()), 7);
        var simulator = new RoundSimulator(engine, round, map, List.of(new StaticSightBlocker(map)), weapon(), stationary(players));
        for (Player observer : players) for (Player enemy : players)
            simulator.beliefStateOf(observer.id()).update(new EnemyBelief(enemy.id(), new ZoneId("Z"), 0, 1, InfoSource.SIGHT));
        simulator.runToCompletion();
        assertEquals(RoundEndReason.ELIMINATION, round.outcome().reason());
        Player victim = t.alive() ? ct : t;
        for (Player observer : players) {
            var beliefs = simulator.beliefStateOf(observer.id());
            assertTrue(beliefs.beliefAbout(victim.id()).isEmpty());
            assertEquals(0, beliefs.expectationOf(victim.id(), new ZoneId("Z"), 100, 50));
        }
    }

    /** A report queued before death must not restore its dead subject behind a wall. */
    @Test void queuedSightingCannotRestoreAConfirmedDeadEnemy() {
        GridMap map = wallSeparatedSingleZoneMap();
        var skills = new Attributes(50, 50, 50, 50, 50, 100, 100);
        Player t = player(map, 1, Side.T, new GridPosition(1, 0), skills);
        Player ct = player(map, 2, Side.CT, new GridPosition(2, 0), skills);
        Player recipient = player(map, 3, Side.CT, new GridPosition(5, 0), skills);
        Player survivor = player(map, 4, Side.T, new GridPosition(6, 0), skills);
        var players = List.of(t, ct, recipient, survivor);
        var round = new RoundState(new RoundRules(300, 32, 100, 400, List.of()), map, players, t.id());
        var engine = new Engine(new MatchSetup(map.mapId()), 7);
        var simulator = new RoundSimulator(engine, round, map, List.of(new StaticSightBlocker(map)), weapon(), stationary(players));
        simulator.advanceOneTick(); // Guaranteed sight report: Communication = 100 on both ends.
        assertTrue(simulator.beliefStateOf(ct.id()).beliefAbout(t.id()).isPresent());
        round.reportDeath(t.id());
        for (int i = 0; i < 5; i++) simulator.advanceOneTick();
        assertTrue(simulator.beliefStateOf(recipient.id()).beliefAbout(t.id()).isEmpty());
        assertTrue(simulator.beliefStateOf(ct.id()).beliefAbout(t.id()).isEmpty());
    }

    /** Two open pockets (cells 0-2 and 4-6) separated by one wall cell (3), sharing one zone. */
    private static GridMap wallSeparatedSingleZoneMap() {
        String json = """
                {
                  "mapId": "test",
                  "cellSize": 32,
                  "width": 7,
                  "height": 1,
                  "legend": {
                    ".": { "walkable": true, "blocksSight": false },
                    "#": { "walkable": false, "blocksSight": true }
                  },
                  "cells": ["...#..."],
                  "zoneLegend": { "Z": "ZONE", ".": null },
                  "zones": ["ZZZ.ZZZ"]
                }
                """;
        return GridMapLoader.load(json);
    }

    @Test
    void aSightingIsRelayedByCommsToATeammateWhoNeverSawItDirectly() {
        GridMap map = wallSeparatedSingleZoneMap();
        List<SightBlocker> blockers = List.of(new StaticSightBlocker(map));
        // T is heavily favored so it survives the duel - the round must keep running
        // past the fight for the comms delay (a few ticks) to actually land.
        // Both sides get consistency=100 (minimal own noise) so the stat gap decides
        // the fight reliably - a weak-but-noisy loser could otherwise get lucky and
        // flip who survives, which would end the round before comms can be delivered.
        Attributes strongCombat = new Attributes(100, 100, 100, 100, 100, 100, 50);
        Attributes weakCombatGoodComms = new Attributes(0, 0, 0, 0, 0, 100, 100);
        Attributes goodComms = new Attributes(50, 50, 50, 50, 50, 50, 100);
        Player t = player(map, 1, Side.T, new GridPosition(1, 0), strongCombat);
        Player ct1 = player(map, 2, Side.CT, new GridPosition(2, 0), weakCombatGoodComms);
        // Behind the wall: never gets direct LOS on t, and Trade.isEligible needs LOS
        // too, so it can only ever learn about t via a relayed comms message.
        Player ct2 = player(map, 3, Side.CT, new GridPosition(5, 0), goodComms);
        List<Player> players = List.of(t, ct1, ct2);

        RoundRules rules = new RoundRules(300, 32, 100, 400, List.of());
        RoundState round = new RoundState(rules, map, players, t.id());
        PlaceholderAi ai = new PlaceholderAi(map, players, new GridPosition(6, 0), new GridPosition(0, 0));
        Engine engine = new Engine(new MatchSetup(map.mapId()), 7L);
        RoundSimulator simulator = new RoundSimulator(engine, round, map, blockers, weapon(), ai);

        simulator.runToCompletion();

        var relayed = simulator.beliefStateOf(ct2.id()).beliefAbout(t.id());
        assertTrue(relayed.isPresent(), "ct2 should have learned about t through comms, despite the wall");
        assertEquals(io.github.unofficialret3.cssim.engine.perception.InfoSource.COMM, relayed.get().source());
    }

    @Test
    void aDeadDesignatedIglStillGetsRelayedSightingsDelivered() {
        GridMap map = wallSeparatedSingleZoneMap();
        List<SightBlocker> blockers = List.of(new StaticSightBlocker(map));
        // Same shape as aSightingIsRelayedByCommsToATeammateWhoNeverSawItDirectly, but
        // the teammate behind the wall is already dead - and the designated IGL - before
        // the round even starts, rather than merely lacking direct LOS.
        Attributes strongCombat = new Attributes(100, 100, 100, 100, 100, 100, 50);
        Attributes weakCombatGoodComms = new Attributes(0, 0, 0, 0, 0, 100, 100);
        Attributes goodComms = new Attributes(50, 50, 50, 50, 50, 50, 100);
        Player t = player(map, 1, Side.T, new GridPosition(1, 0), strongCombat);
        Player observer = player(map, 2, Side.CT, new GridPosition(2, 0), weakCombatGoodComms);
        Player deadIgl = player(map, 3, Side.CT, new GridPosition(5, 0), goodComms, true);
        List<Player> players = List.of(t, observer, deadIgl);

        RoundRules rules = new RoundRules(300, 32, 100, 400, List.of());
        RoundState round = new RoundState(rules, map, players, t.id());
        round.reportDeath(deadIgl.id());
        PlaceholderAi ai = new PlaceholderAi(map, players, new GridPosition(6, 0), new GridPosition(0, 0));
        Engine engine = new Engine(new MatchSetup(map.mapId()), 7L);
        RoundSimulator simulator = new RoundSimulator(engine, round, map, blockers, weapon(), ai);

        simulator.runToCompletion();

        var relayed = simulator.beliefStateOf(deadIgl.id()).beliefAbout(t.id());
        assertTrue(relayed.isPresent(), "a dead designated IGL should still receive a relayed sighting");
        assertEquals(InfoSource.COMM, relayed.get().source());
    }

    @Test
    void aDeadNonIglTeammateNeverGetsAnythingDelivered() {
        GridMap map = wallSeparatedSingleZoneMap();
        List<SightBlocker> blockers = List.of(new StaticSightBlocker(map));
        // Identical setup to aDeadDesignatedIglStillGetsRelayedSightingsDelivered except
        // the dead teammate behind the wall is NOT the designated IGL - the regression
        // guard that a merely-dead teammate's behavior stays exactly as before.
        Attributes strongCombat = new Attributes(100, 100, 100, 100, 100, 100, 50);
        Attributes weakCombatGoodComms = new Attributes(0, 0, 0, 0, 0, 100, 100);
        Attributes goodComms = new Attributes(50, 50, 50, 50, 50, 50, 100);
        Player t = player(map, 1, Side.T, new GridPosition(1, 0), strongCombat);
        Player observer = player(map, 2, Side.CT, new GridPosition(2, 0), weakCombatGoodComms);
        Player deadNonIgl = player(map, 3, Side.CT, new GridPosition(5, 0), goodComms, false);
        List<Player> players = List.of(t, observer, deadNonIgl);

        RoundRules rules = new RoundRules(300, 32, 100, 400, List.of());
        RoundState round = new RoundState(rules, map, players, t.id());
        round.reportDeath(deadNonIgl.id());
        PlaceholderAi ai = new PlaceholderAi(map, players, new GridPosition(6, 0), new GridPosition(0, 0));
        Engine engine = new Engine(new MatchSetup(map.mapId()), 7L);
        RoundSimulator simulator = new RoundSimulator(engine, round, map, blockers, weapon(), ai);

        simulator.runToCompletion();

        assertTrue(simulator.beliefStateOf(deadNonIgl.id()).beliefAbout(t.id()).isEmpty(),
                "a dead non-IGL teammate must never receive anything from a relay");
    }

    @Test
    void facingAwayCannotReturnFireOrInventASighting() {
        GridMap map = singleZoneMap(10);
        Player t = player(map, 1, Side.T, new GridPosition(2, 0), Attributes.AVERAGE);
        Player ct = player(map, 2, Side.CT, new GridPosition(5, 0), new Attributes(100, 100, 100, 100, 100, 100, 100));
        var players = List.of(t, ct);
        var round = new RoundState(new RoundRules(30, 32, 100, 400, List.of()), map, players, t.id());
        // Both move east: T sees CT's back, CT cannot see T even with perfect skills.
        var ai = new PlaceholderAi(map, players, new GridPosition(8, 0), new GridPosition(9, 0));
        var engine = new Engine(new MatchSetup(map.mapId()), 7);
        var simulator = new RoundSimulator(engine, round, map, List.of(new StaticSightBlocker(map)), weapon(), ai);
        simulator.advanceOneTick();
        assertTrue(ct.alive(), "contact is not an instant kill");
        assertEquals(InfoSource.SIGHT, simulator.beliefStateOf(t.id()).beliefAbout(ct.id()).orElseThrow().source());
        simulator.runToCompletion();
        assertTrue(t.alive());
        assertTrue(!ct.alive());
        assertEquals(100, t.health());
        assertTrue(simulator.beliefStateOf(t.id()).beliefAbout(ct.id()).isEmpty());
        assertEquals(InfoSource.SOUND, simulator.beliefStateOf(ct.id()).beliefAbout(t.id()).orElseThrow().source());
        assertTrue(engine.state().eventStream().events().stream().filter(Damage.class::isInstance)
                .map(Damage.class::cast).allMatch(d -> d.attacker().equals(t.id())));
    }

    @Test
    void lookingAwayDoesNotQualifyForATrade() {
        GridMap map = singleZoneMap(10);
        Player t = player(map, 1, Side.T, new GridPosition(2, 0), Attributes.AVERAGE);
        Player victim = player(map, 2, Side.CT, new GridPosition(5, 0), Attributes.AVERAGE);
        Player trader = player(map, 3, Side.CT, new GridPosition(6, 0), Attributes.AVERAGE);
        var players = List.of(t, victim, trader);
        var round = new RoundState(new RoundRules(30, 32, 100, 400, List.of()), map, players, t.id());
        RoundDriver ai = new RoundDriver() {
            /** Hold all players still to keep the tested sight direction unchanged. */
            @Override public void advanceOneTick(RoundState state) { }
            /** Every player looks east, so the CTs never see T to their west. */
            @Override public double facingDegrees(PlayerId id) { return 0; }
        };
        var engine = new Engine(new MatchSetup(map.mapId()), 7);
        var simulator = new RoundSimulator(engine, round, map, List.of(new StaticSightBlocker(map)), weapon(), ai);
        simulator.runToCompletion();
        // T can shoot both backs in normal contacts; neither CT can initiate a trade.
        assertTrue(engine.state().eventStream().events().stream().filter(Kill.class::isInstance)
                .map(Kill.class::cast).noneMatch(Kill::wasTrade));
        assertEquals(100, t.health());
    }

    @Test
    void queuedCalloutDoesNotReachARecipientWhoDiedDuringTheDelay() {
        GridMap map = wallSeparatedSingleZoneMap();
        var strong = new Attributes(100, 100, 100, 100, 100, 100, 100);
        var weak = new Attributes(0, 0, 0, 0, 0, 100, 100);
        Player t = player(map, 1, Side.T, new GridPosition(1, 0), strong);
        Player ct1 = player(map, 2, Side.CT, new GridPosition(2, 0), weak);
        Player recipient = player(map, 3, Side.CT, new GridPosition(5, 0), strong);
        Player survivor = player(map, 4, Side.CT, new GridPosition(6, 0), strong);
        var players = List.of(t, ct1, recipient, survivor);
        var round = new RoundState(new RoundRules(30, 32, 100, 400, List.of()), map, players, t.id());
        var ai = new PlaceholderAi(map, players, new GridPosition(6, 0), new GridPosition(0, 0));
        var engine = new Engine(new MatchSetup(map.mapId()), 7);
        var simulator = new RoundSimulator(engine, round, map, List.of(new StaticSightBlocker(map)), weapon(), ai);
        simulator.advanceOneTick();
        var before = simulator.beliefStateOf(recipient.id()).beliefAbout(t.id());
        round.reportDeath(recipient.id());
        var deathPosition = recipient.mover().position();
        for (int i = 0; i < 5; i++) simulator.advanceOneTick();
        assertEquals(before, simulator.beliefStateOf(recipient.id()).beliefAbout(t.id()));
        assertEquals(deathPosition, recipient.mover().position());
        assertEquals(InfoSource.COMM, simulator.beliefStateOf(survivor.id()).beliefAbout(t.id()).orElseThrow().source());
    }

    @Test
    void immobilizedPlanterCannotFireAndDisengagesFromAnActiveTarget() {
        GridMap map = singleZoneMap(10);
        List<SightBlocker> blockers = List.of(new StaticSightBlocker(map));
        Player planter = player(map, 1, Side.T, new GridPosition(4, 0), Attributes.AVERAGE);
        Player ct = player(map, 2, Side.CT, new GridPosition(5, 0), Attributes.AVERAGE);
        List<Player> players = List.of(planter, ct);

        RoundRules rules = new RoundRules(300, 3, 100, 400, List.of(new ZoneId("Z")));
        RoundState round = new RoundState(rules, map, players, planter.id());
        RoundDriver ai = stationary(players);
        Engine engine = new Engine(new MatchSetup(map.mapId()), 5L);
        RoundSimulator simulator = new RoundSimulator(engine, round, map, blockers, weapon(), ai);

        simulator.advanceOneTick();
        assertEquals(ct.id(), simulator.combatStatusOf(planter.id()).target(), "sanity: mutual sight before planting");

        round.startPlant(planter.id());
        assertTrue(round.isImmobilized(planter.id()));

        while (round.bomb().state() instanceof Planting) {
            simulator.advanceOneTick();
            assertEquals(CombatStatus.Phase.IDLE, simulator.combatStatusOf(planter.id()).phase(),
                    "stays disengaged for the whole plant, even though the enemy is still right there");
        }

        assertTrue(round.bomb().state() instanceof Planted);
        assertFalse(round.isImmobilized(planter.id()), "free to act again immediately once planted");
    }

    /** Holds combat fixtures in contact long enough for their real firing timelines. */
    private static RoundDriver stationary(List<Player> players) {
        return new RoundDriver() {
            /** Stationary fixture has no movement decisions. */
            @Override public void advanceOneTick(RoundState round) { }
            /** Opposing fixtures look toward each other. */
            @Override public double facingDegrees(PlayerId id) {
                return players.stream().filter(p -> p.id().equals(id)).findFirst().orElseThrow().side() == Side.T ? 0 : 180;
            }
        };
    }

}
