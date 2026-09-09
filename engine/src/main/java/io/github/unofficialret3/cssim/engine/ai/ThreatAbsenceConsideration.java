package io.github.unofficialret3.cssim.engine.ai;

import io.github.unofficialret3.cssim.engine.core.Player;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import io.github.unofficialret3.cssim.engine.perception.BeliefState;
import io.github.unofficialret3.cssim.engine.perception.EnemyBelief;
import io.github.unofficialret3.cssim.engine.perception.Perception;

import java.util.Optional;

/**
 * How clear this player's current zone looks — {@code 1 -} the strongest belief that
 * places an enemy right here, right now (roadmap F2). Used by {@link Plant} ("is this
 * site actually clear, or am I about to commit to a 3.2-second animation blind") and
 * {@link Defuse} ("is anyone still around to interrupt me") — directly answers the
 * "should I clear the site first" judgment call the user raised, rather than planting
 * or defusing the instant it's legal.
 */
public final class ThreatAbsenceConsideration implements Consideration {

    @Override
    public String name() {
        return "threatAbsence";
    }

    @Override
    public double score(TacticalContext ctx, TacticalAction candidate) {
        if (ctx.simulator() == null) {
            return 0.5;
        }
        ZoneId myZone = Perception.zoneOf(ctx.map(), ctx.player());
        if (myZone == null) {
            return 0.5;
        }
        BeliefState beliefs = ctx.simulator().beliefStateOf(ctx.player().id());
        double gameSense = ctx.player().attributes().gameSense();
        double strongestThreat = 0.0;
        for (Player enemy : ctx.round().players()) {
            if (enemy.side() == ctx.player().side()) {
                continue;
            }
            Optional<EnemyBelief> belief = beliefs.beliefAbout(enemy.id());
            if (belief.isPresent() && myZone.equals(belief.get().lastKnownZone())) {
                strongestThreat = Math.max(strongestThreat, BeliefState.decayedConfidence(belief.get(), ctx.now(), gameSense));
            }
        }
        return 1.0 - strongestThreat;
    }
}
