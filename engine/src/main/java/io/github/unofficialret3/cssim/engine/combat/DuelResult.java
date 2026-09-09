package io.github.unofficialret3.cssim.engine.combat;

/**
 * The outcome of a resolved duel (roadmap C3). Both times are reported, win or lose —
 * "why did X win" should always be answerable directly from this, not just the boolean.
 *
 * @param aWon                 whether a won; among eligible shooters the lower time
 *                             wins (ties go to a), otherwise the only seeing shooter wins
 * @param aTimeMs              {@code a}'s total time-to-kill, including noise, in
 *                             milliseconds (hypothetical if that combatant cannot fire)
 * @param bTimeMs              {@code b}'s total time-to-kill, including noise, in
 *                             milliseconds (hypothetical if that combatant cannot fire)
 * @param winnerHealthRemaining the winner's health after the fight (roadmap C4: how
 *                             wounded a trade's killer still is) — derived from how many
 *                             of the loser's shots would have landed before the winner's
 *                             kill did, always strictly greater than zero
 */
public record DuelResult(boolean aWon, double aTimeMs, double bTimeMs, double winnerHealthRemaining) {
}
