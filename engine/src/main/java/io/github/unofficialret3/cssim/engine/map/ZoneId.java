package io.github.unofficialret3.cssim.engine.map;

/**
 * Identifies a named zone within a map (roadmap 1.5: "Zonen sind benannt", e.g.
 * {@code A_SITE}, {@code RAMP}, {@code MID}, {@code CONNECTOR}). Zones are used for
 * tactics, the round-log, and the belief state.
 *
 * @param value the zone's identifier, e.g. {@code "A_SITE"}
 */
public record ZoneId(String value) {
}
