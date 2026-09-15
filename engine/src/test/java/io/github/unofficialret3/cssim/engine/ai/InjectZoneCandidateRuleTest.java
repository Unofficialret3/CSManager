package io.github.unofficialret3.cssim.engine.ai;

import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.map.*;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

/** Direct tests for {@link InjectZoneCandidateRule} - the "hold down a part of the map"
 *  enabler for roadmap F6's "Map Control" role. */
class InjectZoneCandidateRuleTest {
    private static final ZoneId A_SITE = new ZoneId("A_SITE");
    private static final ZoneId MID = new ZoneId("MID");

    private static GridMap threeZoneMap() {
        return GridMapLoader.load("""
                {"mapId":"inject_test","cellSize":32,"width":6,"height":1,
                "legend":{".":{"walkable":true,"blocksSight":false}},
                "cells":["......"],
                "zoneLegend":{"A":"A_SITE","M":"MID"},
                "zones":["AAMMAA"]}
                """);
    }

    private static TacticalContext ctx(GridMap map) {
        Player self = new Player(new PlayerId(1), Side.T, new Mover(map, map.cellCenter(new GridPosition(0, 0)), 200), Attributes.AVERAGE);
        var rules = new RoundRules(1000, 5, 5, 400, List.of(A_SITE, MID));
        RoundState round = new RoundState(rules, map, List.of(self), self.id());
        return new TacticalContext(self, round, map, null, 0);
    }

    @Test
    void injectsTheAssignedZoneWhenMissing() {
        GridMap map = threeZoneMap();
        RoleAssignment assignment = RoleAssignment.pinnedTo(new Role("MapControl", List.of()), MID);
        InjectZoneCandidateRule rule = new InjectZoneCandidateRule("Push");
        List<TacticalAction> candidates = List.of(new Push(A_SITE));

        List<TacticalAction> result = rule.filterCandidates(candidates, assignment, ctx(map), new Rng(1));
        assertEquals(2, result.size());
        assertTrue(result.contains(new Push(MID)));
        assertTrue(result.contains(new Push(A_SITE)));
    }

    @Test
    void doesNotDuplicateWhenTheZoneIsAlreadyOffered() {
        GridMap map = threeZoneMap();
        RoleAssignment assignment = RoleAssignment.pinnedTo(new Role("Anchor", List.of()), A_SITE);
        InjectZoneCandidateRule rule = new InjectZoneCandidateRule("Push");
        List<TacticalAction> candidates = List.of(new Push(A_SITE), new Push(MID));

        List<TacticalAction> result = rule.filterCandidates(candidates, assignment, ctx(map), new Rng(1));
        assertEquals(2, result.size(), "already offered - must not add a second Push(A_SITE)");
    }

    @Test
    void noOpWithNoZoneAssigned() {
        GridMap map = threeZoneMap();
        RoleAssignment assignment = new RoleAssignment(new Role("Something", List.of()), Optional.empty());
        InjectZoneCandidateRule rule = new InjectZoneCandidateRule("Push");
        List<TacticalAction> candidates = List.of(new Push(A_SITE));

        assertEquals(candidates, rule.filterCandidates(candidates, assignment, ctx(map), new Rng(1)));
    }

    @Test
    void rejectsUnsupportedActionAtConstructionUse() {
        GridMap map = threeZoneMap();
        RoleAssignment assignment = RoleAssignment.pinnedTo(new Role("Bad", List.of()), MID);
        InjectZoneCandidateRule rule = new InjectZoneCandidateRule("Trade");
        assertThrows(IllegalArgumentException.class,
                () -> rule.filterCandidates(List.of(), assignment, ctx(map), new Rng(1)));
    }
}
