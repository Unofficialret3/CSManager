package io.github.unofficialret3.cssim.engine.ai;

import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.core.Disposition.DispositionAxis;
import io.github.unofficialret3.cssim.engine.map.*;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Statistical tests for {@link ForbidRule} - the unconditional (not zone-relative)
 *  sibling of {@link ForbidElsewhereRuleTest}'s subject, and the {@code invert} flag
 *  it was originally built for: a hypothetical "don't trade, tempted by *low* rather
 *  than high independence" rule (the motivating case when {@code invert} was added -
 *  see {@code DECISIONS.md}, 2026-09-10, "F6 catalog, first pass"). The real
 *  {@code Lurker} role no longer uses this rule at all (removed per user correction,
 *  "F6 catalog: Clear removed, Lurker pass 1" - trading is fine when he happens to have
 *  a teammate, his rarity of trading should fall out of usually being alone, not a
 *  forbid rule) - this test still exercises {@code ForbidRule}/{@code invert} directly,
 *  since both remain real, general-purpose capabilities other roles may use later. */
class ForbidRuleTest {
    private static final ZoneId ZONE_A = new ZoneId("A_SITE");
    private static final ZoneId ZONE_B = new ZoneId("B_SITE");

    private static GridMap twoZoneMap() {
        return GridMapLoader.load("""
                {"mapId":"forbid_rule_test","cellSize":32,"width":4,"height":1,
                "legend":{".":{"walkable":true,"blocksSight":false}},
                "cells":["...."],
                "zoneLegend":{"A":"A_SITE","B":"B_SITE"},
                "zones":["AABB"]}
                """);
    }

    private static RoundState balancedRound(GridMap map, Player self) {
        Player teammate = new Player(new PlayerId(2), self.side(), new Mover(map, map.cellCenter(new GridPosition(0, 0)), 200), Attributes.AVERAGE);
        Side enemySide = self.side() == Side.T ? Side.CT : Side.T;
        Player enemy = new Player(new PlayerId(3), enemySide, new Mover(map, map.cellCenter(new GridPosition(0, 0)), 200), Attributes.AVERAGE);
        var rules = new RoundRules(1000, 5, 5, 400, List.of(ZONE_A, ZONE_B));
        return new RoundState(rules, map, List.of(self, teammate, enemy), self.side() == Side.T ? self.id() : teammate.id());
    }

    private static int countDisobediences(Attributes attrs, Disposition disposition, ForbidRule rule, long seed, int trials) {
        GridMap map = twoZoneMap();
        Player self = new Player(new PlayerId(1), Side.T, new Mover(map, map.cellCenter(new GridPosition(0, 0)), 200), attrs, disposition);
        RoundState round = balancedRound(map, self);
        RoleAssignment assignment = RoleAssignment.pinnedTo(new Role("Lurker", List.of()), ZONE_A);
        Rng rng = new Rng(seed);
        TacticalContext ctx = new TacticalContext(self, round, map, null, 0);
        List<TacticalAction> candidates = List.of(new Trade(ZONE_A), new Trade(ZONE_B), new Push(ZONE_A));

        int disobediences = 0;
        for (int i = 0; i < trials; i++) {
            List<TacticalAction> filtered = rule.filterCandidates(candidates, assignment, ctx, rng);
            assertTrue(filtered.contains(new Push(ZONE_A)), "an unrelated action is never touched");
            boolean tradeSurvivedEither = filtered.stream().anyMatch(a -> a instanceof Trade);
            if (tradeSurvivedEither) {
                disobediences++;
            }
        }
        return disobediences;
    }

    @Test
    void lowIndependenceMostlyDisobeysTheNoTradeRuleWhenInverted() {
        ForbidRule lurkerForbidsTrade = new ForbidRule("Trade", DispositionAxis.INDEPENDENCE, true);
        Attributes lowDiscipline = new Attributes(50, 50, 50, 50, 50, 50, 50, 5);
        Disposition grouped = new Disposition(0, -1.0, 0); // low (negative) independence
        int disobediences = countDisobediences(lowDiscipline, grouped, lurkerForbidsTrade, 42, 1000);
        double rate = disobediences / 1000.0;
        assertTrue(rate > 0.7, () -> "expected mostly-disobedient (grouped-leaning wants to trade), observed rate " + rate);
    }

    @Test
    void highIndependenceNeverDisobeysTheNoTradeRuleWhenInverted() {
        ForbidRule lurkerForbidsTrade = new ForbidRule("Trade", DispositionAxis.INDEPENDENCE, true);
        Attributes lowDiscipline = new Attributes(50, 50, 50, 50, 50, 50, 50, 5);
        Disposition solo = new Disposition(0, 1.0, 0); // high (positive) independence -> pull = max(0, -1) = 0
        assertEquals(0, countDisobediences(lowDiscipline, solo, lurkerForbidsTrade, 42, 500),
                "a genuinely solo-leaning player has no temptation to trade at all");
    }

    @Test
    void withoutInvertHighIndependenceWouldBeTheTemptedPoleInstead() {
        ForbidRule notInverted = new ForbidRule("Trade", DispositionAxis.INDEPENDENCE, false);
        Attributes lowDiscipline = new Attributes(50, 50, 50, 50, 50, 50, 50, 5);
        Disposition solo = new Disposition(0, 1.0, 0);
        int disobediences = countDisobediences(lowDiscipline, solo, notInverted, 42, 1000);
        double rate = disobediences / 1000.0;
        assertTrue(rate > 0.7, () -> "without invert, positive independence is read as the tempted pole, observed rate " + rate);
    }
}
