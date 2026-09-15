package io.github.unofficialret3.cssim.engine.ai;

import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.map.*;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Direct tests for {@link PreferActionRule} - the unconditional (not zone-relative)
 *  sibling of {@link PreferZoneRuleTest}'s subject, needed for actions like
 *  {@link Trade} whose target zone is only known once a teammate dies. */
class PreferActionRuleTest {
    private static final ZoneId ZONE_A = new ZoneId("A_SITE");
    private static final ZoneId ZONE_B = new ZoneId("B_SITE");

    private static GridMap twoZoneMap() {
        return GridMapLoader.load("""
                {"mapId":"prefer_action_test","cellSize":32,"width":4,"height":1,
                "legend":{".":{"walkable":true,"blocksSight":false}},
                "cells":["...."],
                "zoneLegend":{"A":"A_SITE","B":"B_SITE"},
                "zones":["AABB"]}
                """);
    }

    private static TacticalContext ctxWithDiscipline(GridMap map, double discipline) {
        Attributes attrs = new Attributes(50, 50, 50, 50, 50, 50, 50, discipline);
        Player self = new Player(new PlayerId(1), Side.T, new Mover(map, map.cellCenter(new GridPosition(0, 0)), 200), attrs);
        Player teammate = new Player(new PlayerId(2), Side.T, new Mover(map, map.cellCenter(new GridPosition(0, 0)), 200), Attributes.AVERAGE);
        Player enemy = new Player(new PlayerId(3), Side.CT, new Mover(map, map.cellCenter(new GridPosition(0, 0)), 200), Attributes.AVERAGE);
        var rules = new RoundRules(1000, 5, 5, 400, List.of(ZONE_A, ZONE_B));
        RoundState round = new RoundState(rules, map, List.of(self, teammate, enemy), self.id());
        return new TacticalContext(self, round, map, null, 0);
    }

    @Test
    void bonusScalesLinearlyWithEffectiveDisciplineRegardlessOfTargetZone() {
        GridMap map = twoZoneMap();
        RoleAssignment noZone = new RoleAssignment(new Role("Support", List.of()), java.util.Optional.empty());
        PreferActionRule rule = new PreferActionRule("Trade", 0.4);

        assertEquals(0.4, rule.preferenceBonus(new Trade(ZONE_A), noZone, ctxWithDiscipline(map, 100)), 1e-9);
        assertEquals(0.4, rule.preferenceBonus(new Trade(ZONE_B), noZone, ctxWithDiscipline(map, 100)), 1e-9, "unconditional - any target zone gets the same bonus");
        assertEquals(0.2, rule.preferenceBonus(new Trade(ZONE_A), noZone, ctxWithDiscipline(map, 50)), 1e-9);
        assertEquals(0.0, rule.preferenceBonus(new Trade(ZONE_A), noZone, ctxWithDiscipline(map, 0)), 1e-9);
    }

    @Test
    void noBonusForAWrongAction() {
        GridMap map = twoZoneMap();
        RoleAssignment noZone = new RoleAssignment(new Role("Support", List.of()), java.util.Optional.empty());
        PreferActionRule rule = new PreferActionRule("Trade", 0.4);
        assertEquals(0.0, rule.preferenceBonus(new Push(ZONE_A), noZone, ctxWithDiscipline(map, 100)), 1e-9);
    }

    /** {@code Anchor}'s {@code preferAction Peek -0.2} (roadmap F6 catalog, "Anchor,
     *  role-by-role pass 1") - a negative maxBonus discourages instead of prefers,
     *  scaling toward 0 exactly the same way a positive one does. */
    @Test
    void negativeBonusDiscouragesAndStillScalesTowardZeroAtLowDiscipline() {
        GridMap map = twoZoneMap();
        RoleAssignment noZone = new RoleAssignment(new Role("Anchor", List.of()), java.util.Optional.empty());
        PreferActionRule discourage = new PreferActionRule("Peek", -0.2);

        assertEquals(-0.2, discourage.preferenceBonus(new Peek(ZONE_A, ZONE_B), noZone, ctxWithDiscipline(map, 100)), 1e-9);
        assertEquals(-0.1, discourage.preferenceBonus(new Peek(ZONE_A, ZONE_B), noZone, ctxWithDiscipline(map, 50)), 1e-9);
        assertEquals(0.0, discourage.preferenceBonus(new Peek(ZONE_A, ZONE_B), noZone, ctxWithDiscipline(map, 0)), 1e-9,
                "an undisciplined Anchor peeks about as freely as they normally would");
    }
}
