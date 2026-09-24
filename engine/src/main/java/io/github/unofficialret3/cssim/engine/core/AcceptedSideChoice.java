package io.github.unofficialret3.cssim.engine.core;

import io.github.unofficialret3.cssim.engine.map.MapId;
import java.util.Objects;

/** One committed starting-side choice for a selected map (J-07, roadmap J4 &#167;9).
 * @param map the map this choice applies to
 * @param team persistent choosing team
 * @param side the chosen starting side for {@code team} on {@code map}
 */
public record AcceptedSideChoice(MapId map, TeamId team, Side side) {
    /** Validates shape.
     * @throws NullPointerException if an argument is null
     */
    public AcceptedSideChoice {
        Objects.requireNonNull(map); Objects.requireNonNull(team); Objects.requireNonNull(side);
    }
}
