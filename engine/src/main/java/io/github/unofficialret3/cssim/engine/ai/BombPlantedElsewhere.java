package io.github.unofficialret3.cssim.engine.ai;

import io.github.unofficialret3.cssim.engine.core.BombState;
import io.github.unofficialret3.cssim.engine.core.Defusing;
import io.github.unofficialret3.cssim.engine.core.Planted;
import io.github.unofficialret3.cssim.engine.map.ZoneId;

/**
 * Whether the bomb is currently planted (or being defused) at a site other than this
 * role's assigned zone — the motivating case for {@link RoundCondition}: an
 * {@code Anchor}'s {@code forbidElsewhere} rule should stop applying, via
 * {@link RoundCondition#negate()}, once this holds, so a late rotation becomes a real,
 * scoreable option instead of staying forbidden the whole round.
 *
 * <p>Reads {@code round.bomb().state()} directly, the same source
 * {@code TeammatesCoveringConsideration}/{@code ThreatAbsenceConsideration} already use
 * — the engine doesn't yet model per-player knowledge of the plant (no belief-filtered
 * "does this specific player know" check), so this is globally accurate the instant the
 * bomb is planted, not delayed by realistic information propagation. Honest limitation,
 * not a new inconsistency: every other bomb-state read in {@code engine.ai} already
 * works this way.
 */
public final class BombPlantedElsewhere implements RoundCondition {

    @Override
    public boolean holds(TacticalContext ctx, RoleAssignment assignment) {
        if (assignment.zone().isEmpty()) {
            return false;
        }
        ZoneId site = plantedSite(ctx);
        return site != null && !site.equals(assignment.zone().get());
    }

    private static ZoneId plantedSite(TacticalContext ctx) {
        BombState state = ctx.round().bomb().state();
        return switch (state) {
            case Planted planted -> planted.site();
            case Defusing defusing -> defusing.site();
            default -> null;
        };
    }
}
