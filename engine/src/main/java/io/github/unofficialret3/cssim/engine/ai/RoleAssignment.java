package io.github.unofficialret3.cssim.engine.ai;

import io.github.unofficialret3.cssim.engine.map.ZoneId;

import java.util.Objects;
import java.util.Optional;

/**
 * One player's role for one round/side (roadmap F6, F-A: "Zuweisung pro Runde/Seite...
 * sofort, vom IGL/Manager") — a {@link Role} plus whatever per-assignment parameters its
 * rules need, e.g. which zone an {@code Anchor} covers. Deliberately not attached to
 * {@code Player} itself: every round already rebuilds its player list fresh
 * ({@code BatchRunner}/{@code LiveRound}), so this is just another
 * {@code TacticalAi} constructor input, like {@code AiWeights} — no new mutability
 * needed, and no assumption yet about who decides it (today: batch/viewer/tests
 * directly; later: {@code I6}'s IGL-AI).
 *
 * @param role the assigned role
 * @param zone the role-relevant zone, if this role's rules need one (e.g. an
 *             {@code Anchor}'s covered site); {@link Optional#empty()} for roles that
 *             don't pin a zone
 */
public record RoleAssignment(Role role, Optional<ZoneId> zone) {

    /**
     * Validates an assignment.
     *
     * @throws NullPointerException if either argument is null
     */
    public RoleAssignment {
        Objects.requireNonNull(role, "role");
        Objects.requireNonNull(zone, "zone");
    }

    /**
     * Convenience for a zone-pinned role.
     *
     * @param role the assigned role
     * @param zone the role-relevant zone
     * @return the assignment
     */
    public static RoleAssignment pinnedTo(Role role, ZoneId zone) {
        return new RoleAssignment(role, Optional.of(zone));
    }
}
