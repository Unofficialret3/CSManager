package io.github.unofficialret3.cssim.engine.ai;

import io.github.unofficialret3.cssim.engine.core.BombState;
import io.github.unofficialret3.cssim.engine.core.Defusing;
import io.github.unofficialret3.cssim.engine.core.Planted;
import io.github.unofficialret3.cssim.engine.core.Player;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import io.github.unofficialret3.cssim.engine.perception.Perception;

/**
 * How many living teammates are in the bomb's site zone right now — higher with more,
 * saturating rather than scaling linearly (roadmap F2). Used by {@link Defuse}: the
 * risk half of "can I safely commit to 10 uninterruptible seconds," alongside
 * {@link ThreatAbsenceConsideration}'s read on whether an unseen enemy is likely still
 * around — this is what makes holding an angle instead of instantly defusing (a fake
 * defuse) a real, distinguishable option rather than always losing to the fuse.
 */
public final class TeammatesCoveringConsideration implements Consideration {

    @Override
    public String name() {
        return "teammatesCovering";
    }

    @Override
    public double score(TacticalContext ctx, TacticalAction candidate) {
        BombState state = ctx.round().bomb().state();
        ZoneId site = switch (state) {
            case Planted planted -> planted.site();
            case Defusing defusing -> defusing.site();
            default -> null;
        };
        if (site == null) {
            return 0.5;
        }
        long covering = 0;
        for (Player teammate : ctx.round().livingPlayers(ctx.player().side())) {
            if (teammate.id().equals(ctx.player().id())) {
                continue;
            }
            if (site.equals(Perception.zoneOf(ctx.map(), teammate))) {
                covering++;
            }
        }
        return 1.0 - 1.0 / (1 + covering);
    }
}
