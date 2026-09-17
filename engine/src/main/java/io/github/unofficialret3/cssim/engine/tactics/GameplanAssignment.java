package io.github.unofficialret3.cssim.engine.tactics;

import io.github.unofficialret3.cssim.engine.core.PlayerId;
import io.github.unofficialret3.cssim.engine.map.ZoneId;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * A {@link GameplanDefinition} bound to five real players, in slot order (roadmap I,
 * §6.1's "fixed assignment" — no auto-assignment search exists before Block I's P5).
 *
 * <p>This type does not validate that {@code plan.side()} matches the actual
 * {@link io.github.unofficialret3.cssim.engine.core.Side} of the bound players — that
 * check, when needed, belongs to whichever future slice (Block I's P5) auto-binds
 * players to slots.
 *
 * @param plan         the gameplan being run
 * @param playerBySlot one distinct player per slot, in the same order as {@link
 *                     GameplanDefinition#slots()}
 */
public record GameplanAssignment(GameplanDefinition plan, List<PlayerId> playerBySlot) {

    /**
     * Validates and defensively copies an assignment.
     *
     * @throws NullPointerException     if either argument, or any element of {@code
     *                                   playerBySlot}, is null
     * @throws IllegalArgumentException if {@code playerBySlot}'s size does not match
     *                                   {@code plan}'s slot count, or contains a
     *                                   duplicate player
     */
    public GameplanAssignment {
        Objects.requireNonNull(plan, "plan");
        playerBySlot = List.copyOf(Objects.requireNonNull(playerBySlot, "playerBySlot"));
        if (playerBySlot.size() != plan.slots().size()) {
            throw new IllegalArgumentException("playerBySlot must have one entry per slot, got "
                    + playerBySlot.size() + " for " + plan.slots().size() + " slots");
        }
        for (int i = 0; i < playerBySlot.size(); i++) {
            for (int j = 0; j < i; j++) {
                if (playerBySlot.get(i).equals(playerBySlot.get(j))) {
                    throw new IllegalArgumentException("Duplicate player in playerBySlot: " + playerBySlot.get(i));
                }
            }
        }
    }

    /**
     * Resolves this assignment's per-slot zone objectives to the players filling them.
     * Lookup-only: iteration order is not guaranteed stable, do not rely on it.
     *
     * @return an immutable map from player to their assigned zone objective
     */
    public Map<PlayerId, ZoneId> zoneObjectivesByPlayer() {
        Map<PlayerId, ZoneId> result = new LinkedHashMap<>();
        for (int i = 0; i < playerBySlot.size(); i++) {
            result.put(playerBySlot.get(i), plan.slots().get(i).zoneObjective());
        }
        return Map.copyOf(result);
    }

    /**
     * Resolves this assignment's per-slot utility objectives to the players filling
     * them, for slots that have one. Lookup-only: iteration order is not guaranteed
     * stable, do not rely on it.
     *
     * @return an immutable map from player to their assigned utility objective; a
     *         player whose slot has none is absent, not mapped to {@code null}
     */
    public Map<PlayerId, UtilityObjective> utilityObjectivesByPlayer() {
        Map<PlayerId, UtilityObjective> result = new LinkedHashMap<>();
        for (int i = 0; i < playerBySlot.size(); i++) {
            int slotIndex = i;
            plan.slots().get(slotIndex).utilityObjective()
                    .ifPresent(objective -> result.put(playerBySlot.get(slotIndex), objective));
        }
        return Map.copyOf(result);
    }
}
