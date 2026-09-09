package io.github.unofficialret3.cssim.engine.ai;

import io.github.unofficialret3.cssim.engine.map.ZoneId;

/**
 * Switch site choice to {@code zone} (roadmap F1/F2) — not a separately-scored
 * candidate: {@code TacticalAi} scores {@link Push}/{@link Hold} for both sites
 * directly every decision cycle, so a distinct "should I switch" judgment would just
 * double-count that same comparison. This is purely the *label* applied when the
 * winning site-candidate differs from the site this player was previously committed
 * to — same {@link Push}/{@link Hold}, different zone than last time — so round logs
 * and tests can tell "kept pushing A" apart from "switched to B" without a second
 * scoring pass. Executed identically to {@link Push}/{@link Hold}/{@link Fallback}/
 * {@link Trade}: this record exists to self-document *why* the player is heading to
 * {@code zone}, not because the movement differs.
 *
 * @param zone the zone now being switched to
 */
public record Rotate(ZoneId zone) implements TacticalAction, ZoneObjective {
}
