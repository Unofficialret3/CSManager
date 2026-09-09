package io.github.unofficialret3.cssim.engine.ai;

/**
 * A round-state predicate a {@link ConditionalRule} gates a {@link RoleRule} behind
 * (roadmap F6 catalog, bucket 2) — the missing piece bucket-1 Considerations and the
 * flat forbid/prefer rule types can't cover: "this restriction/preference only applies
 * while X is true," not just "how strongly does personality push against it." An
 * {@code Anchor}'s "don't rotate off site" should stop applying once the bomb is
 * confirmed elsewhere ({@link BombPlantedElsewhere}); an {@code Entry}'s extra push
 * motivation should only kick in when actually backed up
 * ({@link TeammatesNearby}) — neither is a personality trait, both are facts about
 * the round right now.
 */
public interface RoundCondition {

    /**
     * Whether this condition currently holds.
     *
     * @param ctx        this decision's context
     * @param assignment the role assignment the gated rule belongs to (conditions that
     *                   care about the assigned zone, like {@link BombPlantedElsewhere},
     *                   read it from here)
     * @return {@code true} if the gated rule should run this decision
     */
    boolean holds(TacticalContext ctx, RoleAssignment assignment);

    /**
     * The opposite condition — e.g. "only forbid rotating away *while* the bomb isn't
     * confirmed elsewhere" is {@code new BombPlantedElsewhere().negate()}.
     *
     * @return a condition that holds exactly when this one doesn't
     */
    default RoundCondition negate() {
        return (ctx, assignment) -> !holds(ctx, assignment);
    }
}
