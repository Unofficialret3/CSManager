package io.github.unofficialret3.cssim.engine.core;

/**
 * A player's disposition (roadmap F-A): what they <em>want</em> to do, a third layer
 * distinct from {@link Attributes} (what they're <em>capable</em> of) and a future
 * assigned role (what they're <em>told</em> to do, Block F6) — two players with
 * identical {@link Attributes} but different {@code Disposition} are meant to behave
 * visibly differently (roadmap F5's own DoD). Three axes, deliberately not eight (F-A:
 * "eine Achse existiert nur, wenn eine Mechanik sie liest und eine Statistik sie
 * zeigt") — each a signed lean in {@code [-1, 1]}, {@code 0} meaning no lean either way,
 * matching the roadmap's own bipolar "A ↔ B" framing rather than {@link Attributes}'
 * unipolar {@code [0, 100]} skill-magnitude scale, since a disposition axis is a
 * direction, not an amount of anything.
 *
 * <p>Read by {@code engine.ai.DispositionBias} (roadmap F5), the left half of F6's
 * eventual {@code finalWeights = lerp(dispositionBias, roleTarget, effectiveDiscipline)}
 * (roadmap F-B) — until a {@code Role}/{@code Discipline} exist to lerp against, a
 * player's effective per-(action, consideration) weight in {@code TacticalAi.score()}
 * is just this bias applied directly to the shared {@code data/ai_weights.json}
 * baseline.
 *
 * @param aggression   space-taking vs. space-holding: {@code +1} = "Raum nehmen"
 *                      (push-leaning), {@code -1} = "Raum halten" (hold/fallback-
 *                      leaning)
 * @param independence solo vs. grouped play: {@code +1} = "allein arbeiten"
 *                      (peek/reposition-leaning), {@code -1} = "im Verbund bleiben"
 *                      (trade-leaning)
 * @param utilityFocus own frags vs. team setup: {@code +1} = "eigene Frags",
 *                      {@code -1} = "Team-Setup" (support-leaning: fetching the bomb
 *                      for the team, defusing only once covered)
 */
public record Disposition(double aggression, double independence, double utilityFocus) {

    /** No lean on any axis — the default for players/fixtures that don't care about
     *  personality-level bias (most engine tests, {@code PlaceholderAi} fixtures, and
     *  every {@code Roster}-loaded player until Block K generates real dispositions). */
    public static final Disposition NEUTRAL = new Disposition(0, 0, 0);

    /**
     * Validates that every axis is in range.
     *
     * @throws IllegalArgumentException if any axis is non-finite or outside {@code [-1, 1]}
     */
    public Disposition {
        requireRange("aggression", aggression);
        requireRange("independence", independence);
        requireRange("utilityFocus", utilityFocus);
    }

    private static void requireRange(String name, double value) {
        if (!Double.isFinite(value) || value < -1 || value > 1) {
            throw new IllegalArgumentException(name + " must be in [-1, 1], was " + value);
        }
    }
}
