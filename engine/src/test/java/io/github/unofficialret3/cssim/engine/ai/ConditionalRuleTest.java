package io.github.unofficialret3.cssim.engine.ai;

import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.core.Disposition.DispositionAxis;
import io.github.unofficialret3.cssim.engine.map.*;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Behavioral proof for {@link ConditionalRule} and {@link RoundCondition#negate()} -
 *  roadmap F6 catalog bucket 2. Uses a real {@link RoundState} plant sequence rather
 *  than introspecting the negated condition's lambda, which can't be unwrapped from
 *  outside (see {@link RoleCatalogLoaderTest}'s own note on this). */
class ConditionalRuleTest {
    private static final ZoneId A_SITE = new ZoneId("A_SITE");
    private static final ZoneId B_SITE = new ZoneId("B_SITE");

    private static GridMap twoZoneMap() {
        return GridMapLoader.load("""
                {"mapId":"conditional_rule_test","cellSize":32,"width":4,"height":1,
                "legend":{".":{"walkable":true,"blocksSight":false}},
                "cells":["...."],
                "zoneLegend":{"A":"A_SITE","B":"B_SITE"},
                "zones":["AABB"]}
                """);
    }

    @Test
    void anchorsForbidRuleStopsApplyingOnceTheBombIsPlantedAtTheOtherSite() {
        GridMap map = twoZoneMap();
        Player carrier = new Player(new PlayerId(1), Side.T, new Mover(map, map.cellCenter(new GridPosition(3, 0)), 200), Attributes.AVERAGE);
        Attributes lowDiscipline = new Attributes(50, 50, 50, 50, 50, 50, 50, 5);
        Disposition aggressive = new Disposition(1.0, 0, 0);
        Player anchor = new Player(new PlayerId(2), Side.CT, new Mover(map, map.cellCenter(new GridPosition(0, 0)), 200), lowDiscipline, aggressive);
        var rules = new RoundRules(1000, 3, 5, 400, List.of(A_SITE, B_SITE));
        var round = new RoundState(rules, map, List.of(carrier, anchor), carrier.id());

        RoleAssignment assignment = RoleAssignment.pinnedTo(new Role("Anchor", List.of()), A_SITE);
        RoleRule gatedForbid = new ConditionalRule(new BombPlantedElsewhere().negate(),
                new ForbidElsewhereRule("Hold", DispositionAxis.AGGRESSION, false));
        List<TacticalAction> candidates = List.of(new Hold(A_SITE), new Hold(B_SITE));
        Rng rng = new Rng(1);

        // Before the plant: bombPlantedElsewhere() is false, negated is true, so the
        // forbid rule is active - Hold(B_SITE) is at least sometimes filtered out.
        boolean everFilteredBeforePlant = false;
        TacticalContext beforeCtx = new TacticalContext(anchor, round, map, null, 0);
        for (int i = 0; i < 200; i++) {
            if (gatedForbid.filterCandidates(candidates, assignment, beforeCtx, rng).size() < candidates.size()) {
                everFilteredBeforePlant = true;
                break;
            }
        }
        assertTrue(everFilteredBeforePlant, "before planting, the forbid rule should be active at least sometimes");

        round.startPlant(carrier.id());
        for (int i = 0; i < 3; i++) {
            round.advanceOneTick();
        }
        assertInstanceOf(Planted.class, round.bomb().state(), "setup check: bomb should be planted by now");
        assertEquals(B_SITE, ((Planted) round.bomb().state()).site());

        // After the plant at B_SITE: bombPlantedElsewhere() is true (planted != A_SITE),
        // negated is false, so the forbid rule is now a complete no-op - never filters,
        // no matter how many times the (still-consumed) RNG draws happen.
        TacticalContext afterCtx = new TacticalContext(anchor, round, map, null, 0);
        for (int i = 0; i < 200; i++) {
            List<TacticalAction> filtered = gatedForbid.filterCandidates(candidates, assignment, afterCtx, rng);
            assertEquals(candidates.size(), filtered.size(), "forbid rule must be a no-op once the bomb is confirmed elsewhere");
        }
    }

    @Test
    void conditionalRuleIsACompleteNoOpWhenTheConditionIsFalse() {
        GridMap map = twoZoneMap();
        Player self = new Player(new PlayerId(1), Side.CT, new Mover(map, map.cellCenter(new GridPosition(0, 0)), 200), Attributes.AVERAGE);
        Player enemy = new Player(new PlayerId(2), Side.T, new Mover(map, map.cellCenter(new GridPosition(3, 0)), 200), Attributes.AVERAGE);
        var rules = new RoundRules(1000, 5, 5, 400, List.of(A_SITE, B_SITE));
        var round = new RoundState(rules, map, List.of(self, enemy), enemy.id());
        TacticalContext ctx = new TacticalContext(self, round, map, null, 0);
        RoleAssignment assignment = RoleAssignment.pinnedTo(new Role("Anchor", List.of()), A_SITE);

        RoundCondition alwaysFalse = (c, a) -> false;
        RoleRule wrapped = new ConditionalRule(alwaysFalse, new PreferZoneRule("Hold", 0.9));
        assertEquals(0.0, wrapped.preferenceBonus(new Hold(A_SITE), assignment, ctx), 1e-12);

        List<TacticalAction> candidates = List.of(new Hold(A_SITE), new Hold(B_SITE));
        RoleRule wrappedForbid = new ConditionalRule(alwaysFalse, new ForbidElsewhereRule("Hold", DispositionAxis.AGGRESSION, false));
        assertEquals(candidates, wrappedForbid.filterCandidates(candidates, assignment, ctx, new Rng(1)));
    }

    @Test
    void negateFlipsHoldsForTeammatesNearby() {
        GridMap map = twoZoneMap();
        Player self = new Player(new PlayerId(1), Side.CT, new Mover(map, map.cellCenter(new GridPosition(0, 0)), 200), Attributes.AVERAGE);
        Player enemy = new Player(new PlayerId(2), Side.T, new Mover(map, map.cellCenter(new GridPosition(3, 0)), 200), Attributes.AVERAGE);
        var rules = new RoundRules(1000, 5, 5, 400, List.of(A_SITE, B_SITE));
        var round = new RoundState(rules, map, List.of(self, enemy), enemy.id());
        TacticalContext ctx = new TacticalContext(self, round, map, null, 0);
        RoleAssignment assignment = RoleAssignment.pinnedTo(new Role("Solo", List.of()), A_SITE);

        RoundCondition atLeastOneNearby = new TeammatesNearby(1);
        assertFalse(atLeastOneNearby.holds(ctx, assignment), "no teammates at all - condition false");
        assertTrue(atLeastOneNearby.negate().holds(ctx, assignment), "negated should be true when the base is false");
    }
}
