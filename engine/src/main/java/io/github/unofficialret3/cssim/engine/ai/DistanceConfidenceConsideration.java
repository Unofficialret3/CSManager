package io.github.unofficialret3.cssim.engine.ai;

import io.github.unofficialret3.cssim.engine.map.Position;

/**
 * How close {@code candidate}'s target zone is — higher for a nearer zone center,
 * saturating smoothly rather than scaling linearly (the same exponential-saturation
 * shape as {@code engine.combat.DuelModel}'s own distance curve). Only meaningful for
 * {@link ZoneObjective} candidates ({@link Push}, {@link Hold}, {@link Fallback},
 * {@link Trade}); returns a neutral score for anything else.
 */
public final class DistanceConfidenceConsideration implements Consideration {

    /** Game units at which distance stops mattering much. Placeholder, unsourced. */
    static final double SATURATION_UNITS = 400.0;

    @Override
    public String name() {
        return "distanceConfidence";
    }

    @Override
    public double score(TacticalContext ctx, TacticalAction candidate) {
        if (!(candidate instanceof ZoneObjective objective)) {
            return 0.5;
        }
        Position from = ctx.player().mover().position();
        Position to = ctx.map().zoneCenter(objective.zone());
        double distance = StrictMath.hypot(from.x() - to.x(), from.y() - to.y());
        return StrictMath.exp(-distance / SATURATION_UNITS);
    }
}
