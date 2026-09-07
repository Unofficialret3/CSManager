package io.github.unofficialret3.cssim.engine.map;

/**
 * Identifies a map. Threaded through the data model from day one (roadmap 1.10) even
 * though only a single synthetic map exists until Block B/J — later call sites in
 * perception/ai/tactics key off this instead of a bare String.
 *
 * @param value the map's identifier, e.g. {@code "arena_01"} or {@code "de_mirage"}
 */
public record MapId(String value) {
}
