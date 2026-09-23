package io.github.unofficialret3.cssim.engine.core;
import java.util.Objects;
/** Canonical tactical execution diagnostics; debug consumers must not expose opponent choices in playable views.
 * @param tickIndex simulated tick
 * @param side owning side
 * @param player recipient, or null for team-level facts
 * @param kind structured outcome
 * @param detail stable human-readable context
 */
public record TacticEvent(int tickIndex, Side side, PlayerId player, Kind kind, String detail) implements Event {
    /** Tactical reasons are outcomes, not additional obedience draws. */
    public enum Kind {
        /** Accepted plan and recommendation reasons. */
        SELECTED,
        /** Call waiting for delivery. */
        CALL_ISSUED,
        /** Received phase becomes effective. */
        CALL_DELIVERED,
        /** No positive local opportunity for the request. */
        UTILITY_INFEASIBLE,
        /** Requested grenade is exhausted. */
        UTILITY_NO_INVENTORY,
        /** Legal request lost the existing score comparison. */
        UTILITY_DELAYED,
        /** Existing role rules removed the request. */
        UTILITY_DECLINED,
        /** Actual requested throw. */
        UTILITY_THROWN,
        /** Actual requested bloom or detonation. */
        UTILITY_EFFECT,
        /** Pending request was cancelled. */
        REQUEST_CANCELLED
    }
    /** Validates required diagnostic data.
     * @throws NullPointerException for null team, kind or detail
     */
    public TacticEvent { Objects.requireNonNull(side); Objects.requireNonNull(kind); Objects.requireNonNull(detail); }
}
