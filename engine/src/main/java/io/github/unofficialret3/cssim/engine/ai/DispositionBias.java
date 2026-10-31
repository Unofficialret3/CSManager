package io.github.unofficialret3.cssim.engine.ai;

import io.github.unofficialret3.cssim.engine.core.Disposition;

/**
 * Roadmap F5's {@code dispositionBias} — the left half of F6's eventual
 * {@code finalWeights = lerp(dispositionBias, roleTarget, effectiveDiscipline)}
 * (roadmap F-B). Until a {@code Role}/{@code Discipline} exist to lerp against, a
 * player's effective per-(action, consideration) weight in {@link TacticalAi#score} is
 * just this bias applied directly to the shared {@code data/ai_weights.json} baseline:
 * {@link #effectiveWeight} multiplies the baseline by {@code exp(axisValue * STRENGTH)}
 * for a small, deliberately curated set of (action, consideration) cells — not every
 * cell, and never uniformly across one action's whole weight row. Scaling every one of
 * an action's considerations by the same constant would have no effect at all: {@link
 * TacticalAi#score} is a <em>normalized</em> weighted geometric mean, so a uniform
 * per-action multiplier cancels between the numerator and {@code totalWeight}. Only a
 * <em>non-uniform</em> shift in an action's own considerations relative to each other
 * changes anything — which cell each axis biases, and in which direction, is this
 * class's actual design content, same placeholder status as every hand-picked constant
 * in {@code ai_weights.json} itself (unsourced, pending Block D6/G3).
 *
 * <p>Chosen cells, one clean story each rather than a full grid: {@code aggression}
 * biases {@code distanceConfidence} oppositely for {@link Push} (a push-leaning player's
 * decision to advance is driven more by "am I close enough to just go") versus
 * {@link Hold}/{@link Fallback} (a hold-leaning player's decision to stay back is driven
 * less by exact proximity — safety-first, not opportunistic); {@code independence}
 * biases {@link Peek}'s {@code informationUrgency} and {@link Reposition}'s
 * {@code boredom} positively (a solo-leaning player acts on its own initiative more
 * readily) and {@link Trade}'s {@code beliefMatch} negatively (less eager to divert for
 * a teammate); {@code utilityFocus} biases {@link PickupBomb}'s {@code teamCommitment},
 * {@link Defuse}'s {@code teammatesCovering}, and — roadmap H4 — {@link ThrowSmoke}'s
 * and {@link ThrowFlash}'s own {@code teamCommitment} all toward the team-setup pole (a
 * support-leaning player weighs "does this actually serve the team" more heavily before
 * fetching the bomb, committing to a defuse, or spending one of a round's few throws).
 * The class doc above once called Block H's utility decisions "a much more natural,
 * stronger future home for this axis than anything available" before H4 existed — this
 * is that follow-through, not a new design.
 */
final class DispositionBias {

    /** How strongly a fully-leaned axis ({@code ±1}) scales a biased cell's weight —
     *  {@code exp(±STRENGTH)}, roughly a 2×/0.5× swing at the extremes. Placeholder,
     *  unsourced, same status as every constant in {@code ai_weights.json} itself. */
    static final double STRENGTH = 0.7;

    private DispositionBias() {
    }

    /**
     * Computes one player's effective weight for one (action, consideration) pair: the
     * shared {@code base} weight from {@code data/ai_weights.json}, scaled by this
     * player's {@link Disposition} where a bias cell applies. A weight that's already
     * zero or negative (this consideration doesn't count toward this action at all)
     * stays exactly that — bias never turns an excluded consideration on.
     *
     * @param base              the match's shared weights
     * @param actionName        the candidate's action name, as {@code TacticalAi}
     *                          names it
     * @param considerationName the {@link Consideration}'s name
     * @param disposition       the scored player's disposition
     * @return the effective weight to use in {@link TacticalAi#score}
     */
    static double effectiveWeight(AiWeights base, String actionName, String considerationName, Disposition disposition) {
        double baseWeight = base.weight(actionName, considerationName);
        if (baseWeight <= 0) {
            return baseWeight;
        }
        double axisValue = biasAxisValue(actionName, considerationName, disposition);
        return axisValue == 0 ? baseWeight : baseWeight * StrictMath.exp(axisValue * STRENGTH);
    }

    /** The signed axis value driving one cell's bias, or {@code 0} for every
     *  cell not deliberately chosen (see the class doc for why these eight and not more). */
    private static double biasAxisValue(String actionName, String considerationName, Disposition d) {
        String cell = actionName + ":" + considerationName;
        return switch (cell) {
            case "Push:distanceConfidence" -> d.aggression();
            case "Hold:distanceConfidence" -> -d.aggression();
            case "Fallback:distanceConfidence" -> -d.aggression();
            case "Peek:informationUrgency" -> d.independence();
            case "Reposition:boredom" -> d.independence();
            case "Trade:beliefMatch" -> -d.independence();
            case "PickupBomb:teamCommitment" -> -d.utilityFocus();
            case "Defuse:teammatesCovering" -> -d.utilityFocus();
            case "ThrowSmoke:teamCommitment" -> -d.utilityFocus();
            case "ThrowFlash:teamCommitment" -> -d.utilityFocus();
            default -> 0.0;
        };
    }
}
