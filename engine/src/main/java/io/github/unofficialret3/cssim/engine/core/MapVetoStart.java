package io.github.unofficialret3.cssim.engine.core;

import java.util.List;
import java.util.Objects;

/** One pending ban/pick step of the series veto script (J-07, roadmap J4 &#167;9).
 * @param stepIndex zero-based index into the resolved {@link VetoRules} script
 * @param actingTeam the persistent team that must respond
 * @param action {@link VetoAction#A_BAN}/{@link VetoAction#B_BAN}/{@link VetoAction#A_PICK}/{@link VetoAction#B_PICK}
 * @param remainingPool the maps still eligible to be chosen, in stable pool order
 */
public record MapVetoStart(int stepIndex, TeamId actingTeam, VetoAction action, List<io.github.unofficialret3.cssim.engine.map.MapId> remainingPool) implements DecisionPoint {
    /** Validates a pending step.
     * @throws NullPointerException if actingTeam, action, remainingPool or an element is null
     * @throws IllegalArgumentException if stepIndex is negative, action is {@link VetoAction#REMAINING}, or the pool is empty
     */
    public MapVetoStart {
        Objects.requireNonNull(actingTeam); Objects.requireNonNull(action);
        remainingPool = List.copyOf(remainingPool);
        if (stepIndex < 0) throw new IllegalArgumentException("Negative stepIndex");
        if (action == VetoAction.REMAINING) throw new IllegalArgumentException("REMAINING resolves automatically, never as a pending step");
        if (remainingPool.isEmpty()) throw new IllegalArgumentException("Empty remaining pool");
    }
}
