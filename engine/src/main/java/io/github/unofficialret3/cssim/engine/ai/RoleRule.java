package io.github.unofficialret3.cssim.engine.ai;

import io.github.unofficialret3.cssim.engine.core.Rng;

import java.util.List;

/**
 * One rule inside a roadmap F6 {@link Role} — a small, composable piece of "core
 * behavior" for a round, not a scored vote. A {@code RoleRule} acts in two places,
 * both optional (default no-ops so a rule only needs to implement what it actually
 * does): {@link #filterCandidates} runs before any F2–F5 scoring, on the raw candidate
 * list {@code TacticalAi.candidatesFor} produced — nothing downstream (Considerations,
 * F3's noise, F4's hysteresis, F5's {@code DispositionBias}) needs to know a role
 * exists, since it only ever sees whatever candidate list results. {@link
 * #preferenceBonus} adds a {@code Discipline}-scaled nudge toward a role's intended
 * action, the same "additive bonus before argmax" shape {@code TacticalAi.STICKY_BONUS}
 * already uses for F4.
 *
 * <p>A rule that forbids something must never do so unconditionally — see
 * {@code DECISIONS.md}, 2026-09-09 ("F6, redesigned"), for why a personality-driven
 * disobedience chance is structural here, not optional: {@code RoleRule} only ever
 * narrows the tactical/positional candidate space, and must leave a real, if small,
 * chance for a strongly-leaning player's own nature to override it. It never touches
 * the engine's own safety-critical eligibility gates (damage-driven {@code Fallback},
 * bomb-timer-driven {@code Plant}/{@code Defuse}), which exist independently of any
 * role and are not this interface's concern.
 */
public interface RoleRule {

    /**
     * Filters or augments this decision's candidate list. Called once per
     * reconsideration, before any candidate is scored.
     *
     * @param candidates the candidates {@code TacticalAi.candidatesFor} produced (or a
     *                   previous rule already narrowed)
     * @param assignment this player's role assignment (the role plus any per-assignment
     *                   parameters, e.g. an anchored zone)
     * @param ctx        this decision's context
     * @param rng        the match's single RNG instance, for a rule's own disobedience
     *                   roll — consumed only if this rule actually needs one
     * @return the candidate list to score, same instance as {@code candidates} if this
     *         rule doesn't apply here
     */
    default List<TacticalAction> filterCandidates(List<TacticalAction> candidates, RoleAssignment assignment, TacticalContext ctx, Rng rng) {
        return candidates;
    }

    /**
     * A {@code Discipline}-scaled score bonus for one surviving candidate, added before
     * the argmax comparison in {@code TacticalAi.chooseAction} — {@code 0} for any
     * candidate this rule has no preference about.
     *
     * @param candidate  one of this decision's (already filtered) candidates
     * @param assignment this player's role assignment
     * @param ctx        this decision's context
     * @return the bonus to add to {@code candidate}'s score, {@code 0} if none applies
     */
    default double preferenceBonus(TacticalAction candidate, RoleAssignment assignment, TacticalContext ctx) {
        return 0.0;
    }
}
