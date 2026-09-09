package io.github.unofficialret3.cssim.engine.ai;

/**
 * Roadmap F6's reinforcing counterpart to {@link ForbidElsewhereRule}: adds a
 * {@code Discipline}-scaled bonus to one {@link ZoneObjective} action type when it
 * targets this player's assigned zone (see {@link RoleAssignment#zone}) — the same
 * "additive bonus before argmax" shape {@code TacticalAi.STICKY_BONUS} already proved
 * out for F4. Unlike {@link ForbidElsewhereRule}, this never removes anything; it only
 * makes the intended action easier to win among whatever candidates survived filtering.
 *
 * @param actionName the {@code TacticalAi}-internal name of the preferred action type
 * @param maxBonus   the bonus at {@code effectiveDiscipline = 100}; scales down linearly
 *                   toward {@code 0} as effective Discipline falls, so an undisciplined
 *                   player gets no artificial push toward the assignment at all
 */
public record PreferZoneRule(String actionName, double maxBonus) implements RoleRule {

    @Override
    public double preferenceBonus(TacticalAction candidate, RoleAssignment assignment, TacticalContext ctx) {
        if (assignment.zone().isEmpty() || !TacticalAi.actionName(candidate).equals(actionName)) {
            return 0.0;
        }
        if (!(candidate instanceof ZoneObjective objective) || !objective.zone().equals(assignment.zone().get())) {
            return 0.0;
        }
        double pressure = TacticalAi.pressureOf(ctx.player(), ctx.round());
        double effectiveDiscipline = EffectiveDiscipline.effectiveDiscipline(ctx.player().attributes(), pressure);
        return maxBonus * (effectiveDiscipline / 100.0);
    }
}
