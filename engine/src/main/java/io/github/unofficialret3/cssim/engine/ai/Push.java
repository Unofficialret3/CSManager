package io.github.unofficialret3.cssim.engine.ai;

import io.github.unofficialret3.cssim.engine.map.ZoneId;

/**
 * Go to {@code zone} and stay there — a T's site choice, scored against the other site
 * every decision cycle (roadmap F2), not a fixed per-player assignment. Executed
 * identically to {@link Hold}/{@link Rotate}/{@link Fallback}/{@link Trade}: this
 * record exists to self-document *why* the player is heading to {@code zone}, not
 * because the movement differs.
 *
 * @param zone the zone to push toward
 */
public record Push(ZoneId zone) implements TacticalAction, ZoneObjective {
}
