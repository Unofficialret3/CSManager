package io.github.unofficialret3.cssim.engine.ai;

import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.core.Disposition.DispositionAxis;
import io.github.unofficialret3.cssim.engine.map.*;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Statistical tests for roadmap F6's disobedience roll, at the {@link RoleRule} level
 *  (no full {@code TacticalAi} round needed - just the mechanism the rule itself owns). */
class ForbidElsewhereRuleTest {
    private static final ZoneId PINNED = new ZoneId("A_SITE");
    private static final ZoneId OTHER = new ZoneId("B_SITE");

    private static GridMap twoZoneMap() {
        return GridMapLoader.load("""
                {"mapId":"role_rule_test","cellSize":32,"width":4,"height":1,
                "legend":{".":{"walkable":true,"blocksSight":false}},
                "cells":["...."],
                "zoneLegend":{"A":"A_SITE","B":"B_SITE"},
                "zones":["AABB"]}
                """);
    }

    private static RoundState balancedRound(GridMap map, Player self) {
        Player teammate = new Player(new PlayerId(2), self.side(), new Mover(map, map.cellCenter(new GridPosition(0, 0)), 200), Attributes.AVERAGE);
        Side enemySide = self.side() == Side.T ? Side.CT : Side.T;
        Player enemyA = new Player(new PlayerId(3), enemySide, new Mover(map, map.cellCenter(new GridPosition(0, 0)), 200), Attributes.AVERAGE);
        Player enemyB = new Player(new PlayerId(4), enemySide, new Mover(map, map.cellCenter(new GridPosition(0, 0)), 200), Attributes.AVERAGE);
        var rules = new RoundRules(1000, 5, 5, 400, List.of(PINNED, OTHER));
        return new RoundState(rules, map, List.of(self, teammate, enemyA, enemyB), self.side() == Side.T ? self.id() : teammate.id());
    }

    /** Runs the forbid rule {@code trials} times with a fixed seed and counts how often
     *  Hold(OTHER) survives filtering (i.e. the player disobeys). */
    private static int countDisobediences(Attributes attrs, Disposition disposition, long seed, int trials) {
        GridMap map = twoZoneMap();
        Player self = new Player(new PlayerId(1), Side.CT, new Mover(map, map.cellCenter(new GridPosition(0, 0)), 200), attrs, disposition);
        RoundState round = balancedRound(map, self);
        RoleAssignment assignment = RoleAssignment.pinnedTo(new Role("Anchor", List.of()), PINNED);
        ForbidElsewhereRule rule = new ForbidElsewhereRule("Hold", DispositionAxis.AGGRESSION, false);
        Rng rng = new Rng(seed);
        TacticalContext ctx = new TacticalContext(self, round, map, null, 0);
        List<TacticalAction> candidates = List.of(new Hold(PINNED), new Hold(OTHER));

        int disobediences = 0;
        for (int i = 0; i < trials; i++) {
            List<TacticalAction> filtered = rule.filterCandidates(candidates, assignment, ctx, rng);
            assertTrue(filtered.contains(new Hold(PINNED)), "the pinned zone is never forbidden");
            if (filtered.contains(new Hold(OTHER))) {
                disobediences++;
            }
        }
        return disobediences;
    }

    @Test
    void noAggressionMeansAlwaysCompliant() {
        Attributes lowDiscipline = new Attributes(50, 50, 50, 50, 50, 50, 50, 5);
        Disposition passive = new Disposition(-1.0, 0, 0);
        assertEquals(0, countDisobediences(lowDiscipline, passive, 42, 500),
                "zero (or negative) aggression should never leak through, regardless of Discipline");
    }

    @Test
    void highAggressionLowDisciplineDisobeysMostOfTheTime() {
        Attributes lowDiscipline = new Attributes(50, 50, 50, 50, 50, 50, 50, 5);
        Disposition aggressive = new Disposition(1.0, 0, 0);
        int disobediences = countDisobediences(lowDiscipline, aggressive, 42, 1000);
        double rate = disobediences / 1000.0;
        assertTrue(rate > 0.7, () -> "expected mostly-disobedient at low Discipline/high aggression, observed rate " + rate);
    }

    @Test
    void highAggressionHighDisciplineMostlyObeysButNotAlways() {
        Attributes highDiscipline = new Attributes(50, 50, 50, 50, 50, 50, 50, 95);
        Disposition aggressive = new Disposition(1.0, 0, 0);
        int disobediences = countDisobediences(highDiscipline, aggressive, 42, 1000);
        double rate = disobediences / 1000.0;
        assertTrue(rate > 0.0, "even at high Discipline, a maximally aggressive player's nature must occasionally win out");
        assertTrue(rate < 0.35, () -> "expected mostly-compliant at high Discipline, observed rate " + rate);
    }

    @Test
    void higherDisciplineDisobeysLessOftenThanLowerDisciplineForTheSamePlayer() {
        Disposition aggressive = new Disposition(1.0, 0, 0);
        int lowDisciplineCount = countDisobediences(new Attributes(50, 50, 50, 50, 50, 50, 50, 10), aggressive, 7, 1000);
        int highDisciplineCount = countDisobediences(new Attributes(50, 50, 50, 50, 50, 50, 50, 90), aggressive, 7, 1000);
        assertTrue(lowDisciplineCount > highDisciplineCount,
                () -> "low-Discipline disobediences (" + lowDisciplineCount + ") should exceed high-Discipline (" + highDisciplineCount + ")");
    }
}
