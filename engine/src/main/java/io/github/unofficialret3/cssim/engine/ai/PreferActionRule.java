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
 * @param actionName the {@code TacticalAi}-internal name of the preferred action type
 * @param maxBonus   the bonus at {@code effectiveDiscipline = 100}; scales down linearly
 *                   toward {@code 0} as effective Discipline falls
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
