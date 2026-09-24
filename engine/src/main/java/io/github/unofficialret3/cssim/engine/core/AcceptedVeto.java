package io.github.unofficialret3.cssim.engine.core;

import io.github.unofficialret3.cssim.engine.map.MapId;
import java.util.Objects;

/** One committed ban/pick step, in script order (J-07, roadmap J4 &#167;9).
 * @param stepIndex the veto script index this step resolved
 * @param team persistent acting team
 * @param action the resolved ban/pick action
 * @param map the resolved map; prices/legality already validated against the remaining pool
 * @param origin whether this came from the cached recommendation or an explicit override;
 *               replay always reexecutes the resolved {@code map} directly
 */
public record AcceptedVeto(int stepIndex, TeamId team, VetoAction action, MapId map, AcceptedPurchases.Origin origin) {
    /** Validates shape.
     * @throws NullPointerException if a reference argument is null
     * @throws IllegalArgumentException if stepIndex is negative or action is {@link VetoAction#REMAINING}
     */
    public AcceptedVeto {
        Objects.requireNonNull(team); Objects.requireNonNull(action); Objects.requireNonNull(map); Objects.requireNonNull(origin);
        if (stepIndex < 0) throw new IllegalArgumentException("Negative stepIndex");
        if (action == VetoAction.REMAINING) throw new IllegalArgumentException("REMAINING is not a committed step");
    }
}
