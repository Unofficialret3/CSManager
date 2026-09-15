package io.github.unofficialret3.cssim.engine.ai;

import io.github.unofficialret3.cssim.engine.core.Disposition.DispositionAxis;
import io.github.unofficialret3.cssim.engine.core.Rng;
import io.github.unofficialret3.cssim.engine.map.ZoneId;

import java.util.ArrayList;
import java.util.List;

/**
 * Roadmap F6's core "stay put" rule: forbids one {@link ZoneObjective} action type
 * (e.g. {@link Hold}) whenever its target zone isn't the one this player is assigned to
 * (see {@link RoleAssignment#zone}) — an {@code Anchor}'s "don't rotate off your site,"
 * a {@code MapControlPlayer}'s "don't abandon mid," or similar, all the same rule type
 * with different (action, zone, axis) data, reusable purely via
 * {@code data/roles.json} — no new Java needed per role.
 *
 * <p>Not an unconditional filter: every match, whichever forbidden candidates remain
 * eligible after {@link #filterCandidates} is a draw against
 * {@link EffectiveDiscipline#disobeyChance}, governed by {@link #governedBy} — see that
 * class's doc and {@code DECISIONS.md} (2026-09-09, "F6, redesigned") for why this
 * can't be a hard gate. One RNG draw per forbidden candidate this rule considers, in
 * candidate-list order — deterministic for a given seed and round state, same
 * consumption discipline as F3's noise.
 *
 * @param actionName  the {@code TacticalAi}-internal name of the forbidden action type
 *                    (e.g. {@code "Hold"}, {@code "Push"})
 * @param governedBy  which {@link DispositionAxis} creates the temptation to disobey
 * @param invert      whether the *negative* pole of {@code governedBy} is what creates
 *                    the temptation, not the positive one — e.g. an {@code Anchor}
 *                    forbidding {@code Hold} elsewhere is tempted by positive
 *                    {@code AGGRESSION} ({@code invert = false}); see {@link ForbidRule}
 *                    for this rule type's own {@code invert = true} example instead —
 *                    every {@code data/roles.json} use of *this* type so far leaves
 *                    {@code invert} at its default
 */
public record ForbidElsewhereRule(String actionName, DispositionAxis governedBy, boolean invert) implements RoleRule {

    @Override
    public List<TacticalAction> filterCandidates(List<TacticalAction> candidates, RoleAssignment assignment, TacticalContext ctx, Rng rng) {
        if (assignment.zone().isEmpty()) {
            return candidates;
        }
        ZoneId pinnedZone = assignment.zone().get();
        List<TacticalAction> filtered = new ArrayList<>(candidates.size());
        for (TacticalAction candidate : candidates) {
            if (!isForbiddenElsewhere(candidate, pinnedZone)) {
                filtered.add(candidate);
                continue;
            }
            double axisValue = governedBy.valueOf(ctx.player().disposition());
            double pull = Math.max(0, invert ? -axisValue : axisValue);
            double pressure = TacticalAi.pressureOf(ctx.player(), ctx.round());
            double effectiveDiscipline = EffectiveDiscipline.effectiveDiscipline(ctx.player().attributes(), pressure);
            double disobeyChance = EffectiveDiscipline.disobeyChance(pull, effectiveDiscipline);
            if (rng.nextDouble() < disobeyChance) {
                filtered.add(candidate);
            }
        }
        return filtered;
    }

    private boolean isForbiddenElsewhere(TacticalAction candidate, ZoneId pinnedZone) {
        return TacticalAi.actionName(candidate).equals(actionName)
                && candidate instanceof ZoneObjective objective
                && !objective.zone().equals(pinnedZone);
    }
}
