package io.github.unofficialret3.cssim.manager.development;

import io.github.unofficialret3.cssim.manager.training.TrainingAllocation.Category;
import io.github.unofficialret3.cssim.manager.training.TrainingTarget.AttributeKey;
import io.github.unofficialret3.cssim.manager.training.TrainingTarget.AttributeTarget;
import io.github.unofficialret3.cssim.manager.training.WeeklyTrainingOrder;
import io.github.unofficialret3.cssim.manager.world.CareerPlayer;
import io.github.unofficialret3.cssim.manager.world.Personality;
import io.github.unofficialret3.cssim.manager.world.SeedDerivation;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Random;

/** Pure weekly skill development, with manager-only quantiles independent of match RNGs. */
public final class AttributeDevelopment {
    /** Internal constructor prevents instances of the stateless calculation utility. */
    private AttributeDevelopment() { }

    /** Calculates all ten attribute changes without mutating career data or match snapshots.
     * Only the player's selected attribute receives the club's attribute slots. Every
     * attribute receives eligible practice and physical attributes receive age decline.
     * A player absent from the frozen training targets receives no targeted training.
     * Quantiles are independently derived using the absolute week, career identity and
     * canonical attribute key in domain {@code development-attribute-v1}.
     * @param player immutable career skills and personality
     * @param development matching player's soft targets, age reference, load and morale
     * @param order frozen club training order for this absolute week
     * @param seriesPlayed number of officially completed series, capped by the rules for practice
     * @param worldSeed stable career world seed
     * @param rules validated versioned development coefficients
     * @param coachFactor finite positive attribute coaching multiplier, normally 1
     * @return immutable changes in the canonical Aim through Composure order
     * @throws NullPointerException if any object argument is null
     * @throws IllegalArgumentException if identities disagree, the week precedes generation,
     *         series count is negative, coach factor is invalid, attribute targets are
     *         ambiguous or unbooked, or computed deltas are non-finite
     */
    public static List<AttributeChange> apply(CareerPlayer player, PlayerDevelopment development,
            WeeklyTrainingOrder order, int seriesPlayed, long worldSeed,
            DevelopmentRules rules, double coachFactor) {
        Objects.requireNonNull(player);
        Objects.requireNonNull(development);
        Objects.requireNonNull(order);
        Objects.requireNonNull(rules);
        if (!player.id().equals(development.id()))
            throw new IllegalArgumentException("Development identity disagrees with player");
        validateActivity(seriesPlayed, coachFactor);
        int age = development.ageAt(order.absoluteWeek());
        int bookedSlots = order.allocation().slotsFor(Category.ATTRIBUTE);
        AttributeKey trained = null;
        for (var target : order.targets()) {
            if (target instanceof AttributeTarget attribute && attribute.player().equals(player.id())) {
                if (trained != null || bookedSlots == 0)
                    throw new IllegalArgumentException("Ambiguous or unbooked attribute target");
                trained = attribute.attribute();
            }
        }
        var attributes = player.attributes();
        double[] values = {attributes.aim(), attributes.rifling(), attributes.awping(),
                attributes.reaction(), attributes.gameSense(), attributes.consistency(),
                attributes.communication(), attributes.discipline(), attributes.leadership(),
                attributes.composure()};
        var result = new ArrayList<AttributeChange>(values.length);
        for (var key : AttributeKey.values()) {
            int index = key.ordinal();
            String entity = order.absoluteWeek() + "/" + player.id().value() + "/"
                    + DevelopmentRules.ATTRIBUTE_KEYS.get(index);
            double u = new Random(SeedDerivation.derive(worldSeed, "development-attribute-v1", entity)).nextDouble();
            result.add(calculate(key, values[index], development.targets().get(index), age,
                    player.personality(), development.load(), development.morale(),
                    key == trained ? bookedSlots : 0, seriesPlayed, rules, coachFactor, u));
        }
        return List.copyOf(result);
    }

    /** Internal pure per-attribute seam accepts a quantile explicitly for mathematical boundary checks. */
    static AttributeChange calculate(AttributeKey key, double before, double target, int age,
            Personality personality, double load, double morale, int slots, int seriesPlayed,
            DevelopmentRules rules, double coachFactor, double u) {
        Objects.requireNonNull(key);
        Objects.requireNonNull(personality);
        Objects.requireNonNull(rules);
        validateActivity(seriesPlayed, coachFactor);
        if (age < 16 || slots < 0 || slots > 5 || !Double.isFinite(u) || u < 0 || u >= 1)
            throw new IllegalArgumentException("Invalid age, slots or quantile");
        for (double value : new double[]{before, target, load, morale}) {
            if (!Double.isFinite(value) || value < 0 || value > 100)
                throw new IllegalArgumentException("Development input outside [0,100]");
        }
        double ageFactor = age <= rules.youngAgeMaximum() ? rules.youngAgeFactor()
                : age <= rules.primeAgeMaximum() ? rules.primeAgeFactor()
                : age <= rules.matureAgeMaximum() ? rules.matureAgeFactor() : rules.olderAgeFactor();
        double personalityFactor = rules.personalityBase()
                + (personality.determination() + personality.professionalism()) / rules.personalityDivisor();
        double effectiveness = Math.max(rules.effectivenessMinimum(), 1 - load / rules.loadDivisor());
        double moraleFactor = rules.moraleBase() + morale / rules.moraleDivisor();
        double diminishing = Math.max(rules.diminishingMinimum(), 1 - before / rules.valueMaximum());
        double softTarget = before <= target ? 1 : rules.softTargetFactor();
        double quantile = u < rules.attributeZeroThreshold() ? 0
                : (u - rules.attributeZeroThreshold()) / rules.attributeQuantileDivisor() * rules.attributeQuantileScale();
        double training = rules.trainingRate() * slots * ageFactor * personalityFactor
                * coachFactor * effectiveness * moraleFactor * diminishing * softTarget * quantile;
        double practice = rules.practiceRate() * Math.min(rules.maximumPracticeSeries(), seriesPlayed)
                * ageFactor * diminishing * quantile;
        double decline = 0;
        if (age >= rules.declineStartAge()) {
            decline = switch (key) {
                case AIM, RIFLING, AWPING, REACTION ->
                    (rules.declineAnnualBase() + rules.declineAnnualSlope() * (age - rules.declineStartAge()))
                            / rules.weeksPerYear();
                default -> 0;
            };
        }
        double after = Math.clamp(before + training + practice - decline, 0, rules.valueMaximum());
        return new AttributeChange(key, before, training, practice, decline, after);
    }

    /** Internal validation protects both manager entry and explicit-quantile calculation. */
    private static void validateActivity(int seriesPlayed, double coachFactor) {
        if (seriesPlayed < 0 || !Double.isFinite(coachFactor) || coachFactor <= 0)
            throw new IllegalArgumentException("Invalid series count or coach factor");
    }
}
