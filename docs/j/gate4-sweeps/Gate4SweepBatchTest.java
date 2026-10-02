package io.github.unofficialret3.cssim.batch;

import io.github.unofficialret3.cssim.engine.core.*;

/** Standalone assertions for the sweep's one-axis and input preservation contract. */
public final class Gate4SweepBatchTest {
    /** Runs real loaded active-pool transformations, without test simulation substitutes.
     * @param args unused
     * @throws Exception if content loading or assertions fail
     */
    public static void main(String[] args) throws Exception {
        var base = MatchInputs.load("data/match-pools/active-v1.json", 3);
        for (Skill skill : Skill.values()) {
            var neutral = Gate4SweepBatch.vary(base, skill, 50, Gate4SweepBatch.Scope.TEAM);
            require(base.equals(neutral), "50 must be exact baseline for " + skill);
            var changed = Gate4SweepBatch.vary(base, skill, 90, Gate4SweepBatch.Scope.TEAM);
            for (int m = 0; m < 7; m++) {
                var oldMap = base.setup().mapPool().get(m);
                var newMap = changed.setup().mapPool().get(m);
                require(oldMap.map() == newMap.map() && oldMap.tactics() == newMap.tactics()
                        && oldMap.weapon() == newMap.weapon() && oldMap.aiWeights() == newMap.aiWeights()
                        && oldMap.roleAssignments().equals(newMap.roleAssignments())
                        && oldMap.gameplanZoneObjectives().equals(newMap.gameplanZoneObjectives()),
                        "Map content changed");
                for (int p = 0; p < 10; p++) {
                    var before = oldMap.players().get(p);
                    var after = newMap.players().get(p);
                    var expected = p < 5 ? skill.replace(before.attributes(), 90) : before.attributes();
                    require(after.attributes().equals(expected), "Wrong attribute or team");
                    require(after.id().equals(before.id()) && after.side() == before.side()
                            && after.spawn().equals(before.spawn())
                            && after.disposition().equals(before.disposition())
                            && after.isDesignatedIgl() == before.isDesignatedIgl(), "Player metadata changed");
                }
            }
            require(base.economy() == changed.economy() && base.buys() == changed.buys()
                    && base.veto() == changed.veto() && base.weapons() == changed.weapons()
                    && base.roles() == changed.roles() && base.rating() == changed.rating()
                    && base.setup().format() == changed.setup().format(), "Non-player input changed");
        }
        var leader = Gate4SweepBatch.vary(base, Skill.LEADERSHIP, 90, Gate4SweepBatch.Scope.IGL);
        for (int p = 0; p < 10; p++) {
            var before = base.setup().mapPool().get(0).players().get(p);
            var after = leader.setup().mapPool().get(0).players().get(p);
            require(after.attributes().equals(p < 5 && before.isDesignatedIgl()
                    ? Skill.LEADERSHIP.replace(before.attributes(), 90) : before.attributes()), "Wrong IGL scope");
        }
        for (double invalid : new double[]{-1, 101, Double.NaN, Double.POSITIVE_INFINITY}) {
            rejects(() -> Gate4SweepBatch.vary(base, Skill.COMPOSURE, invalid, Gate4SweepBatch.Scope.TEAM));
        }
        var noIglMaps = base.setup().mapPool().stream().map(map -> new RoundSetup(map.map(), map.weapon(),
                map.players().stream().map(p -> new RoundSetup.PlayerSetup(p.id(), p.side(), p.spawn(),
                        p.attributes(), p.disposition(), false)).toList(), map.roleAssignments(),
                map.aiWeights(), map.gameplanZoneObjectives(),
                io.github.unofficialret3.cssim.engine.tactics.RoundTactics.NONE)).toList();
        var noIgl = base.withSetup(new FullMatchSetup(base.setup().teamA(), base.setup().teamB(),
                noIglMaps, base.setup().format()));
        rejects(() -> Gate4SweepBatch.vary(noIgl, Skill.LEADERSHIP, 90, Gate4SweepBatch.Scope.IGL));
        System.out.println("PASS: ten attribute axes, seven maps, IGL scope, invalid values, missing IGL, frozen inputs");
    }

    /** Assertions stay active regardless of JVM assertion flags. */
    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    /** Invalid declared comparisons must fail before running a match. */
    private static void rejects(Runnable call) {
        try { call.run(); } catch (IllegalArgumentException expected) { return; }
        throw new AssertionError("Expected rejection");
    }
}
