package io.github.unofficialret3.cssim.manager.development;

import io.github.unofficialret3.cssim.manager.world.Personality;
import java.util.Objects;

/** Internal shared factors keep all three development paths on the same week-start formula. */
final class DevelopmentFactors {
    /** Internal utility constructor prevents stateful factors. */
    private DevelopmentFactors() { }
    /** Internal common age band, shared with attribute practice. */
    static double age(int age, DevelopmentRules rules) {
        if (age < 16) throw new IllegalArgumentException("Age precedes career eligibility");
        return age <= rules.youngAgeMaximum() ? rules.youngAgeFactor()
                : age <= rules.primeAgeMaximum() ? rules.primeAgeFactor()
                : age <= rules.matureAgeMaximum() ? rules.matureAgeFactor() : rules.olderAgeFactor();
    }
    /** Internal complete week-start multiplier excludes diminishing returns and quantiles. */
    static double training(int age, Personality personality, double load, double morale,
                           double coach, DevelopmentRules rules) {
        Objects.requireNonNull(personality); Objects.requireNonNull(rules);
        bounded(load); bounded(morale);
        if (!Double.isFinite(coach) || coach <= 0) throw new IllegalArgumentException("Invalid coach factor");
        double p = rules.personalityBase()
                + (personality.determination() + personality.professionalism()) / rules.personalityDivisor();
        return age(age, rules) * p * coach * Math.max(rules.effectivenessMinimum(), 1 - load / rules.loadDivisor())
                * (rules.moraleBase() + morale / rules.moraleDivisor());
    }
    /** Internal value validation shared by bounded mathematical seams. */
    static void bounded(double value) {
        if (!Double.isFinite(value) || value < 0 || value > 100)
            throw new IllegalArgumentException("Development value outside [0,100]");
    }
    /** Internal category-slot check. */
    static void slots(int slots) {
        if (slots < 0 || slots > 5) throw new IllegalArgumentException("Slots outside [0,5]");
    }
}
