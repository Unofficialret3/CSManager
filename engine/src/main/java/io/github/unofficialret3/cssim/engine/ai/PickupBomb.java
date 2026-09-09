package io.github.unofficialret3.cssim.engine.ai;

/**
 * Go to a dropped bomb and pick it up (roadmap F1). Wraps the existing
 * {@code RoundState#pickupBomb} mechanic, which existed before this action did but had
 * nothing calling it — see this class's DECISIONS.md entry: a bomb carrier's death
 * previously left the bomb {@code Dropped} forever.
 */
public record PickupBomb() implements TacticalAction {
}
