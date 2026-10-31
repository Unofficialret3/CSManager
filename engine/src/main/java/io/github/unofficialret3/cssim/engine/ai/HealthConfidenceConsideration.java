package io.github.unofficialret3.cssim.engine.ai;

import io.github.unofficialret3.cssim.engine.core.Player;

/**
 * How confident this player's own health makes them to act right now — high while
 * healthy, falling off sharply only once badly hurt (roadmap F2). Used by actions that
 * commit the player to risk or a fixed animation ({@link Push}, {@link Hold},
 * {@link Trade}, {@link Plant}, {@link Defuse}, {@link PickupBomb}); see
 * {@link HealthUrgencyConsideration} for the inverse, used by {@link Fallback}.
 */
public final class HealthConfidenceConsideration implements Consideration {

    @Override
    public String name() {
        return "healthConfidence";
    }

    @Override
    public double score(TacticalContext ctx, TacticalAction candidate) {
        double missingFraction = 1 - ctx.player().health() / Player.FULL_HEALTH;
        return 1 - StrictMath.pow(missingFraction, 2);
    }
}
