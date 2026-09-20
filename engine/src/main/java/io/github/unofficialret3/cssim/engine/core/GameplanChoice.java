package io.github.unofficialret3.cssim.engine.core;

import io.github.unofficialret3.cssim.engine.map.ZoneId;

import java.util.Map;
import java.util.Objects;

/**
 * A team's chosen gameplan, flattened to per-player zone objectives (roadmap I,
 * P8b) — deliberately not a typed {@code GameplanAssignment}: {@code engine.core}
 * must never import {@code engine.tactics}, so the caller (outside {@code
 * engine.core}) flattens via {@code GameplanAssignment#zoneObjectivesByPlayer()}
 * before constructing this. Need not cover every player on the submitting side,
 * matching {@link RoundSetup#gameplanZoneObjectives()}'s own "need not cover every
 * player" contract — {@link Engine#submit(Side, Decision)} validates every key
 * belongs to the submitting side, nothing more.
 *
 * @param zoneObjectives this side's chosen per-player zone objectives
 */
public record GameplanChoice(Map<PlayerId, ZoneId> zoneObjectives) implements Decision {

    /**
     * Validates and defensively copies a gameplan choice.
     *
     * @throws NullPointerException if {@code zoneObjectives}, or any of its keys or
     *                              values, is null
     */
    public GameplanChoice {
        Objects.requireNonNull(zoneObjectives, "zoneObjectives");
        for (Map.Entry<PlayerId, ZoneId> entry : zoneObjectives.entrySet()) {
            Objects.requireNonNull(entry.getKey(), "zoneObjectives key");
            Objects.requireNonNull(entry.getValue(), "zoneObjectives value");
        }
        zoneObjectives = Map.copyOf(zoneObjectives);
    }
}
