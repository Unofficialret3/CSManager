package io.github.unofficialret3.cssim.engine.ai;

import io.github.unofficialret3.cssim.engine.core.BombState;
import io.github.unofficialret3.cssim.engine.core.Defusing;
import io.github.unofficialret3.cssim.engine.core.Planted;

/**
 * How little time is left before the bomb explodes — rising sharply only as the fuse
 * actually runs low, not scaling linearly across the whole 40 seconds (roadmap F2).
 * Reads absolute ticks remaining directly, the same way {@code engine.combat.DuelModel}
 * reads absolute distance rather than needing the round's total fuse duration. Used by
 * {@link Defuse}: this is the time-pressure half of "should I commit to 10
 * uninterruptible seconds right now" — see {@link ThreatAbsenceConsideration} and
 * {@link TeammatesCoveringConsideration} for the risk half of that same judgment call.
 */
public final class FuseUrgencyConsideration implements Consideration {

    /** Ticks of fuse remaining at which urgency is already close to maximal. Placeholder. */
    static final double SATURATION_TICKS = 100.0;

    @Override
    public String name() {
        return "fuseUrgency";
    }

    @Override
    public double score(TacticalContext ctx, TacticalAction candidate) {
        BombState state = ctx.round().bomb().state();
        Integer fuseRemaining = switch (state) {
            case Planted planted -> planted.fuseTicksRemaining();
            case Defusing defusing -> defusing.fuseTicksRemaining();
            default -> null;
        };
        if (fuseRemaining == null) {
            return 0.0;
        }
        return StrictMath.exp(-fuseRemaining / SATURATION_TICKS);
    }
}
