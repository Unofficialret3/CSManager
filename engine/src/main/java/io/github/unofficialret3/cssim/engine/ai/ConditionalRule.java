package io.github.unofficialret3.cssim.engine.ai;

import io.github.unofficialret3.cssim.engine.core.Rng;

import java.util.List;

/**
 * Gates any {@link RoleRule} behind a {@link RoundCondition} (roadmap F6 catalog,
 * bucket 2) — a decorator, not a fifth rule type with its own forbid/prefer logic, so
 * it composes with every existing and future {@link RoleRule} for free. When the
 * condition doesn't hold, this is a complete no-op: candidates pass through unfiltered,
 * no bonus is added — exactly as if the wrapped rule weren't in the role at all.
 *
 * @param condition the gate
 * @param rule      the rule to apply only while {@code condition} holds
 */
public record ConditionalRule(RoundCondition condition, RoleRule rule) implements RoleRule {

    @Override
    public List<TacticalAction> filterCandidates(List<TacticalAction> candidates, RoleAssignment assignment, TacticalContext ctx, Rng rng) {
        return condition.holds(ctx, assignment) ? rule.filterCandidates(candidates, assignment, ctx, rng) : candidates;
    }

    @Override
    public double preferenceBonus(TacticalAction candidate, RoleAssignment assignment, TacticalContext ctx) {
        return condition.holds(ctx, assignment) ? rule.preferenceBonus(candidate, assignment, ctx) : 0.0;
    }
}
