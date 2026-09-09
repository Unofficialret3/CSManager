package io.github.unofficialret3.cssim.engine.ai;

import io.github.unofficialret3.cssim.engine.core.Player;
import io.github.unofficialret3.cssim.engine.perception.Perception;

/**
 * How under-committed {@code candidate}'s target zone currently is — higher when fewer
 * living teammates are already there, saturating as more pile in (roadmap F2). This is
 * what replaces F1's fixed alternating site assignment: with no hardcoded per-player
 * objective anymore, this consideration is what keeps a team from every member
 * independently converging on whichever single site otherwise scores best. Only
 * meaningful for {@link ZoneObjective} candidates ({@link Push}, {@link Hold});
 * returns a neutral score for anything else.
 */
public final class TeamBalanceConsideration implements Consideration {

    @Override
    public String name() {
        return "teamBalance";
    }

    @Override
    public double score(TacticalContext ctx, TacticalAction candidate) {
        if (!(candidate instanceof ZoneObjective objective)) {
            return 0.5;
        }
        long committed = 0;
        for (Player teammate : ctx.round().livingPlayers(ctx.player().side())) {
            if (teammate.id().equals(ctx.player().id())) {
                continue;
            }
            if (objective.zone().equals(Perception.zoneOf(ctx.map(), teammate))) {
                committed++;
            }
        }
        return 1.0 / (1 + committed);
    }
}
