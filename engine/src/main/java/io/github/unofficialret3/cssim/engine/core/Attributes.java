package io.github.unofficialret3.cssim.engine.core;

/**
 * A player's stable skill attributes (roadmap 1.8). Values are finite fractional numbers in 0–100, matching the
 * roadmap's own casual references ("Aim 85", "GameSense 50 vs. 90").
 *
 * Composure joins with J-09 as the slope of tactical decision noise under pressure.
 * Consistency remains its baseline; neutral Composure 50 preserves the old slope.
 * Career experience and tournament stakes are not inferred from this attribute.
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
 * @param discipline    reads how strongly a {@code RoleRule}'s forbidden candidates
 *                      actually stay forbidden, and how strongly its preferred candidate
 *                      is reinforced (F6, via {@code effectiveDiscipline}) — never a raw
 *                      field read at a call site, see {@code TacticalAi.effectiveDiscipline}
 * @param leadership    reads decision reliability in {@code engine.igl
 *                      .TeamPlanEvaluator} (roadmap I, P5) — scales the bounded error
 *                      applied to an estimated tactical value; never affects the IGL's
 *                      own style/risk preferences, and never a raw field read at a
 *                      call site
 * @param composure pressure sensitivity of tactical score noise (J-09); higher values
 *                  reduce the extra noise without changing the baseline
 */
public record Attributes(double aim, double rifling, double awping, double reaction, double gameSense, double consistency, double communication, double discipline, double leadership, double composure) {

    /** A neutral 50-everywhere baseline, useful for tests and early demos. */
    public static final Attributes AVERAGE = new Attributes(50, 50, 50, 50, 50, 50, 50, 50, 50);

    /**
     * Convenience constructor for every caller that doesn't care about role/disposition
     * friction (most of this project's own tests, predating F6) — defaults
     * {@code discipline} to a neutral {@code 50}, matching {@link #AVERAGE}'s other axes.
     *
     * @param aim           see the canonical constructor
     * @param rifling       see the canonical constructor
     * @param awping        see the canonical constructor
     * @param reaction      see the canonical constructor
     * @param gameSense     see the canonical constructor
     * @param consistency   see the canonical constructor
     * @param communication see the canonical constructor
     */
    public Attributes(double aim, double rifling, double awping, double reaction, double gameSense, double consistency, double communication) {
        this(aim, rifling, awping, reaction, gameSense, consistency, communication, 50);
    }

    /**
     * Convenience constructor for every caller that doesn't care about IGL
     * Leadership (every caller predating roadmap I's P5) — defaults {@code
     * leadership} to a neutral {@code 50}, matching {@link #AVERAGE}'s other axes.
     *
     * @param aim           see the canonical constructor
     * @param rifling       see the canonical constructor
     * @param awping        see the canonical constructor
     * @param reaction      see the canonical constructor
     * @param gameSense     see the canonical constructor
     * @param consistency   see the canonical constructor
     * @param communication see the canonical constructor
     * @param discipline    see the canonical constructor
     */
    public Attributes(double aim, double rifling, double awping, double reaction, double gameSense, double consistency, double communication, double discipline) {
        this(aim, rifling, awping, reaction, gameSense, consistency, communication, discipline, 50);
    }

    /** Creates attributes from a pre-J-09 roster, defaulting Composure to 50.
     * @param aim universal aim
     * @param rifling rifle skill
     * @param awping sniper skill
     * @param reaction reaction skill
     * @param gameSense inference skill
     * @param consistency baseline stability
     * @param communication communication skill
     * @param discipline role adherence
     * @param leadership IGL reliability
     * @throws IllegalArgumentException if any value is non-finite or outside [0, 100]
     */
    public Attributes(double aim, double rifling, double awping, double reaction, double gameSense,
            double consistency, double communication, double discipline, double leadership) {
        this(aim, rifling, awping, reaction, gameSense, consistency, communication, discipline, leadership, 50);
    }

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
        requireRange("discipline", discipline);
        requireRange("leadership", leadership);
        requireRange("composure", composure);
    }

    private static void requireRange(String name, double value) {
        if (!Double.isFinite(value) || value < 0 || value > 100) {
            throw new IllegalArgumentException(name + " must be in [0, 100], was " + value);
        }
    }
}
