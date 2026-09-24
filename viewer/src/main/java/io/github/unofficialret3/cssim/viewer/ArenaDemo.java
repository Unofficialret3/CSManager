package io.github.unofficialret3.cssim.viewer;

import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.map.*;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** Viewer-local B6 fixture, restricted to this package until real player events exist. */
final class ArenaDemo {
    private final GridMap map;
    private final Engine engine;
    private final List<Mover> players = new ArrayList<>();
    private final List<List<GridPosition>> routes = new ArrayList<>();
    private final int[] destinations = new int[10];
    private final List<SightBlocker> blockers;
    private double fieldOfViewDegrees = 90;

    /** Internal fixture constructor: fixed routes are demo content, not engine AI. */
    ArenaDemo(GridMap map) {
        this.map = map;
        engine = new Engine(new MatchSetup(map.mapId()), 42);
        engine.submit(new DummyController().decide(engine.advanceToNextDecisionPoint()));
        blockers = List.of(new StaticSightBlocker(map));
        int[] rows = {2, 4, 8, 14, 16};
        for (int id = 0; id < 10; id++) {
            int row = rows[id % 5];
            int left = 2 + id % 3;
            int right = 30 - id % 3;
            var a = new GridPosition(id < 5 ? left : right, row);
            var b = new GridPosition(id < 5 ? right : left, row);
            routes.add(List.of(a, b));
            players.add(new Mover(map, map.cellCenter(a), 64 + id * 3));
            destinations[id] = 1;
            assignPath(id);
        }
    }

    /** Internal resource loader shared with headless tests; independent of working directory. */
    static GridMap loadMap() throws IOException {
        try (var stream = ArenaDemo.class.getResourceAsStream("/maps/arena_01.json")) {
            if (stream == null) {
                throw new IOException("Missing bundled map: /maps/arena_01.json");
            }
            return GridMapLoader.load(new String(stream.readAllBytes(), StandardCharsets.UTF_8));
        }
    }

    /** Internal single-step entry point; consumes each newly emitted tick exactly once. */
    void step() {
        int cursor = engine.state().eventStream().events().size();
        engine.advanceOneTick();
        var events = engine.state().eventStream().events();
        for (int i = cursor; i < events.size(); i++) {
            switch (events.get(i)) {
                case Tick ignored -> {
                    for (int id = 0; id < players.size(); id++) {
                        if (!players.get(id).isMoving()) {
                            destinations[id] = 1 - destinations[id];
                            assignPath(id);
                        }
                        players.get(id).advanceOneTick();
                    }
                }
                // This demo's own Engine only ever emits Tick - Kill/RoundEnded come
                // from RoundSimulator (C5), which this fixed-route demo doesn't use.
                case CombatActivity ignored -> { }
                case Damage ignored -> { }
                case BombPlanted ignored -> { }
                case Kill ignored -> {
                }
                case io.github.unofficialret3.cssim.engine.core.EconomyAdjusted ignored -> { }
                case io.github.unofficialret3.cssim.engine.core.RoundLifecycle ignored -> { }
                case RoundEnded ignored -> {
                }
                // Utility (Block H) isn't rendered in this demo yet.
                case UtilityThrown ignored -> { }
                case UtilityActive ignored -> { }
                case PlayerBlinded ignored -> { }
                case FireDamage ignored -> { }
                case io.github.unofficialret3.cssim.engine.core.TacticEvent ignored -> { }
                case FireKill ignored -> { }
            }
        }
    }

    private void assignPath(int id) {
        players.get(id).followPath(Pathfinder.findPath(map, cell(id),
                routes.get(id).get(destinations[id])).orElseThrow(
                () -> new IllegalStateException("Unreachable demo waypoint for p" + id)));
    }

    /** Internal read access keeps renderer code out of the engine. */
    GridMap map() { return map; }

    /** Internal tick access for the playback display and tests. */
    int tick() { return engine.state().tickIndex(); }

    /** Internal immutable position access; callers cannot move the fixture's players. */
    Position position(int id) { return players.get(id).position(); }

    /** Internal conversion uses the same grid coordinates as the engine raycast. */
    GridPosition cell(int id) {
        Position p = position(id);
        return new GridPosition((int) (p.x() / map.cellSize()), (int) (p.y() / map.cellSize()));
    }

    /** Internal scripted gaze: alternates every 40 ticks independently of patrol reversals. */
    SightCone cone(int id) {
        double facing = (id < 5 ? 0 : 180) + ((tick() / 40 + id) % 2) * 90;
        return new SightCone(facing, fieldOfViewDegrees);
    }

    /** Internal demo configuration; validates before changing any state. */
    void setFieldOfView(double degrees) {
        fieldOfViewDegrees = new SightCone(0, degrees).fieldOfViewDegrees();
    }

    /** Internal directed vision query combines continuous bearing with grid occlusion. */
    boolean visible(int observer, int target) {
        return observer != target && cone(observer).isVisible(map, position(observer), position(target), blockers);
    }
}
