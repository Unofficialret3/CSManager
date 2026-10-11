package io.github.unofficialret3.cssim.manager.training;

import io.github.unofficialret3.cssim.manager.data.PrototypeRulesJson;
import io.github.unofficialret3.cssim.manager.world.*;
import io.github.unofficialret3.cssim.manager.training.TrainingAllocation.Category;
import io.github.unofficialret3.cssim.manager.training.TrainingTarget.*;
import io.github.unofficialret3.cssim.engine.core.Disposition.DispositionAxis;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class WeeklyTrainingOrderTest {
    private final WorldState world;
    private final Club club;
    private final List<String> maps = List.of("Map3", "Map1");

    WeeklyTrainingOrderTest() throws Exception {
        world = WorldGenerator.generate(42, PrototypeRulesJson.bundled());
        club = world.clubs().getFirst();
    }

    private TrainingPlan plan(Category category, int slots) {
        return new TrainingPlan(1, List.of(new TrainingAllocation(category, slots)));
    }

    private List<TrainingTarget> attributeTargets() {
        return club.activeRoster().stream().<TrainingTarget>map(id -> new AttributeTarget(id, AttributeKey.AIM)).toList();
    }

    @Test void fiveClubSlotsTrainEveryPlayerWithoutMultiplyingTheSlotPool() {
        var allocation = new TrainingPlan(1, List.of(new TrainingAllocation(Category.ATTRIBUTE, 3),
                new TrainingAllocation(Category.MAP_KNOWLEDGE, 1), new TrainingAllocation(Category.RECOVERY, 1)));
        var targets = new ArrayList<>(attributeTargets());
        club.activeRoster().forEach(id -> targets.add(new MapTarget(id, "Map3")));
        assertDoesNotThrow(() -> new WeeklyTrainingOrder(club.id(), 1, allocation, targets).validate(world, maps));
        assertThrows(IllegalArgumentException.class, () -> new TrainingPlan(1, List.of(
                new TrainingAllocation(Category.ATTRIBUTE, 3), new TrainingAllocation(Category.RECOVERY, 3))));
    }

    @Test void requiresExactlyOneTargetPerPlayerAndBookedCategory() {
        var missing = new ArrayList<>(attributeTargets()); missing.removeLast();
        assertThrows(IllegalArgumentException.class, () -> new WeeklyTrainingOrder(club.id(), 1, plan(Category.ATTRIBUTE, 3), missing).validate(world, maps));
        var duplicate = new ArrayList<>(attributeTargets());
        duplicate.add(new AttributeTarget(club.activeRoster().getFirst(), AttributeKey.RIFLING));
        assertThrows(IllegalArgumentException.class, () -> new WeeklyTrainingOrder(club.id(), 1, plan(Category.ATTRIBUTE, 3), duplicate).validate(world, maps));
        assertThrows(IllegalArgumentException.class, () -> new WeeklyTrainingOrder(club.id(), 1, TrainingPlan.empty(1), attributeTargets()).validate(world, maps));
    }

    @Test void rejectsForeignPlayersAndMapsOutsideThePool() {
        var foreign = new ArrayList<>(attributeTargets());
        foreign.set(0, new AttributeTarget(world.clubs().get(1).activeRoster().getFirst(), AttributeKey.AIM));
        assertThrows(IllegalArgumentException.class, () -> new WeeklyTrainingOrder(club.id(), 1, plan(Category.ATTRIBUTE, 1), foreign).validate(world, maps));
        var unknownMaps = club.activeRoster().stream().<TrainingTarget>map(id -> new MapTarget(id, "missing")).toList();
        assertThrows(IllegalArgumentException.class, () -> new WeeklyTrainingOrder(club.id(), 1, plan(Category.MAP_KNOWLEDGE, 1), unknownMaps).validate(world, maps));
    }

    @Test void recoveryAndUnusedSlotsNeedNoTargetsButTacticsCannotBecomeEffective() {
        assertDoesNotThrow(() -> new WeeklyTrainingOrder(club.id(), 1, TrainingPlan.empty(1), List.of()).validate(world, maps));
        assertDoesNotThrow(() -> new WeeklyTrainingOrder(club.id(), 1, plan(Category.RECOVERY, 5), List.of()).validate(world, maps));
        assertThrows(IllegalArgumentException.class, () -> new WeeklyTrainingOrder(club.id(), 1, plan(Category.TACTICS, 1), List.of()).validate(world, maps));
    }

    @Test void dispositionTargetsRequireFiniteValuesInsideTheAxisRange() {
        for (double invalid : new double[]{Double.NaN, Double.POSITIVE_INFINITY, -1.01, 1.01})
            assertThrows(IllegalArgumentException.class, () -> new DispositionTarget(club.activeRoster().getFirst(), DispositionAxis.AGGRESSION, invalid));
        for (double valid : new double[]{-1, 0, 1}) {
            var targets = club.activeRoster().stream().<TrainingTarget>map(id -> new DispositionTarget(id, DispositionAxis.AGGRESSION, valid)).toList();
            assertDoesNotThrow(() -> new WeeklyTrainingOrder(club.id(), 1, plan(Category.DISPOSITION, 2), targets).validate(world, maps));
        }
    }

    @Test void absoluteWeekUsesTheFourWeekLocalCalendar() {
        assertDoesNotThrow(() -> new WeeklyTrainingOrder(club.id(), 5, TrainingPlan.empty(1), List.of()).validate(world, maps));
        assertDoesNotThrow(() -> new WeeklyTrainingOrder(club.id(), 8, TrainingPlan.empty(4), List.of()).validate(world, maps));
        assertThrows(IllegalArgumentException.class, () -> new WeeklyTrainingOrder(club.id(), 0, TrainingPlan.empty(1), List.of()));
        assertThrows(IllegalArgumentException.class, () -> new WeeklyTrainingOrder(club.id(), 6, TrainingPlan.empty(1), List.of()));
    }

    @Test void legacyDefaultsAreCareerIdentifiedAndIndependentOfLineupSlots() {
        var allocation = new TrainingPlan(1, List.of(new TrainingAllocation(Category.ATTRIBUTE, 2),
                new TrainingAllocation(Category.DISPOSITION, 1), new TrainingAllocation(Category.MAP_KNOWLEDGE, 1)));
        var order = WeeklyTrainingOrder.fromLegacy(club.id(), 5, allocation, world, maps);
        for (var id : club.activeRoster()) {
            assertTrue(order.targets().contains(new AttributeTarget(id, AttributeKey.AIM)));
            assertTrue(order.targets().contains(new DispositionTarget(id, DispositionAxis.AGGRESSION, 0)));
            assertTrue(order.targets().contains(new MapTarget(id, "Map3")));
        }
        assertEquals(15, order.targets().size());
        var reversed = new ArrayList<>(club.activeRoster()); Collections.reverse(reversed);
        var moved = world.withClub(new Club(club.id(), club.name(), reversed, club.designatedIgl()));
        assertEquals(order, WeeklyTrainingOrder.fromLegacy(club.id(), 5, allocation, moved, maps));
        assertThrows(IllegalArgumentException.class, () -> WeeklyTrainingOrder.fromLegacy(club.id(), 1, plan(Category.MAP_KNOWLEDGE, 1), world, List.of()));
    }

    @Test void targetListIsCopiedBeforeValidation() {
        var targets = new ArrayList<>(attributeTargets());
        var order = new WeeklyTrainingOrder(club.id(), 1, plan(Category.ATTRIBUTE, 1), targets);
        targets.clear();
        assertDoesNotThrow(() -> order.validate(world, maps));
        assertThrows(UnsupportedOperationException.class, () -> order.targets().clear());
    }
}
