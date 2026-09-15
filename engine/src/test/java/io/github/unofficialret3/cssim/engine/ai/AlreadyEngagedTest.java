package io.github.unofficialret3.cssim.engine.ai;

import io.github.unofficialret3.cssim.engine.combat.WeaponCategory;
import io.github.unofficialret3.cssim.engine.combat.WeaponDefinition;
import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.map.*;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Direct tests for {@link AlreadyEngaged} - roadmap H4's gate for Lurker's "don't
 *  throw utility when unknown": stealth is only worth protecting before a fight has
 *  already given the player away. */
class AlreadyEngagedTest {
    private static final ZoneId ZONE = new ZoneId("ZONE");

    private static GridMap openMap(int width) {
        String json = """
                {"mapId":"already_engaged_test","cellSize":32,"width":%d,"height":1,
                "legend":{".":{"walkable":true,"blocksSight":false}},
                "cells":["%s"],
                "zoneLegend":{".":"ZONE"},
                "zones":["%s"]}
                """.formatted(width, ".".repeat(width), ".".repeat(width));
        return GridMapLoader.load(json);
    }

    private static Player player(GridMap map, int id, Side side, int x) {
        return new Player(new PlayerId(id), side, new Mover(map, map.cellCenter(new GridPosition(x, 0)), 100.0), Attributes.AVERAGE);
    }

    private static RoundDriver facingEachOther(List<Player> players) {
        return new RoundDriver() {
            @Override public void advanceOneTick(RoundState round) { }
            @Override public double facingDegrees(PlayerId id) {
                return players.stream().filter(p -> p.id().equals(id)).findFirst().orElseThrow().side() == Side.T ? 0 : 180;
            }
        };
    }

    @Test
    void falseWithNoSimulatorAttached() {
        GridMap map = openMap(3);
        Player p = player(map, 1, Side.T, 0);
        TacticalContext ctx = new TacticalContext(p, null, map, null, 0);

        assertFalse(new AlreadyEngaged().holds(ctx, null), "no simulator means no way to know - assume not yet engaged");
    }

    @Test
    void falseBeforeAnyoneIsSpotted() {
        GridMap map = openMap(11);
        Player t = player(map, 1, Side.T, 0);
        Player ct = player(map, 2, Side.CT, 10); // far enough apart that nobody sees anyone yet
        List<Player> players = List.of(t, ct);
        RoundRules rules = new RoundRules(300, 32, 100, 400, List.of());
        RoundState round = new RoundState(rules, map, players, t.id());
        Engine engine = new Engine(new MatchSetup(map.mapId()), 7L);
        var weapon = new WeaponDefinition("test", "Test", WeaponCategory.RIFLE, List.of(Side.T, Side.CT), 0, 1, 1, 1, 1, 600);
        RoundSimulator sim = new RoundSimulator(engine, round, map, List.of(new StaticSightBlocker(map)), weapon, facingEachOther(players));

        TacticalContext ctx = new TacticalContext(t, round, map, sim, 0);
        assertFalse(new AlreadyEngaged().holds(ctx, null));
    }

    @Test
    void trueOnceATargetIsAcquired() {
        GridMap map = openMap(3);
        Player t = player(map, 1, Side.T, 0);
        Player ct = player(map, 2, Side.CT, 2); // adjacent, mutual LOS+FOV
        List<Player> players = List.of(t, ct);
        RoundRules rules = new RoundRules(300, 32, 100, 400, List.of());
        RoundState round = new RoundState(rules, map, players, t.id());
        Engine engine = new Engine(new MatchSetup(map.mapId()), 7L);
        var weapon = new WeaponDefinition("test", "Test", WeaponCategory.RIFLE, List.of(Side.T, Side.CT), 0, 1, 1, 1, 1, 600);
        RoundSimulator sim = new RoundSimulator(engine, round, map, List.of(new StaticSightBlocker(map)), weapon, facingEachOther(players));

        sim.advanceOneTick();

        TacticalContext ctx = new TacticalContext(t, round, map, sim, 1);
        assertTrue(new AlreadyEngaged().holds(ctx, null), "adjacent and facing each other - should have acquired a target");
    }
}
