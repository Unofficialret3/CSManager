package io.github.unofficialret3.cssim.engine.ai;

import io.github.unofficialret3.cssim.engine.core.Player;

/**
 * How urgently this player's own health argues for retreating right now — the inverse
 * of {@link HealthConfidenceConsideration}, low while healthy and rising sharply only
 * once badly hurt (roadmap F2). Used by {@link Fallback}.
 */
public final class HealthUrgencyConsideration implements Consideration {

    @Override
    public String name() {
        return "healthUrgency";
    }

    @Override
    public double score(TacticalContext ctx, TacticalAction candidate) {
        double missingFraction = 1 - ctx.player().health() / Player.FULL_HEALTH;
        return StrictMath.pow(missingFraction, 2);
    }
}
