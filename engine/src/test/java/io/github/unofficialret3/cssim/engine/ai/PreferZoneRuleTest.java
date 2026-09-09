package io.github.unofficialret3.cssim.engine.ai;

import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.map.*;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Direct tests for roadmap F6's reinforcing bonus rule. */
class PreferZoneRuleTest {
    private static final ZoneId PINNED = new ZoneId("A_SITE");
    private static final ZoneId OTHER = new ZoneId("B_SITE");

    private static GridMap twoZoneMap() {
        return GridMapLoader.load("""
                {"mapId":"prefer_zone_test","cellSize":32,"width":4,"height":1,
                "legend":{".":{"walkable":true,"blocksSight":false}},
                "cells":["...."],
                "zoneLegend":{"A":"A_SITE","B":"B_SITE"},
                "zones":["AABB"]}
                """);
    }

    private static TacticalContext ctxWithDiscipline(GridMap map, double discipline) {
        Attributes attrs = new Attributes(50, 50, 50, 50, 50, 50, 50, discipline);
        Player self = new Player(new PlayerId(1), Side.CT, new Mover(map, map.cellCenter(new GridPosition(0, 0)), 200), attrs);
        Player teammate = new Player(new PlayerId(2), Side.CT, new Mover(map, map.cellCenter(new GridPosition(0, 0)), 200), Attributes.AVERAGE);
        Player enemyA = new Player(new PlayerId(3), Side.T, new Mover(map, map.cellCenter(new GridPosition(0, 0)), 200), Attributes.AVERAGE);
        Player enemyB = new Player(new PlayerId(4), Side.T, new Mover(map, map.cellCenter(new GridPosition(0, 0)), 200), Attributes.AVERAGE);
        var rules = new RoundRules(1000, 5, 5, 400, List.of(PINNED, OTHER));
        RoundState round = new RoundState(rules, map, List.of(self, teammate, enemyA, enemyB), enemyA.id());
        return new TacticalContext(self, round, map, null, 0);
    }

    @Test
    void bonusScalesLinearlyWithEffectiveDiscipline() {
        GridMap map = twoZoneMap();
        RoleAssignment assignment = RoleAssignment.pinnedTo(new Role("Anchor", List.of()), PINNED);
        PreferZoneRule rule = new PreferZoneRule("Hold", 0.4);

        assertEquals(0.4, rule.preferenceBonus(new Hold(PINNED), assignment, ctxWithDiscipline(map, 100)), 1e-9);
        assertEquals(0.2, rule.preferenceBonus(new Hold(PINNED), assignment, ctxWithDiscipline(map, 50)), 1e-9);
        assertEquals(0.0, rule.preferenceBonus(new Hold(PINNED), assignment, ctxWithDiscipline(map, 0)), 1e-9);
    }

    @Test
    void noBonusForTheOtherZoneOrTheWrongAction() {
        GridMap map = twoZoneMap();
        RoleAssignment assignment = RoleAssignment.pinnedTo(new Role("Anchor", List.of()), PINNED);
        PreferZoneRule rule = new PreferZoneRule("Hold", 0.4);
        TacticalContext ctx = ctxWithDiscipline(map, 100);

        assertEquals(0.0, rule.preferenceBonus(new Hold(OTHER), assignment, ctx), 1e-9);
        assertEquals(0.0, rule.preferenceBonus(new Push(PINNED), assignment, ctx), 1e-9);
    }
}
