package io.github.unofficialret3.cssim.engine.combat;

/**
 * The outcome of a resolved duel (roadmap C3). Both times are reported, win or lose —
 * "why did X win" should always be answerable directly from this, not just the boolean.
 *
 * @param aWon     {@code true} if {@code a} had the lower total time (ties go to {@code a})
 * @param aTimeMs  {@code a}'s total time-to-kill, including noise, in milliseconds
 * @param bTimeMs  {@code b}'s total time-to-kill, including noise, in milliseconds
 */
public record DuelResult(boolean aWon, double aTimeMs, double bTimeMs) {
}
