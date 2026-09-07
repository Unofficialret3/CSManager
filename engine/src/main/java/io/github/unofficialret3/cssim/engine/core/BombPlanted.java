package io.github.unofficialret3.cssim.engine.core;

import io.github.unofficialret3.cssim.engine.map.ZoneId;

/**
 * Completed plant, distinct from an attempt that may be interrupted.
 * @param tickIndex simulation tick at completion
 * @param player planter
 * @param site planted site
 */
public record BombPlanted(int tickIndex, PlayerId player, ZoneId site) implements Event { }
