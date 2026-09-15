package io.github.unofficialret3.cssim.engine.ai;

import io.github.unofficialret3.cssim.engine.combat.WeaponCategory;
import io.github.unofficialret3.cssim.engine.combat.WeaponDefinition;
import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.map.*;
import io.github.unofficialret3.cssim.engine.perception.EnemyBelief;
import io.github.unofficialret3.cssim.engine.perception.InfoSource;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Direct tests for {@link PreferBelievedEnemyZoneRule} - roadmap F6 catalog's
 *  "Rotation" pass 1. */
class PreferBelievedEnemyZoneRuleTest {
    private static final ZoneId A_SITE = new ZoneId("A_SITE");
    private static final ZoneId B_SITE = new ZoneId("B_SITE");

    private static GridMap twoZoneMap() {
        return GridMapLoader.load("""
                {"mapId":"prefer_believed_zone_test","cellSize":32,"width":4,"height":1,
                "legend":{".":{"walkable":true,"blocksSight":false}},
                "cells":["...."],
                "zoneLegend":{"A":"A_SITE","B":"B_SITE"},
                "zones":["AABB"]}
                """);
    }

    /** A do-nothing driver - this test never calls advanceOneTick, it only needs the
     *  RoundSimulator's own constructor-populated BeliefState per player. */
    private static final class NoOpDriver implements RoundDriver {
        @Override public void advanceOneTick(RoundState round) { }
        @Override public double facingDegrees(PlayerId playerId) { return 0.0; }
    }

    @Test
    void bonusScalesWithBothBeliefStrengthAndDiscipline() {
        GridMap map = twoZoneMap();
        Attributes highDiscipline = new Attributes(50, 50, 50, 50, 50, 50, 50, 100);
        Player self = new Player(new PlayerId(1), Side.CT, new Mover(map, map.cellCenter(new GridPosition(0, 0)), 200), highDiscipline);
        Player enemy = new Player(new PlayerId(2), Side.T, new Mover(map, map.cellCenter(new GridPosition(3, 0)), 200), Attributes.AVERAGE);
        var rules = new RoundRules(1000, 5, 5, 400, List.of(A_SITE, B_SITE));
        RoundState round = new RoundState(rules, map, List.of(self, enemy), enemy.id());
        var engine = new Engine(new MatchSetup(map.mapId()), 1);
        var weapon = new WeaponDefinition("test", "Test", WeaponCategory.RIFLE, List.of(Side.T, Side.CT), 0, 0.01, 1, 1, 1, 600);
        RoundSimulator sim = new RoundSimulator(engine, round, map, List.of(new StaticSightBlocker(map)), weapon, new NoOpDriver());

        RoleAssignment assignment = new RoleAssignment(new Role("Rotation", List.of()), Optional.empty());
        PreferBelievedEnemyZoneRule rule = new PreferBelievedEnemyZoneRule("Hold", 0.4);
        TacticalContext ctx = new TacticalContext(self, round, map, sim, 0);

        // No belief at all yet - zero bonus regardless of which site.
        assertEquals(0.0, rule.preferenceBonus(new Hold(B_SITE), assignment, ctx), 1e-9);

        // A fresh, fully-confident belief that the enemy is at B_SITE.
        sim.beliefStateOf(self.id()).update(new EnemyBelief(enemy.id(), B_SITE, 0, 1.0, InfoSource.DEATH_INFO));
        double bonusAtBelievedZone = rule.preferenceBonus(new Hold(B_SITE), assignment, ctx);
        double bonusAtOtherZone = rule.preferenceBonus(new Hold(A_SITE), assignment, ctx);
        assertEquals(0.4, bonusAtBelievedZone, 1e-9, "max discipline, max belief -> full bonus");
        assertEquals(0.0, bonusAtOtherZone, 1e-9, "no belief about A_SITE at all");
    }

    @Test
    void noBonusForAnUnrelatedAction() {
        GridMap map = twoZoneMap();
        Player self = new Player(new PlayerId(1), Side.CT, new Mover(map, map.cellCenter(new GridPosition(0, 0)), 200), Attributes.AVERAGE);
        Player enemy = new Player(new PlayerId(2), Side.T, new Mover(map, map.cellCenter(new GridPosition(3, 0)), 200), Attributes.AVERAGE);
        var rules = new RoundRules(1000, 5, 5, 400, List.of(A_SITE, B_SITE));
        RoundState round = new RoundState(rules, map, List.of(self, enemy), enemy.id());
        TacticalContext ctx = new TacticalContext(self, round, map, null, 0);
        RoleAssignment assignment = new RoleAssignment(new Role("Rotation", List.of()), Optional.empty());
        PreferBelievedEnemyZoneRule rule = new PreferBelievedEnemyZoneRule("Hold", 0.4);

        assertEquals(0.0, rule.preferenceBonus(new Push(B_SITE), assignment, ctx), 1e-9);
    }
}
