package io.github.unofficialret3.cssim.engine.ai;

import io.github.unofficialret3.cssim.engine.core.Player;
import io.github.unofficialret3.cssim.engine.core.PlayerId;
import io.github.unofficialret3.cssim.engine.core.Side;

import java.util.List;

/**
 * How little this player currently knows about the enemy team — directly wires up
 * {@code BeliefState.stillUnaccounted}, built in E4 and deliberately left unconsumed
 * until a real decision existed to feed it (roadmap F2). Used by {@link Peek}: high
 * when almost nobody is confidently tracked, low once most of the enemy team is
 * accounted for.
 */
public final class InformationUrgencyConsideration implements Consideration {

    @Override
    public String name() {
        return "informationUrgency";
    }

    @Override
    public double score(TacticalContext ctx, TacticalAction candidate) {
        if (ctx.simulator() == null) {
            return 0.5;
        }
        Side opposingSide = ctx.player().side() == Side.T ? Side.CT : Side.T;
        List<PlayerId> aliveEnemyIds = ctx.round().livingPlayers(opposingSide).stream().map(Player::id).toList();
        if (aliveEnemyIds.isEmpty()) {
            return 0.0;
        }
        double unaccounted = ctx.simulator().beliefStateOf(ctx.player().id())
                .stillUnaccounted(aliveEnemyIds, ctx.now(), ctx.player().attributes().gameSense());
        unaccounted = MapKnowledgeInference.unaccounted(unaccounted, aliveEnemyIds.size(),
                ctx.simulator().mapKnowledgeOf(ctx.player().id()));
        return unaccounted / aliveEnemyIds.size();
    }
}
