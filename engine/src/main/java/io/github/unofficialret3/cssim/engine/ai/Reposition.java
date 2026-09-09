package io.github.unofficialret3.cssim.engine.ai;

import io.github.unofficialret3.cssim.engine.map.GridPosition;

/**
 * Move to a different walkable cell within the player's current zone (roadmap F1). The
 * roadmap names this action without ever defining what it does; this is the meaning
 * chosen for it here — a small in-place adjustment, distinct from {@link Rotate}
 * (a different zone) and {@link Push} (toward contested territory). See this class's
 * DECISIONS.md entry.
 *
 * @param cell the cell, within the player's current zone, to move to
 */
public record Reposition(GridPosition cell) implements TacticalAction {
}
