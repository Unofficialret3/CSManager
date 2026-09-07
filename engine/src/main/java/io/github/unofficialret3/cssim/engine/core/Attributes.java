package io.github.unofficialret3.cssim.engine.core;

/**
 * A player's stable skill attributes (roadmap 1.8). Values are 0–100, matching the
 * roadmap's own casual references ("Aim 85", "GameSense 50 vs. 90").
 *
 * Deliberately not the full 8-attribute roster from 1.8's "Start (Block C–G)" table:
 * {@code Discipline} is listed there too, but its mechanic (Block F's role/discipline
 * friction) doesn't exist yet, and 1.8's actual rule is stricter than that table's
 * grouping — "Ein Attribut existiert nur, wenn genau eine Mechanik es liest." Discipline
 * (Block F), Communication (Block E), and Composure (Block G) each join once their
 * mechanic exists to read them.
 *
 * @param aim         reads {@code t_aim} and hitzone distribution in the duel model (C3)
 * @param reaction    reads {@code t_react} in the duel model (C3)
 * @param gameSense   reads crosshair placement / expectation quality, lowering
 *                    {@code t_react} in the duel model (C3); later also inference
 *                    quality (E4) and utility-score noise (F3)
 * @param consistency reads the baseline standard deviation (σ) on duels (C3), and later
 *                    on decisions generally
 */
public record Attributes(int aim, int reaction, int gameSense, int consistency) {

    /** A neutral 50-everywhere baseline, useful for tests and early demos. */
    public static final Attributes AVERAGE = new Attributes(50, 50, 50, 50);

    /**
     * Validates that every attribute is in range.
     *
     * @throws IllegalArgumentException if any attribute is outside [0, 100]
     */
    public Attributes {
        requireRange("aim", aim);
        requireRange("reaction", reaction);
        requireRange("gameSense", gameSense);
        requireRange("consistency", consistency);
    }

    private static void requireRange(String name, int value) {
        if (value < 0 || value > 100) {
            throw new IllegalArgumentException(name + " must be in [0, 100], was " + value);
        }
    }
}
