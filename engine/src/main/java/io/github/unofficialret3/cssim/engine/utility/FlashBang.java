package io.github.unofficialret3.cssim.engine.utility;

/**
 * A flashbang's exposure calc (roadmap Block H, item H2): a pure function of distance
 * to the detonation point, producing how long a victim is fully blind and how long
 * their reaction penalty then fades. Not a {@code SightBlocker} — unlike smoke, a
 * flashbang doesn't persist or occlude a region; it detonates once and applies its
 * effect directly to whichever players had it in view (FOV + LOS, checked by the
 * caller with the same {@code SightCone}/blocker machinery {@code sees()} already uses).
 *
 * One distance-driven intensity, not two independently invented curves: {@code k}
 * (1.0 at point-blank, 0.0 at or beyond {@link #MAX_EFFECTIVE_RANGE_UNITS}) scales both
 * window lengths together, so a barely-caught victim gets a short version of both
 * phases rather than a hard on/off cutoff. No angle-within-cone falloff, no
 * exposure-time tracking — both deferred (roadmap H2 scope).
 *
 * All three constants are undocumented-source placeholders, the same treatment {@code
 * DuelModel}'s curve constants and {@code SmokeCloud}'s get. Only {@link
 * #MAX_FULL_BLIND_TICKS} traces to a sourced estimate (~5s, {@code
 * data/weapon-sources.md}); the fade duration and effective range have no source at
 * all yet.
 */
public final class FlashBang {

    /** Sourced-but-unverified max full-blind duration at point-blank, in ticks (~5s). */
    public static final int MAX_FULL_BLIND_TICKS = 50;

    /** Placeholder max fade duration at point-blank, in ticks (~3s). */
    public static final int MAX_FADE_TICKS = 30;

    /** Placeholder distance, in game units, beyond which a flash has no effect at all. */
    public static final double MAX_EFFECTIVE_RANGE_UNITS = 1600.0;

    private FlashBang() {
    }

    /**
     * How long one exposure blinds and then impairs a victim, in ticks.
     *
     * @param fullBlindTicks ticks of full blindness ({@code Player#isFullyBlind})
     * @param fadeTicks      ticks of fading reaction penalty that follow
     */
    public record Exposure(int fullBlindTicks, int fadeTicks) {
    }

    /**
     * Returns the exposure a victim at {@code distanceUnits} from the detonation point
     * gets, linearly scaled by distance down to zero at {@link #MAX_EFFECTIVE_RANGE_UNITS}
     * and beyond. Callers only call this for a victim already confirmed to have FOV+LOS
     * on the detonation point — this function has no notion of geometry itself.
     *
     * @param distanceUnits distance from the victim to the detonation point, in game units
     * @return this victim's full-blind and fade durations, both {@code 0} at or beyond
     *         the effective range
     * @throws IllegalArgumentException if {@code distanceUnits} is negative or non-finite
     */
    public static Exposure exposureAt(double distanceUnits) {
        if (!Double.isFinite(distanceUnits) || distanceUnits < 0) {
            throw new IllegalArgumentException("distanceUnits must be finite and nonnegative, was " + distanceUnits);
        }
        double intensity = Math.max(0.0, 1.0 - distanceUnits / MAX_EFFECTIVE_RANGE_UNITS);
        int fullBlindTicks = (int) Math.round(intensity * MAX_FULL_BLIND_TICKS);
        int fadeTicks = (int) Math.round(intensity * MAX_FADE_TICKS);
        return new Exposure(fullBlindTicks, fadeTicks);
    }
}
