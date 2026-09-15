package io.github.unofficialret3.cssim.engine.ai;

/**
 * Whether this player currently has a live combat target (roadmap H4) — the gate
 * behind {@code Lurker}'s "don't throw utility when unknown" rule: a lurker's whole
 * value is staying undetected, so throwing a smoke/flash (which reveals a rough
 * position) is only worth it once a fight has already given them away. {@code false}
 * with no {@link TacticalContext#simulator()} attached (no way to know, so assume not
 * yet engaged — the conservative default for a stealth-preserving rule).
 */
public final class AlreadyEngaged implements RoundCondition {

    @Override
    public boolean holds(TacticalContext ctx, RoleAssignment assignment) {
        return ctx.simulator() != null && ctx.simulator().combatStatusOf(ctx.player().id()).target() != null;
    }
}
