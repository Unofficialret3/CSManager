package io.github.unofficialret3.cssim.engine.core;

import io.github.unofficialret3.cssim.engine.map.MapId;
import java.util.Objects;

/** A team's own validated ban/pick, overriding the engine's cached recommendation.
 * @param map the chosen map, which must currently be in the remaining pool
 */
public record ExplicitMapChoice(MapId map) implements VetoDecision {
    /** Validates shape.
     * @throws NullPointerException if map is null
     */
    public ExplicitMapChoice { Objects.requireNonNull(map); }
}
