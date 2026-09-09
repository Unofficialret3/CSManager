package io.github.unofficialret3.cssim.engine.ai;

import io.github.unofficialret3.cssim.engine.combat.WeaponCategory;
import io.github.unofficialret3.cssim.engine.combat.WeaponDefinition;
import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.core.Disposition.DispositionAxis;
import io.github.unofficialret3.cssim.engine.map.*;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** End-to-end proof that a role assignment actually flows through the real
 *  {@code TacticalAi} constructor into real decisions - roadmap F6's own skeleton
 *  DoD, distinct from {@link ForbidElsewhereRuleTest}/{@link PreferZoneRuleTest}'s
 *  direct rule-level math. Uses a zero-pull disposition so the outcome is fully
 *  deterministic (no statistical margin to defend against F3's noise). */
class RoleIntegrationTest {
    private static final ZoneId A_SITE = new ZoneId("A_SITE");
    private static final ZoneId B_SITE = new ZoneId("B_SITE");

    private static GridMap corridorMap() {
        return GridMapLoader.load("""
                {"mapId":"role_integration_test","cellSize":32,"width":8,"height":1,
                "legend":{".":{"walkable":true,"blocksSight":false}},
                "cells":["........"],
                "zoneLegend":{"A":"A_SITE","B":"B_SITE"},
                "zones":["AAAABBBB"]}
                """);
    }

    private static AiWeights holdOnTeamBalance() {
        Map<String, Map<String, Double>> weights = new LinkedHashMap<>();
        for (String action : ConsiderationRegistry.actionNames()) {
            Map<String, Double> perConsideration = new LinkedHashMap<>();
            for (Consideration c : ConsiderationRegistry.considerationsFor(action)) {
                perConsideration.put(c.name(), action.equals("Hold") && c.name().equals("teamBalance") ? 1.0 : 0.0);
            }
            weights.put(action, perConsideration);
        }
        return new AiWeights("test-role-integration", weights);
    }

    @Test
    void anchorRoleKeepsAZeroPullPlayerOnItsSiteEvenWhenTeamBalanceFavorsTheOther() {
        GridMap map = corridorMap();
        // Already fully committed to A - makes TeamBalance favor B for our own anchor,
        // absent any role forcing them to ignore that read.
        Player committedTeammate = new Player(new PlayerId(1), Side.CT,
                new Mover(map, map.cellCenter(new GridPosition(1, 0)), 320), Attributes.AVERAGE);
        Attributes zeroPullAttrs = new Attributes(50, 50, 50, 50, 50, 50, 50, 90);
        Disposition zeroPull = new Disposition(-1.0, 0, 0); // pull = max(0, -1) = 0
        Player anchor = new Player(new PlayerId(2), Side.CT,
                new Mover(map, map.cellCenter(new GridPosition(1, 0)), 320), zeroPullAttrs, zeroPull);
        Player carrier = new Player(new PlayerId(3), Side.T,
                new Mover(map, map.cellCenter(new GridPosition(6, 0)), 320), Attributes.AVERAGE);

        var weapon = new WeaponDefinition("test", "Test", WeaponCategory.RIFLE, List.of(Side.T, Side.CT), 0, 0.01, 1, 1, 1, 600);
        var engine = new Engine(new MatchSetup(map.mapId()), 42);
        var rules = new RoundRules(1000, 5, 5, 400, List.of(A_SITE, B_SITE));
        var round = new RoundState(rules, map, List.of(committedTeammate, anchor, carrier), carrier.id());

        Role anchorRole = new Role("Anchor", List.of(
                new ForbidElsewhereRule("Hold", DispositionAxis.AGGRESSION, false),
                new PreferZoneRule("Hold", 0.3)));
        Map<PlayerId, RoleAssignment> assignments = Map.of(anchor.id(), RoleAssignment.pinnedTo(anchorRole, A_SITE));

        var tactical = new TacticalAi(map, List.of(committedTeammate, anchor, carrier), A_SITE, B_SITE,
                holdOnTeamBalance(), engine.state().rng(), assignments);
        var sim = new RoundSimulator(engine, round, map, List.of(new StaticSightBlocker(map)), weapon, tactical);
        tactical.attachSimulator(sim);

        for (int i = 0; i < 40 && !round.isOver(); i++) {
            sim.advanceOneTick();
            ZoneId currentZone = io.github.unofficialret3.cssim.engine.perception.Perception.zoneOf(map, anchor);
            int tick = i;
            assertEquals(A_SITE, currentZone, () -> "anchor should never leave A_SITE, was in " + currentZone + " at tick " + tick);
        }
    }
}
