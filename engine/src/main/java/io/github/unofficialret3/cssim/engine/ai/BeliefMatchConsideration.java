package io.github.unofficialret3.cssim.engine.ai;

import io.github.unofficialret3.cssim.engine.core.Player;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import io.github.unofficialret3.cssim.engine.perception.BeliefState;
import io.github.unofficialret3.cssim.engine.perception.EnemyBelief;

import java.util.Optional;

/**
 * The strongest belief this player holds about any enemy being in {@code candidate}'s
 * target zone right now — {@code BeliefState.decayedConfidence} of the best-matching
 * belief, or {@code 0} if none matches (roadmap F2). Used by {@link Trade} (how
 * confident is the death-info belief this candidate's zone came from) and by
 * {@link Peek} (which of several neighboring zones actually has a lead worth checking —
 * this is what lets {@code TacticalAi} pick among multiple {@link Peek} candidates
 * instead of always taking the first neighbor). Generalized to any {@link
 * ZoneObjective} (roadmap F6 catalog, "Rotation" pass 1) so it also reads for
 * {@link Push}/{@link Hold}/{@link Rotate}/{@link Fallback} — "where do I expect the
 * enemy to be" is exactly the site-choice signal a CT's `Hold` decision needs, not just
 * {@link Trade}/{@link Peek}'s narrower cases; {@link Peek} keeps its own special case
 * ({@link Peek#intoZone()}, not a single {@code zone()}) since it isn't a
 * {@code ZoneObjective}. Returns {@code 0} for anything with no zone to read at all
 * ({@link Plant}, {@link Defuse}, {@link PickupBomb}, {@link Reposition}).
 */
public final class BeliefMatchConsideration implements Consideration {

    @Override
    public String name() {
        return "beliefMatch";
    }

    @Override
    public double score(TacticalContext ctx, TacticalAction candidate) {
        if (ctx.simulator() == null) {
            return 0.0;
        }
        ZoneId targetZone = switch (candidate) {
            case Peek peek -> peek.intoZone();
            case ZoneObjective objective -> objective.zone();
            default -> null;
        };
        if (targetZone == null) {
            return 0.0;
        }
        BeliefState beliefs = ctx.simulator().beliefStateOf(ctx.player().id());
        double gameSense = ctx.player().attributes().gameSense();
        double best = 0.0;
        for (Player enemy : ctx.round().players()) {
            if (enemy.side() == ctx.player().side()) {
                continue;
            }
            Optional<EnemyBelief> belief = beliefs.beliefAbout(enemy.id());
            if (belief.isPresent() && targetZone.equals(belief.get().lastKnownZone())) {
                best = Math.max(best, BeliefState.decayedConfidence(belief.get(), ctx.now(), gameSense));
            }
        }
        return best;
    }
}
