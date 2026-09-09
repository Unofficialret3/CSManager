package io.github.unofficialret3.cssim.engine.ai;

import io.github.unofficialret3.cssim.engine.core.Player;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import io.github.unofficialret3.cssim.engine.perception.Perception;

/**
 * How many living teammates are in this player's own current zone right now — higher
 * with more, saturating rather than scaling linearly (roadmap F2). Used by
 * {@link PickupBomb}: directly answers the user's own example — grabbing a dropped
 * bomb is only good if it actually reaches the team's next push; a player with no
 * teammates nearby (about to lurk alone) scores this low, so their own default
 * {@link Push}/{@link Hold} can beat grabbing the bomb instead of it being an automatic
 * win just for being the nearest T. Also used by {@link Push} itself (roadmap F6
 * catalog, bucket 1): "am I backed up right now, before committing to push" — the same
 * "teammates nearby" read the {@code Entry} role's own preference bonus builds on top
 * of; see {@code DECISIONS.md}, 2026-09-10.
 */
public final class TeamCommitmentConsideration implements Consideration {

    @Override
    public String name() {
        return "teamCommitment";
    }

    @Override
    public double score(TacticalContext ctx, TacticalAction candidate) {
        ZoneId myZone = Perception.zoneOf(ctx.map(), ctx.player());
        if (myZone == null) {
            return 0.0;
        }
        long nearby = 0;
        for (Player teammate : ctx.round().livingPlayers(ctx.player().side())) {
            if (teammate.id().equals(ctx.player().id())) {
                continue;
            }
            if (myZone.equals(Perception.zoneOf(ctx.map(), teammate))) {
                nearby++;
            }
        }
        return 1.0 - 1.0 / (1 + nearby);
    }
}
