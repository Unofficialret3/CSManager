package io.github.unofficialret3.cssim.engine.ai;

import io.github.unofficialret3.cssim.engine.core.Disposition.DispositionAxis;
import io.github.unofficialret3.cssim.engine.core.Rng;

import java.util.ArrayList;
import java.util.List;

/**
 * {@link ForbidElsewhereRule}'s unconditional sibling: forbids one action type outright
 * — every candidate of {@link #actionName}, not just ones targeting the "wrong" zone —
 * for actions whose meaningful target isn't a fixed, pre-assignable zone at all (e.g.
 * {@link Trade}'s target is wherever a teammate's killer turns out to be, decided
 * per-death, not something a manager can pin in advance the way an {@code Anchor}'s
 * site can). A {@code Lurker}'s "don't trade" is the motivating case: {@code Trade}
 * still {@code implements} {@link ZoneObjective} (it has a zone, the believed killer's
 * position), but that zone is never known at assignment time, so
 * {@link ForbidElsewhereRule}'s "except at the assigned zone" framing doesn't fit —
 * roadmap H4's real production case: {@code data/roles.json}'s {@code Lurker} forbids
 * {@link ThrowSmoke}/{@link ThrowFlash} outright (conditionally, via
 * {@link ConditionalRule} + {@link AlreadyEngaged}), not "except at some assigned
 * throw zone" — there is no such zone to assign in the first place.
 *
 * <p>Same disobedience treatment as {@link ForbidElsewhereRule} — see
 * {@link EffectiveDiscipline#disobeyChance} and {@code DECISIONS.md} (2026-09-09,
 * "F6, redesigned") for why an unconditional-sounding rule still isn't a hard gate.
 *
 * @param actionName the {@code TacticalAi}-internal name of the forbidden action type
 * @param governedBy which {@link DispositionAxis} creates the temptation to disobey
 * @param invert     whether the *negative* pole of {@code governedBy} creates the
 *                   temptation instead of the positive one — {@code data/roles.json}'s
 *                   {@code Lurker} forbids {@link ThrowSmoke}/{@link ThrowFlash} tempted
 *                   by *negative* {@code UTILITY_FOCUS} (the team-setup-leaning pole:
 *                   a player who cares more about the team is more tempted to throw for
 *                   it even while told to stay hidden), so {@code invert = true} there —
 *                   this project's first production use of {@code invert = true} on
 *                   this rule type
 */
public record ForbidRule(String actionName, DispositionAxis governedBy, boolean invert) implements RoleRule {

    @Override
    public List<TacticalAction> filterCandidates(List<TacticalAction> candidates, RoleAssignment assignment, TacticalContext ctx, Rng rng) {
        List<TacticalAction> filtered = new ArrayList<>(candidates.size());
        for (TacticalAction candidate : candidates) {
            if (!TacticalAi.actionName(candidate).equals(actionName)) {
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
}
