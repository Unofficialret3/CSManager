package io.github.unofficialret3.cssim.engine.ai;

/**
 * How outnumbered this player's team currently is (roadmap H4) — directly reuses
 * {@link TacticalAi#pressureOf}, the same "Druck" proxy roadmap F3 already reads for
 * decision noise. Higher when badly outnumbered, {@code 0} at even numbers or better:
 * the motivating case is a lone anchor who should throw a smoke to buy time when three
 * enemies are bearing down, not before.
 */
public final class PressureConsideration implements Consideration {

    @Override
    public String name() {
        return "pressure";
    }

    @Override
    public double score(TacticalContext ctx, TacticalAction candidate) {
        return TacticalAi.pressureOf(ctx.player(), ctx.round());
    }
}
