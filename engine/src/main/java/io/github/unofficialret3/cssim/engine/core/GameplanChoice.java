package io.github.unofficialret3.cssim.engine.core;

import io.github.unofficialret3.cssim.engine.map.ZoneId;

import java.util.Map;
import java.util.Objects;

/**
 * A team's chosen executable plan identity, or legacy fixed per-player objectives.
 * Engine resolves identities against the round's validated library before accepting
 * input. Fixed objectives need not cover every player on the submitting side.
 *
 * @param planId full graph identity, or blank for legacy fixed zones
 * @param zoneObjectives this side's chosen per-player zone objectives
 */
public record GameplanChoice(Map<PlayerId, ZoneId> zoneObjectives, String planId) implements Decision {

    /** Chooses a complete graph from the validated round library.
     * @param planId candidate identity
     * @return complete plan selection
     */
    public static GameplanChoice select(String planId) { return new GameplanChoice(Map.of(), planId); }

    /** Compatibility choice containing fixed zones only.
     * @param zoneObjectives explicit player objectives
     */
    public GameplanChoice(Map<PlayerId, ZoneId> zoneObjectives) { this(zoneObjectives, ""); }

    /**
     * Validates and defensively copies a gameplan choice.
     *
     * @throws NullPointerException if {@code zoneObjectives}, or any of its keys or
     *                              values, or planId is null
     * @throws IllegalArgumentException if both plan identity and explicit zones are supplied
     */
    public GameplanChoice {
        Objects.requireNonNull(planId, "planId");
        if (!planId.isBlank() && !zoneObjectives.isEmpty()) throw new IllegalArgumentException("Choose a plan or fixed zones, not both");
        Objects.requireNonNull(zoneObjectives, "zoneObjectives");
        for (Map.Entry<PlayerId, ZoneId> entry : zoneObjectives.entrySet()) {
            Objects.requireNonNull(entry.getKey(), "zoneObjectives key");
            Objects.requireNonNull(entry.getValue(), "zoneObjectives value");
        }
        zoneObjectives = Map.copyOf(zoneObjectives);
    }
}
