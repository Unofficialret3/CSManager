package io.github.unofficialret3.cssim.engine.core;

/**
 * A player's stable skill attributes (roadmap 1.8). Values are finite fractional numbers in 0–100, matching the
 * roadmap's own casual references ("Aim 85", "GameSense 50 vs. 90").
 *
 * Deliberately not the full 8-attribute roster from 1.8's "Start (Block C–G)" table:
 * {@code Discipline} is listed there too, but its mechanic (Block F's role/discipline
 * friction) doesn't exist yet, and 1.8's actual rule is stricter than that table's
 * grouping — "Ein Attribut existiert nur, wenn genau eine Mechanik es liest." Discipline
 * (Block F) and Composure (Block G) join once their mechanic exists to read them.
 * {@code Communication} joined with E3's comms channel (see below) — the roster is
 * seven attributes now, not the original table's five/eight.
 *
 * {@code Aim} splits into three related attributes rather than one (a C3 refinement,
 * not yet in roadmap.md's original 1.8 table — see DECISIONS.md): {@code Aim} is the
 * universal crosshair-tracking skill and the *only* one that matters for pistols;
 * {@code Rifling} and {@code Awping} are weapon-family-specific mastery that scales
 * {@code Aim} up or down for rifles/SMGs and sniper rifles respectively, never used
 * alone. This exists because Block Q's real-player attribute-fitting explicitly lists
 * "AWP-Kills/Runde" as a statline target — there has to be something distinct from
 * general aim to fit that against.
 *
 * @param aim           universal crosshair-tracking skill; the only aim-family attribute
 *                      pistols read. Reads {@code t_aim} and hitzone distribution in the
 *                      duel model (C3)
 * @param rifling       rifle/SMG-specific mastery (spray control and the like); scales
 *                      {@code aim}'s effect for those categories in the duel model (C3)
 * @param awping        sniper-specific mastery; scales {@code aim}'s effect for that
 *                      category in the duel model (C3)
 * @param reaction      reads {@code t_react} in the duel model (C3)
 * @param gameSense     reads crosshair placement / expectation quality, lowering
 *                      {@code t_react} and {@code t_aim} in the duel model (C3); also
 *                      the speed and correctness of confidence decay and the strength
 *                      of elimination-based inference on a belief (E4); also scales
 *                      down decision-score noise as it rises (F3)
 * @param consistency   reads the baseline standard deviation (σ) on duels (C3), and,
 *                      with the same curve shape, on tactical-decision scores (F3)
 * @param communication reads the comms channel's per-listener drop probability and
 *                      confidence discount (E3) — both the sender's and receiver's value
 *                      matter for one relayed message, per roadmap 1.7
 */
public record Attributes(double aim, double rifling, double awping, double reaction, double gameSense, double consistency, double communication) {

    /** A neutral 50-everywhere baseline, useful for tests and early demos. */
    public static final Attributes AVERAGE = new Attributes(50, 50, 50, 50, 50, 50, 50);

    /**
     * Validates that every attribute is in range.
     *
     * @throws IllegalArgumentException if any attribute is non-finite or outside [0, 100]
     */
    public Attributes {
        requireRange("aim", aim);
        requireRange("rifling", rifling);
        requireRange("awping", awping);
        requireRange("reaction", reaction);
        requireRange("gameSense", gameSense);
        requireRange("consistency", consistency);
        requireRange("communication", communication);
    }

    private static void requireRange(String name, double value) {
        if (!Double.isFinite(value) || value < 0 || value > 100) {
            throw new IllegalArgumentException(name + " must be in [0, 100], was " + value);
        }
    }
}
