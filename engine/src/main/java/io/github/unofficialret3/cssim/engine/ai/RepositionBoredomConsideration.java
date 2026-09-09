package io.github.unofficialret3.cssim.engine.ai;

/**
 * A fixed, neutral score for {@link Reposition} (roadmap F2) — cosmetic idle variation,
 * not a real tactical judgment, so its shape is deliberately flat rather than reading
 * any game state. {@code TacticalAi} already gates {@link Reposition}'s *eligibility*
 * on a cooldown and on there being nowhere better to be, so this consideration's only
 * job is to give it a small, tunable weight in {@code ai_weights.json} rather than
 * always losing outright to every other eligible candidate.
 */
public final class RepositionBoredomConsideration implements Consideration {

    @Override
    public String name() {
        return "boredom";
    }

    @Override
    public double score(TacticalContext ctx, TacticalAction candidate) {
        return 0.5;
    }
}
