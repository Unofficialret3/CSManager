package io.github.unofficialret3.cssim.engine.ai;

import io.github.unofficialret3.cssim.engine.core.Attributes;

/**
 * Roadmap F6's {@code effectiveDiscipline} — a function, not a raw
 * {@link Attributes#discipline()} field read, matching this project's own
 * "Inferenz- und Utility-Qualität als Funktion schreiben, nicht als Feldzugriff" rule
 * (roadmap 1.7, already applied once for {@code effectiveGameSense}). Deliberately
 * standalone rather than folded into {@code TacticalAi}: roadmap {@code I7}
 * ("{@code Discipline} steuert, wie stark Spieler vom Call abweichen") reads the exact
 * same pressure-response shape for a different purpose — deviating from the IGL's live
 * call rather than from a standing {@link Role} — and should be able to call this
 * without depending on {@code TacticalAi}'s own internals.
 */
public final class EffectiveDiscipline {

    /** How strongly pressure erodes Discipline — {@code effectiveDiscipline} at maximum
     *  pressure is this fraction of the raw attribute. Placeholder, pending D6/G3, same
     *  status as every constant in this package. */
    static final double PRESSURE_SLOPE = 0.5;

    /** Floor on the disobedience chance at maximum {@code pull} and maximum
     *  {@code effectiveDiscipline} — a role's forbidden action never becomes truly
     *  impossible for a player whose own nature strongly pulls toward it (roadmap F-E,
     *  {@code DECISIONS.md} 2026-09-09: "the nature of the player should not be
     *  hardcoded out of him"). Placeholder. */
    static final double DISOBEY_FLOOR = 0.15;

    private EffectiveDiscipline() {
    }

    /**
     * This player's Discipline right now, eroded by pressure (roadmap F-B: "sinkt
     * effectiveDiscipline unter Druck (Eco, hinten liegend, Clutch)").
     *
     * @param attributes the player's attributes
     * @param pressure   the pressure proxy, in {@code [0, 1)} (see
     *                   {@code TacticalAi.pressureOf})
     * @return the effective Discipline, in {@code [0, 100]}
     */
    public static double effectiveDiscipline(Attributes attributes, double pressure) {
        return attributes.discipline() * (1 - pressure * PRESSURE_SLOPE);
    }

    /**
     * The chance that a {@link RoleRule}'s forbidden candidate stays eligible anyway
     * this reconsideration — roadmap F-E's disobedience roll: {@code 0} whenever
     * {@code pull} is {@code 0} (no natural lean toward the forbidden action at all, so
     * nothing to leak through regardless of Discipline), never quite {@code 0} at
     * {@code pull = 1} even at maximum Discipline (see {@link #DISOBEY_FLOOR}).
     *
     * @param pull               how strongly this player's own {@code Disposition}
     *                           leans toward the forbidden action, in {@code [0, 1]}
     *                           (already clamped to non-negative by the caller — a lean
     *                           *away* from the temptation contributes nothing)
     * @param effectiveDiscipline this player's current effective Discipline, in
     *                           {@code [0, 100]}
     * @return the disobedience probability, in {@code [0, 1]}
     */
    public static double disobeyChance(double pull, double effectiveDiscipline) {
        double complianceFraction = effectiveDiscipline / 100.0;
        return pull * (DISOBEY_FLOOR + (1 - DISOBEY_FLOOR) * (1 - complianceFraction));
    }
}
