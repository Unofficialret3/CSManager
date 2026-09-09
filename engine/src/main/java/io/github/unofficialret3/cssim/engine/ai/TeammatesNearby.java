package io.github.unofficialret3.cssim.engine.ai;

import io.github.unofficialret3.cssim.engine.core.Player;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import io.github.unofficialret3.cssim.engine.perception.Perception;

/**
 * Whether at least {@link #minCount} other living teammates are in this player's
 * current zone right now — the motivating case: an {@code Entry}'s extra push
 * motivation ({@code preferZone Push}) should only apply while actually backed up, not
 * unconditionally. Same "teammates in my zone" read as
 * {@code TeamCommitmentConsideration} (bucket 1's answer to the same question, scored
 * rather than gated) — this is the conditional-gate sibling, not a re-derivation.
 *
 * @param minCount how many other living teammates must share this player's current
 *                 zone for this condition to hold
 */
public record TeammatesNearby(int minCount) implements RoundCondition {

    @Override
    public boolean holds(TacticalContext ctx, RoleAssignment assignment) {
        ZoneId myZone = Perception.zoneOf(ctx.map(), ctx.player());
        if (myZone == null) {
            return false;
        }
        long nearby = 0;
        for (Player teammate : ctx.round().livingPlayers(ctx.player().side())) {
            if (teammate.id().equals(ctx.player().id())) {
                continue;
            }
            if (myZone.equals(Perception.zoneOf(ctx.map(), teammate))) {
                nearby++;
            }
        }
        return nearby >= minCount;
    }
}
