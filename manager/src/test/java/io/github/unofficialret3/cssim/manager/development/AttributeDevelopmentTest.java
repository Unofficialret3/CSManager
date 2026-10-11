package io.github.unofficialret3.cssim.manager.development;

import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.igl.IglProfile;
import io.github.unofficialret3.cssim.manager.data.PrototypeRulesJson;
import io.github.unofficialret3.cssim.manager.training.*;
import io.github.unofficialret3.cssim.manager.training.TrainingTarget.*;
import io.github.unofficialret3.cssim.manager.world.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AttributeDevelopmentTest {
    private static final double EPS = 1e-12;
    private static final Personality NEUTRAL = new Personality(50, 50, 50);

    @Test void separatesTargetedTrainingPracticeAndZeroProgress() throws Exception {
        var change = calculate(AttributeKey.AIM, 50, 60, 21, NEUTRAL, 0, 50, 2, 1, 1, 0.2 + 0.8 / 1.5);
        assertEquals(0.08, change.training(), EPS);
        assertEquals(0.005, change.practice(), EPS);
        assertEquals(0, change.decline(), EPS);
        assertEquals(50.085, change.after(), EPS);
        for (double u : new double[]{0, Math.nextDown(0.2), 0.2}) {
            var zero = calculate(AttributeKey.AIM, 50, 60, 21, NEUTRAL, 0, 50, 2, 1, 1, u);
            assertEquals(50, zero.after(), EPS);
            assertEquals(0, zero.training(), EPS);
            assertEquals(0, zero.practice(), EPS);
        }
        var untrained = calculate(AttributeKey.RIFLING, 50, 60, 21, NEUTRAL, 0, 50, 0, 4, 1, 0.2 + 0.8 / 1.5);
        assertEquals(0, untrained.training(), EPS);
        assertEquals(0.015, untrained.practice(), EPS);
    }

    @Test void treatsIndividualTargetAsSoftAndKeepsEqualityFullyEffective() throws Exception {
        var atTarget = calculate(AttributeKey.AIM, 50, 50, 21, NEUTRAL, 0, 50, 2, 0, 1, 0.2 + 0.8 / 1.5);
        var aboveTarget = calculate(AttributeKey.AIM, 50, 49, 21, NEUTRAL, 0, 50, 2, 0, 1, 0.2 + 0.8 / 1.5);
        assertEquals(0.08, atTarget.training(), EPS);
        assertEquals(0.012, aboveTarget.training(), EPS);
        assertEquals(50.012, aboveTarget.after(), EPS);
    }

    @Test void appliesAgeBandsBirthdaysAndPhysicalDeclineOnly() throws Exception {
        int[] ages = {16, 20, 21, 24, 25, 28, 29, 100};
        double[] training = {0.096, 0.096, 0.08, 0.08, 0.048, 0.048, 0.024, 0.024};
        for (int i = 0; i < ages.length; i++) {
            var change = calculate(AttributeKey.AIM, 50, 60, ages[i], NEUTRAL, 0, 50, 2, 0, 1, 0.2 + 0.8 / 1.5);
            assertEquals(training[i], change.training(), EPS);
        }
        for (var key : AttributeKey.values()) {
            var change = calculate(key, 50, 60, 29, NEUTRAL, 0, 50, 0, 0, 1, 0);
            double decline = switch (key) {
                case AIM, RIFLING, AWPING, REACTION -> 0.5 / 52;
                default -> 0;
            };
            assertEquals(decline, change.decline(), EPS);
            assertEquals(50 - decline, change.after(), EPS);
        }
        assertEquals(11.15 / 52, calculate(AttributeKey.REACTION, 50, 60, 100, NEUTRAL, 0, 50, 0, 0, 1, 0).decline(), EPS);
        var player = player(new CareerPlayerId("birthday"), 28, 50, NEUTRAL);
        var development = development(player, 60, 0, 50);
        assertEquals(0, AttributeDevelopment.apply(player, development, order(player.id(), 52, 0), 0, 42, DevelopmentRulesJson.bundled(), 1).getFirst().decline(), EPS);
        assertEquals(0.5 / 52, AttributeDevelopment.apply(player, development, order(player.id(), 53, 0), 0, 42, DevelopmentRulesJson.bundled(), 1).getFirst().decline(), EPS);
    }

    @Test void appliesPersonalityLoadMoraleCoachAndDiminishingReturnsWithoutRounding() throws Exception {
        assertEquals(0.04, calculate(AttributeKey.AIM, 50, 60, 21, new Personality(0, 0, 100), 0, 50, 2, 0, 1, 0.2 + 0.8 / 1.5).training(), EPS);
        assertEquals(0.12, calculate(AttributeKey.AIM, 50, 60, 21, new Personality(100, 100, 0), 0, 50, 2, 0, 1, 0.2 + 0.8 / 1.5).training(), EPS);
        assertEquals(0.025, calculate(AttributeKey.AIM, 50, 60, 21, NEUTRAL, 100, 0, 2, 0, 1.25, 0.2 + 0.8 / 1.5).training(), EPS);
        assertEquals(0.016, calculate(AttributeKey.AIM, 95, 100, 21, NEUTRAL, 0, 50, 2, 0, 1, 0.2 + 0.8 / 1.5).training(), EPS);
        assertEquals(0.015, calculate(AttributeKey.AIM, 50, 60, 21, NEUTRAL, 0, 100, 0, 4, 2, 0.2 + 0.8 / 1.5).practice(), EPS);
    }

    @Test void clampsAfterCombiningGainsAndDecline() throws Exception {
        var low = calculate(AttributeKey.AIM, 0, 60, 100, NEUTRAL, 0, 50, 0, 0, 1, 0);
        assertEquals(0, low.after(), EPS);
        assertEquals(11.15 / 52, low.decline(), EPS);
        var high = calculate(AttributeKey.GAME_SENSE, 99.999, 100, 21, NEUTRAL, 0, 50, 5, 3, 1, Math.nextDown(1.0));
        assertEquals(100, high.after(), EPS);
        var mixed = calculate(AttributeKey.AIM, 99.999, 100, 29, NEUTRAL, 0, 50, 2, 0, 1, 0.2 + 0.8 / 1.5);
        assertEquals(99.999 + 0.0048 - 0.5 / 52, mixed.after(), EPS);
    }

    @Test void trainsSelectedNonAimAttributeAndPreservesEverySkillMapping() throws Exception {
        var player = new CareerPlayer(new CareerPlayerId("mapped"), "Mapped", 21,
                new Attributes(10, 20, 30, 40, 50, 60, 70, 80, 90, 100),
                Disposition.NEUTRAL, NEUTRAL, IglProfile.NEUTRAL);
        var base = order(player.id(), 1, 2);
        var selected = new WeeklyTrainingOrder(base.club(), 1, base.allocation(),
                List.of(new AttributeTarget(player.id(), AttributeKey.REACTION)));
        var rules = DevelopmentRulesJson.bundled();
        var result = AttributeDevelopment.apply(player, development(player, 100, 0, 50), selected, 1, 42, rules, 1);
        assertEquals(List.of(10.0, 20.0, 30.0, 40.0, 50.0, 60.0, 70.0, 80.0, 90.0, 100.0), result.stream().map(AttributeChange::before).toList());
        for (int i = 0; i < result.size(); i++) {
            var change = result.get(i);
            double u = new Random(SeedDerivation.derive(42, "development-attribute-v1",
                    "1/mapped/" + DevelopmentRules.ATTRIBUTE_KEYS.get(i))).nextDouble();
            assertEquals(calculate(change.attribute(), change.before(), 100, 21, NEUTRAL, 0, 50,
                    change.attribute() == AttributeKey.REACTION ? 2 : 0, 1, 1, u), change);
            if (change.attribute() != AttributeKey.REACTION) assertEquals(0, change.training(), EPS);
        }
    }

    @Test void derivesPerAttributeQuantilesAndIsIndependentOfWorldAndTargetOrder() throws Exception {
        var world = WorldGenerator.generate(42, PrototypeRulesJson.bundled());
        var rules = DevelopmentRulesJson.bundled();
        var expected = new LinkedHashMap<CareerPlayerId, List<AttributeChange>>();
        for (var player : world.players()) {
            var result = AttributeDevelopment.apply(player, development(player, 100, 0, 50), order(player.id(), 1, 2), 1, 42, rules, 1);
            assertEquals(List.of(AttributeKey.AIM, AttributeKey.RIFLING, AttributeKey.AWPING, AttributeKey.REACTION, AttributeKey.GAME_SENSE, AttributeKey.CONSISTENCY, AttributeKey.COMMUNICATION, AttributeKey.DISCIPLINE, AttributeKey.LEADERSHIP, AttributeKey.COMPOSURE), result.stream().map(AttributeChange::attribute).toList());
            double u = new Random(SeedDerivation.derive(42, "development-attribute-v1", "1/" + player.id().value() + "/aim")).nextDouble();
            assertEquals(calculate(AttributeKey.AIM, player.attributes().aim(), 100, player.age(), player.personality(), 0, 50, 2, 1, 1, u), result.getFirst());
            assertThrows(UnsupportedOperationException.class, () -> result.clear());
            expected.put(player.id(), result);
        }
        var reversed = new ArrayList<>(world.players());
        Collections.reverse(reversed);
        for (var player : reversed) {
            var other = new AttributeTarget(new CareerPlayerId("unrelated"), AttributeKey.AIM);
            var base = order(player.id(), 1, 2);
            var permuted = new WeeklyTrainingOrder(base.club(), 1, base.allocation(), List.of(other, base.targets().getFirst()));
            assertEquals(expected.get(player.id()), AttributeDevelopment.apply(player, development(player, 100, 0, 50), permuted, 1, 42, rules, 1));
        }
    }

    @Test void rejectsInvalidInputsAndAmbiguousAttributeTargets() throws Exception {
        var player = player(new CareerPlayerId("p"), 21, 50, NEUTRAL);
        var development = development(player, 60, 0, 50);
        var rules = DevelopmentRulesJson.bundled();
        var order = order(player.id(), 1, 2);
        assertThrows(IllegalArgumentException.class, () -> AttributeDevelopment.apply(player, development, order, -1, 42, rules, 1));
        for (double coach : new double[]{Double.NaN, Double.POSITIVE_INFINITY, 0, -1})
            assertThrows(IllegalArgumentException.class, () -> AttributeDevelopment.apply(player, development, order, 0, 42, rules, coach));
        var other = player(new CareerPlayerId("other"), 21, 50, NEUTRAL);
        assertThrows(IllegalArgumentException.class, () -> AttributeDevelopment.apply(player, development(other, 60, 0, 50), order, 0, 42, rules, 1));
        var duplicate = new WeeklyTrainingOrder(order.club(), 1, order.allocation(), List.of(new AttributeTarget(player.id(), AttributeKey.AIM), new AttributeTarget(player.id(), AttributeKey.REACTION)));
        assertThrows(IllegalArgumentException.class, () -> AttributeDevelopment.apply(player, development, duplicate, 0, 42, rules, 1));
        assertThrows(NullPointerException.class, () -> AttributeDevelopment.apply(null, development, order, 0, 42, rules, 1));
    }

    private static AttributeChange calculate(AttributeKey key, double value, double target, int age, Personality personality, double load, double morale, int slots, int series, double coach, double u) throws Exception {
        return AttributeDevelopment.calculate(key, value, target, age, personality, load, morale, slots, series, DevelopmentRulesJson.bundled(), coach, u);
    }

    private static CareerPlayer player(CareerPlayerId id, int age, double value, Personality personality) {
        return new CareerPlayer(id, id.value(), age, new Attributes(value, value, value, value, value, value, value, value, value, value), Disposition.NEUTRAL, personality, IglProfile.NEUTRAL);
    }

    private static PlayerDevelopment development(CareerPlayer player, double target, double load, double morale) {
        return new PlayerDevelopment(player.id(), player.age(), 1, Collections.nCopies(10, target), Collections.nCopies(7, 50.0), load, morale);
    }

    private static WeeklyTrainingOrder order(CareerPlayerId player, int week, int slots) {
        return new WeeklyTrainingOrder(new ClubId("club"), week, new TrainingPlan((week - 1) % 4 + 1, slots == 0 ? List.of() : List.of(new TrainingAllocation(TrainingAllocation.Category.ATTRIBUTE, slots))), slots == 0 ? List.of() : List.of(new AttributeTarget(player, AttributeKey.AIM)));
    }
}
