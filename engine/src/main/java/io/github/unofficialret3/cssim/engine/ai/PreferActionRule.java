package io.github.unofficialret3.cssim.engine.ai;

/**
 * {@link PreferZoneRule}'s unconditional sibling: a {@code Discipline}-scaled bonus for
 * every candidate of {@link #actionName}, regardless of target zone — for actions whose
 * value isn't about a specific place (a {@code Support}'s "trade for your teammate
 * whenever it happens" preference, not "trade, but only at this one zone"). See
 * {@link ForbidRule}'s doc for why {@link Trade} specifically needs this instead of the
 * zone-pinned {@link PreferZoneRule}: its target zone is only known once a teammate
 * actually dies, never at assignment time.
 *
 * <p>{@code maxBonus} may be negative — a <em>discouragement</em>, not just a
 * preference: {@code Anchor}'s {@code preferAction Peek -0.2} (roadmap F6 catalog,
 * "Anchor, role-by-role pass 1") reads as "a disciplined Anchor barely peeks at all,"
 * scaling toward {@code 0} (no discouragement, normal scoring) exactly the same way a
 * positive bonus scales toward {@code 0} for an undisciplined player — same field,
 * same formula, opposite sign is all "prefer" vs. "discourage" costs.
 *
 * @param actionName the {@code TacticalAi}-internal name of the preferred (or
 *                   discouraged, if negative) action type
 * @param maxBonus   the bonus (or, if negative, penalty) at
 *                   {@code effectiveDiscipline = 100}; scales toward {@code 0} as
 *                   effective Discipline falls, regardless of sign
 */
public record PreferActionRule(String actionName, double maxBonus) implements RoleRule {

    @Override
    public double preferenceBonus(TacticalAction candidate, RoleAssignment assignment, TacticalContext ctx) {
        if (!TacticalAi.actionName(candidate).equals(actionName)) {
            return 0.0;
        }
        double pressure = TacticalAi.pressureOf(ctx.player(), ctx.round());
        double effectiveDiscipline = EffectiveDiscipline.effectiveDiscipline(ctx.player().attributes(), pressure);
        return maxBonus * (effectiveDiscipline / 100.0);
    }
}
