package io.github.unofficialret3.cssim.engine.core;

import io.github.unofficialret3.cssim.engine.combat.WeaponCategory;
import io.github.unofficialret3.cssim.engine.combat.WeaponDefinition;
import io.github.unofficialret3.cssim.engine.map.*;
import io.github.unofficialret3.cssim.engine.utility.MolotovFire;
import io.github.unofficialret3.cssim.engine.utility.SmokeCloud;
import org.junit.jupiter.api.Test;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

/** Behavior tests for the F1 knowledge-based facing decorator. */
class KnowledgeBasedFacingTest {
    private static final Attributes STEADY = new Attributes(50, 50, 50, 50, 50, 100, 50);

    /** Test-controlled movement stub: players never move, so every bearing computed in
     *  these tests is against a fixed position; reports a caller-supplied fallback facing
     *  per player, defaulting to 0. */
    private static final class Stationary implements RoundDriver {
        private final Map<PlayerId, Double> fallback = new LinkedHashMap<>();
        @Override public void advanceOneTick(RoundState round) { }
        @Override public double facingDegrees(PlayerId id) { return fallback.getOrDefault(id, 0.0); }
    }

    private static final class Fixture {
        private final GridMap map;
        private final List<Player> players = new ArrayList<>();
        private final Stationary movement = new Stationary();
        private KnowledgeBasedFacing facingAi;
        private Engine engine;
        private RoundState round;
        private RoundSimulator sim;

        Fixture(GridMap map) { this.map = map; }

        private Player add(int id, Side side, int x, int y) {
            var p = new Player(new PlayerId(id), side, new Mover(map, map.cellCenter(new GridPosition(x, y)), 0), STEADY);
            players.add(p);
            return p;
        }

        private void start(double damage, long seed) {
            var weapon = new WeaponDefinition("test", "Test", WeaponCategory.RIFLE, List.of(Side.T, Side.CT), 0, damage, 1, 1, 1, 600);
            facingAi = new KnowledgeBasedFacing(movement, map, players);
            engine = new Engine(new MatchSetup(map.mapId()), seed);
            round = new RoundState(new RoundRules(300, 32, 100, 400, List.of()), map, players,
                    players.stream().filter(p -> p.side() == Side.T).findFirst().orElseThrow().id());
            sim = new RoundSimulator(engine, round, map, List.of(new StaticSightBlocker(map)), weapon, facingAi);
            facingAi.attachSimulator(sim);
        }

        private void ticks(int count) { for (int i = 0; i < count; i++) sim.advanceOneTick(); }
        private double facing(Player p) { return facingAi.facingDegrees(p.id()); }
        private List<CombatActivity> firedBy(Player p) {
            return engine.state().eventStream().events().stream().filter(CombatActivity.class::isInstance)
                    .map(CombatActivity.class::cast)
                    .filter(a -> a.kind() == CombatActivity.Kind.FIRED && a.player().equals(p.id())).toList();
        }
    }

    // Open room, single zone - only used where beliefs/zone-bearing don't need to be precise.
    private static GridMap openRoom(int width, int height) {
        StringBuilder row = new StringBuilder(); row.append(".".repeat(width));
        StringBuilder zoneRow = new StringBuilder(); zoneRow.append("Z".repeat(width));
        List<String> cells = new ArrayList<>(); List<String> zones = new ArrayList<>();
        for (int y = 0; y < height; y++) { cells.add(row.toString()); zones.add(zoneRow.toString()); }
        return GridMapLoader.load("{\"mapId\":\"open_room\",\"cellSize\":32,\"width\":" + width + ",\"height\":" + height
                + ",\"legend\":{\".\":{\"walkable\":true,\"blocksSight\":false}},"
                + "\"cells\":" + toJsonArray(cells) + ",\"zoneLegend\":{\"Z\":\"ZONE\"},\"zones\":" + toJsonArray(zones) + "}");
    }

    /** Open geometry with distinct west/east zones gives sound a coarse but useful route. */
    private static GridMap splitRoom() {
        return GridMapLoader.load("""
                {"mapId":"split","cellSize":32,"width":12,"height":5,
                "legend":{".":{"walkable":true,"blocksSight":false}},
                "cells":["............","............","............","............","............"],
                "zoneLegend":{"L":"LEFT","R":"RIGHT"},
                "zones":["LLLLLLRRRRRR","LLLLLLRRRRRR","LLLLLLRRRRRR","LLLLLLRRRRRR","LLLLLLRRRRRR"]}
                """);
    }

    /** One corridor turns south at its east end; the bend is derived rather than annotated. */
    private static GridMap cornerMap() {
        return GridMapLoader.load("""
                {"mapId":"corner","cellSize":32,"width":8,"height":5,
                "legend":{".":{"walkable":true,"blocksSight":false},"#":{"walkable":false,"blocksSight":true}},
                "cells":["########","#......#","######.#","#......#","########"],
                "zoneLegend":{"Z":"ZONE",".":null},
                "zones":["........",".ZZZZZZ.","......Z.",".ZZZZZZ.","........"]}
                """);
    }

    private static String toJsonArray(List<String> rows) {
        StringBuilder json = new StringBuilder("[");
        for (int i = 0; i < rows.size(); i++) { if (i > 0) json.append(','); json.append('"').append(rows.get(i)).append('"'); }
        return json.append(']').toString();
    }

    @Test void turnsTowardAnAcquiredTargetGraduallyNotInstantly() {
        // b sits within a's initial (0-degree) sight cone but off-center - acquiring b
        // should pull a's facing toward the real bearing over several ticks, not snap to it.
        var f = new Fixture(openRoom(12, 12));
        var a = f.add(1, Side.T, 0, 0);
        f.add(2, Side.CT, 5, 4); // bearing from a: atan2(4, 5) ~= 38.66 degrees
        f.start(5, 42);
        double bearing = Math.toDegrees(Math.atan2(4, 5));

        f.ticks(1);
        assertTrue(Math.abs(f.facing(a)) <= 36.0 + 1e-9, "procedural attention still obeys the turn-rate cap");
        f.ticks(2);
        assertEquals(bearing, f.facing(a), 0.5, "converges onto the target's exact bearing");
    }

    @Test void aPlayerShotFromOutsideItsConeEventuallyTurnsToReturnFire() {
        // a sees b immediately (dead ahead) and starts shooting; b starts facing away from
        // a and can only hear the gunfire - it should gradually turn in and shoot back.
        var map = splitRoom();
        var f = new Fixture(map);
        var a = f.add(1, Side.T, 3, 2);
        var b = f.add(2, Side.CT, 8, 2);
        f.start(5, 42);

        f.ticks(10);
        assertTrue(f.firedBy(a).size() >= 1, "a had a dead-on shot and should have already fired");
        assertTrue(f.firedBy(b).isEmpty(), "b starts facing away and can't see a yet");

        f.ticks(10);
        assertFalse(f.firedBy(b).isEmpty(), "b's facing should have turned in far enough, from a's gunfire, to return fire");
        assertTrue(b.alive() && a.alive(), "damage is low enough that neither side dies before this resolves");
    }

    @Test void stationaryPlayerUsesGeometryBeforeMovementFallback() {
        // Two fully separate rooms - a and b can never see or hear each other, so a's
        // facing has nothing to react to and must track its wrapped driver's own facing.
        var map = GridMapLoader.load("""
                {"mapId":"two_rooms","cellSize":32,"width":11,"height":3,
                "legend":{".":{"walkable":true,"blocksSight":false},"#":{"walkable":false,"blocksSight":true}},
                "cells":["....#......","....#......","....#......"],
                "zoneLegend":{"Z":"ZONE"},"zones":["ZZZZZZZZZZZ","ZZZZZZZZZZZ","ZZZZZZZZZZZ"]}
                """);
        var f = new Fixture(map);
        var a = f.add(1, Side.T, 0, 1);
        f.add(2, Side.CT, 10, 1);
        f.start(5, 42);
        f.movement.fallback.put(a.id(), 90.0);

        f.ticks(3);
        assertNotEquals(90.0, f.facing(a), 1e-9,
                "a procedurally selected visible approach must replace the stale southward movement direction");
    }

    @Test void proceduralCandidatesIncludeTheVisibleSideOfACorner() {
        GridMap map = cornerMap();
        var player = new Player(new PlayerId(1), Side.T,
                new Mover(map, map.cellCenter(new GridPosition(1, 1)), 0), STEADY);
        var planner = new GeometryFacingPlanner(map, List.of(player));

        var candidates = planner.candidatesFrom(new GridPosition(1, 1));

        assertTrue(candidates.stream().anyMatch(GeometryFacingPlanner.Candidate::visibilityBoundary));
        assertSame(candidates, planner.candidatesFrom(new GridPosition(1, 1)),
                "warm and cold geometry paths must expose the identical immutable candidate list");
        assertTrue(candidates.stream().allMatch(candidate -> LineOfSight.isVisible(
                new GridPosition(1, 1), candidate.target(), List.of(new StaticSightBlocker(map)))));
    }

    @Test void releasingRoundCachesRecomputesIdenticalCandidates() {
        GridMap map = cornerMap();
        var player = new Player(new PlayerId(1), Side.T,
                new Mover(map, map.cellCenter(new GridPosition(1, 1)), 0), STEADY);
        var planner = new GeometryFacingPlanner(map, List.of(player));
        var before = planner.candidatesFrom(new GridPosition(1, 1));

        planner.releaseCaches();
        var after = planner.candidatesFrom(new GridPosition(1, 1));

        assertNotSame(before, after, "the released cache must actually be rebuilt");
        assertEquals(before, after, "a rebuilt cache entry must equal the released one");
    }

    @Test void hiddenEnemyPositionCannotAffectGeometryAndBeliefChoice() {
        GridMap map = splitRoom();
        var observerA = new Player(new PlayerId(1), Side.T,
                new Mover(map, map.cellCenter(new GridPosition(4, 2)), 0), STEADY);
        var hiddenA = new Player(new PlayerId(2), Side.CT,
                new Mover(map, map.cellCenter(new GridPosition(8, 0)), 0), STEADY);
        var observerB = new Player(new PlayerId(1), Side.T,
                new Mover(map, map.cellCenter(new GridPosition(4, 2)), 0), STEADY);
        var hiddenB = new Player(new PlayerId(2), Side.CT,
                new Mover(map, map.cellCenter(new GridPosition(11, 4)), 0), STEADY);
        var beliefA = new io.github.unofficialret3.cssim.engine.perception.BeliefState();
        var beliefB = new io.github.unofficialret3.cssim.engine.perception.BeliefState();
        var reported = new io.github.unofficialret3.cssim.engine.perception.EnemyBelief(
                hiddenA.id(), new ZoneId("RIGHT"), 0, 0.8,
                io.github.unofficialret3.cssim.engine.perception.InfoSource.COMM);
        beliefA.update(reported); beliefB.update(reported);
        var facings = Map.of(observerA.id(), 0.0, hiddenA.id(), 180.0);

        List<SightBlocker> staticOnly = List.of(new StaticSightBlocker(map));
        double first = new GeometryFacingPlanner(map, List.of(observerA, hiddenA)).desiredFacing(
                observerA, List.of(observerA, hiddenA), beliefA, java.util.Optional.empty(), facings, 0, 90,
                staticOnly, HazardKnowledge.NONE);
        double second = new GeometryFacingPlanner(map, List.of(observerB, hiddenB)).desiredFacing(
                observerB, List.of(observerB, hiddenB), beliefB, java.util.Optional.empty(), facings, 0, 90,
                staticOnly, HazardKnowledge.NONE);

        assertEquals(first, second, 1e-9);
    }

    @Test void fullyBlindPlayerEarnsNoObservationCredit() {
        // Roadmap FACING-prework.md §8: a full-blind window (roadmap H2) must suppress
        // observation credit, not just leave desired-bearing selection unchanged.
        GridMap map = openRoom(8, 8);
        var beliefs = new io.github.unofficialret3.cssim.engine.perception.BeliefState();
        var player = new Player(new PlayerId(1), Side.T, new Mover(map, map.cellCenter(new GridPosition(0, 0)), 0), STEADY);
        var planner = new GeometryFacingPlanner(map, List.of(player));
        var facings = Map.of(player.id(), 0.0);
        List<SightBlocker> staticOnly = List.of(new StaticSightBlocker(map));
        GridPosition observer = new GridPosition(0, 0);

        player.applyFlash(0, 50, 0);
        planner.desiredFacing(player, List.of(player), beliefs, java.util.Optional.empty(), facings, 0, 0,
                staticOnly, HazardKnowledge.NONE);
        assertTrue(planner.candidatesFrom(observer).stream()
                        .allMatch(c -> planner.lastObservedForTest(player.id(), c.target()) == null),
                "fully blind at tick 0: nothing in view should earn observation credit");

        planner.desiredFacing(player, List.of(player), beliefs, java.util.Optional.empty(), facings, 60, 0,
                staticOnly, HazardKnowledge.NONE);
        assertTrue(planner.candidatesFrom(observer).stream()
                        .anyMatch(c -> planner.lastObservedForTest(player.id(), c.target()) != null),
                "blindness has faded by tick 60: candidates back in view should earn observation credit again");
    }

    @Test void smokedCandidateBlockedByLiveButNotStaticGeometry() {
        // Roadmap FACING-prework.md §8: molotov must never touch this, only live smoke.
        GridMap map = openRoom(10, 10);
        var player = new Player(new PlayerId(1), Side.T, new Mover(map, map.cellCenter(new GridPosition(0, 0)), 0), STEADY);
        var planner = new GeometryFacingPlanner(map, List.of(player));
        GridPosition observer = new GridPosition(0, 0);
        GridPosition farCell = new GridPosition(6, 0);
        List<SightBlocker> staticOnly = List.of(new StaticSightBlocker(map));
        assertFalse(planner.smokedForTest(observer, farCell, staticOnly),
                "no live hazard yet: static-only geometry already sees this cell");

        SmokeCloud smoke = new SmokeCloud(new GridPosition(3, 0), 0, 0, 100, 2.0);
        List<SightBlocker> withSmoke = List.of(new StaticSightBlocker(map), smoke);
        assertTrue(planner.smokedForTest(observer, farCell, withSmoke),
                "visible under static geometry alone, but a live smoke cloud now sits between observer and target");
    }

    @Test void activeFireNeverChangesFacingPreference() {
        // Roadmap FACING-prework.md §8 kept molotov out of every visibility computation;
        // since §2.1-E fire is not a preference input either (its capability gate has not
        // passed), so even a fire burning on an approach in plain view changes nothing.
        List<Double> without = new ArrayList<>(), with = new ArrayList<>();
        for (List<Double> out : List.of(without, with)) {
            // Two sealed rooms: no combat target ever overrides the geometry-based choice.
            var f = new Fixture(GridMapLoader.load("""
                    {"mapId":"two_rooms","cellSize":32,"width":13,"height":5,
                    "legend":{".":{"walkable":true,"blocksSight":false},"#":{"walkable":false,"blocksSight":true}},
                    "cells":["......#......","......#......","......#......","......#......","......#......"],
                    "zoneLegend":{"Z":"ZONE"},"zones":["ZZZZZZZZZZZZZ","ZZZZZZZZZZZZZ","ZZZZZZZZZZZZZ","ZZZZZZZZZZZZZ","ZZZZZZZZZZZZZ"]}
                    """));
            var a = f.add(1, Side.T, 0, 2);
            f.add(2, Side.CT, 12, 2);
            f.start(5, 42);
            if (out == with) f.sim.throwMolotov(a.id(), new GridPosition(4, 0));
            for (int i = 0; i < 40; i++) { f.ticks(1); out.add(f.facing(a)); }
        }
        assertEquals(without, with);
    }

    @Test void facingKeepsWorkingWithLiveSmokeAndMolotovPresent() {
        // Integration check: the full KnowledgeBasedFacing -> RoundSimulator wiring for
        // live blockers/hazards (roadmap FACING-prework.md §8) doesn't break a live round.
        var f = new Fixture(openRoom(12, 12));
        var a = f.add(1, Side.T, 0, 0);
        f.add(2, Side.CT, 8, 8);
        f.start(5, 42);
        f.sim.throwSmoke(a.id(), new GridPosition(4, 4));
        f.sim.throwMolotov(a.id(), new GridPosition(2, 2));

        f.ticks(20);

        assertTrue(Double.isFinite(f.facing(a)), "facing stays well-defined with live hazards present");
    }
}
