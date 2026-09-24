package io.github.unofficialret3.cssim.engine.core;

import io.github.unofficialret3.cssim.engine.map.MapId;
import java.util.Objects;

/** A pending starting-side choice for one selected map (J-07, roadmap J4 &#167;9): the
 * non-picking team after an {@link VetoAction#A_PICK}/{@link VetoAction#B_PICK}, or the
 * declared {@link VetoRules#remainingMapSideChooser()} for the automatic
 * {@link VetoAction#REMAINING} map. Submitted directly as a {@link Side} — a binary
 * choice with no declared preference data to recommend from, unlike map choice.
 * @param map the map this choice applies to
 * @param choosingTeam the persistent team that must respond
 */
public record SideChoiceStart(MapId map, TeamId choosingTeam) implements DecisionPoint {
    /** Validates a pending choice.
     * @throws NullPointerException if either argument is null
     */
    public SideChoiceStart {
        Objects.requireNonNull(map); Objects.requireNonNull(choosingTeam);
    }
}
