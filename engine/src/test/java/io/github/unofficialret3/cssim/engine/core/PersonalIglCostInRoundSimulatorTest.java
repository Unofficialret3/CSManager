package io.github.unofficialret3.cssim.engine.core;

import io.github.unofficialret3.cssim.engine.combat.WeaponCategory;
import io.github.unofficialret3.cssim.engine.combat.WeaponDefinition;
import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.GridMapLoader;
import io.github.unofficialret3.cssim.engine.map.GridPosition;
import io.github.unofficialret3.cssim.engine.map.Mover;
import io.github.unofficialret3.cssim.engine.map.StaticSightBlocker;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Proves Block I P7's personal IGL cost reaches {@code DuelModel.tReact} through a
 * real, ticked {@link RoundSimulator} — not just the isolated formula already covered
 * by {@code DuelModelTest} (roadmap I, P7/§9). Mirrors {@code CombatTimelineTest}'s
 * minimal-fixture style: a small open map, a no-op {@link RoundDriver} for movement, and
 * fixed facing so acquisition timing is the only thing under test.
 */
class PersonalIglCostInRoundSimulatorTest {

    private static final class Fixture implements RoundDriver {
        private final GridMap map = GridMapLoader.load("""
                {"mapId":"igl_cost_test","cellSize":32,"width":12,"height":5,
                "legend":{".":{"walkable":true,"blocksSight":false}},
                "cells":["............","............","............","............","............"],
                "zoneLegend":{"Z":"ZONE"},"zones":["ZZZZZZZZZZZZ","ZZZZZZZZZZZZ","ZZZZZZZZZZZZ","ZZZZZZZZZZZZ","ZZZZZZZZZZZZ"]}
                """);
        private final List<Player> players = new ArrayList<>();
        private final Map<PlayerId, Double> facing = new LinkedHashMap<>();
        private RoundSimulator sim;

        private Player add(int id, Side side, int x, int y, double gaze, boolean isDesignatedIgl) {
            var p = new Player(new PlayerId(id), side, new Mover(map, map.cellCenter(new GridPosition(x, y)), 320),
                    Attributes.AVERAGE, Disposition.NEUTRAL, isDesignatedIgl);
            players.add(p);
            facing.put(p.id(), gaze);
            return p;
        }

        private void start(long seed) {
            var weapon = new WeaponDefinition("test", "Test", WeaponCategory.RIFLE,
                    List.of(Side.T, Side.CT), 0, 10, 1, 1, 1, 600);
            var engine = new Engine(new MatchSetup(map.mapId()), seed);
            var round = new RoundState(new RoundRules(100, 32, 100, 400, List.of()), map, players,
                    players.stream().filter(p -> p.side() == Side.T).findFirst().orElseThrow().id());
            sim = new RoundSimulator(engine, round, map, List.of(new StaticSightBlocker(map)), weapon, this);
        }

        @Override
        public void advanceOneTick(RoundState state) {
        }

        @Override
        public double facingDegrees(PlayerId id) {
            return facing.get(id);
        }
    }

    /**
     * Advances a fresh two-player fixture until player 1's combat status leaves
     * {@code IDLE} (i.e. acquisition has happened), then returns that status.
     */
    private static CombatStatus reactionStatusAtAcquisition(boolean designated, long seed) {
        var f = new Fixture();
        var a = f.add(1, Side.T, 3, 3, 0, designated);
        f.add(2, Side.CT, 8, 3, 180, false);
        f.start(seed);

        CombatStatus status = f.sim.combatStatusOf(a.id());
        for (int tick = 0; tick < 5 && status.phase() == CombatStatus.Phase.IDLE; tick++) {
            f.sim.advanceOneTick();
            status = f.sim.combatStatusOf(a.id());
        }
        return status;
    }

    @Test
    void aDesignatedIglTakesMeasurablyLongerToReactThanAnIdenticalNonDesignatedTeammate() {
        long seed = 42L;

        CombatStatus designated = reactionStatusAtAcquisition(true, seed);
        CombatStatus baseline = reactionStatusAtAcquisition(false, seed);

        assertEquals(CombatStatus.Phase.REACTING, designated.phase(),
                "expected acquisition to still be in its reaction window at the tick it's first observed");
        assertEquals(CombatStatus.Phase.REACTING, baseline.phase());
        assertTrue(designated.remainingMs() > baseline.remainingMs(),
                () -> "expected the designated IGL's reaction remaining-time (" + designated.remainingMs()
                        + "ms) to exceed the identical non-designated baseline (" + baseline.remainingMs() + "ms)");
    }
}
