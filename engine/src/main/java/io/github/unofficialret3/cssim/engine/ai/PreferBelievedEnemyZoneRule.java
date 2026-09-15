package io.github.unofficialret3.cssim.engine.ai;

/**
 * Roadmap F6 catalog's "Rotation" pass 1: a {@code Discipline}-scaled reinforcement of
 * wherever this player already believes the enemy to be, for one {@link ZoneObjective}
 * action type — reuses {@link BeliefMatchConsideration} directly (no duplicated belief-
 * reading logic) rather than a from-scratch signal, the same "generic Consideration
 * plus a role-level reinforcement on top" layering as {@code Entry}'s {@code Push}
 * preference over {@code TeamCommitmentConsideration}. Deliberately not about which
 * site has fewer defenders ({@code TeamBalanceConsideration}, already read generically
 * by every player) — a Rotation player goes where he expects the enemy, which is a
 * belief question, not a headcount one.
 *
 * @param actionName the {@code TacticalAi}-internal name of the reinforced action type
 * @param maxBonus   the bonus at {@code effectiveDiscipline = 100} <em>and</em> a
 *                   maximal ({@code 1.0}) belief-match reading; scales down with either
 *                   falling Discipline or a weaker/absent belief, whichever is lower
 */
public record PreferBelievedEnemyZoneRule(String actionName, double maxBonus) implements RoleRule {

    private static final Consideration BELIEF_MATCH = new BeliefMatchConsideration();

    @Override
    public double preferenceBonus(TacticalAction candidate, RoleAssignment assignment, TacticalContext ctx) {
        if (!TacticalAi.actionName(candidate).equals(actionName)) {
            return 0.0;
        }
        double beliefFactor = BELIEF_MATCH.score(ctx, candidate);
        double pressure = TacticalAi.pressureOf(ctx.player(), ctx.round());
        double effectiveDiscipline = EffectiveDiscipline.effectiveDiscipline(ctx.player().attributes(), pressure);
        return maxBonus * beliefFactor * (effectiveDiscipline / 100.0);
    }
}
