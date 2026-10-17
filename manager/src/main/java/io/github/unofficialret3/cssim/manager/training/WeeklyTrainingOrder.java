package io.github.unofficialret3.cssim.manager.training;

import io.github.unofficialret3.cssim.engine.core.Disposition.DispositionAxis;
import io.github.unofficialret3.cssim.manager.training.TrainingAllocation.Category;
import io.github.unofficialret3.cssim.manager.training.TrainingTarget.*;
import io.github.unofficialret3.cssim.manager.world.*;
import java.util.*;

/** Club-wide weekly slot allocation with career-identified player targets.
 * @param club training club identity
 * @param absoluteWeek positive career week
 * @param allocation five-slot club plan in the corresponding four-week local season calendar
 * @param targets one target per training player and booked developmental category
 */
public record WeeklyTrainingOrder(ClubId club, int absoluteWeek, TrainingPlan allocation,
                                  List<TrainingTarget> targets) {
    /** Copies targets and validates the local and absolute calendar relationship.
     * @throws NullPointerException if any component or target is null
     * @throws IllegalArgumentException if the absolute week is nonpositive or disagrees with the plan week
     */
    public WeeklyTrainingOrder {
        Objects.requireNonNull(club); Objects.requireNonNull(allocation);
        targets = List.copyOf(targets);
        if (absoluteWeek < 1 || allocation.week() != (absoluteWeek - 1) % 4 + 1 && allocation.week() != (absoluteWeek - 1) % TrainingPlan.MAX_WEEK + 1)
            throw new IllegalArgumentException("Training calendar weeks disagree");
    }

    /** Validates exact player/category coverage and loaded map membership before an order takes effect.
     * @param world current world whose training roster is being frozen
     * @param mapIds loaded map pool in content order
     * @throws NullPointerException if world, mapIds or a pool entry is null
     * @throws IllegalArgumentException for unknown clubs, foreign players, missing or duplicate targets,
     *         unbooked categories, unknown maps or a positive tactics allocation
     */
    public void validate(WorldState world, List<String> mapIds) {
        Objects.requireNonNull(world); mapIds = List.copyOf(mapIds);
        var roster = trainingRoster(world, club);
        if (allocation.slotsFor(Category.TACTICS) > 0)
            throw new IllegalArgumentException("Tactics training has no development effect");
        var seen = new LinkedHashMap<CareerPlayerId, EnumSet<Category>>();
        for (var target : targets) {
            var category = categoryOf(target);
            if (!roster.contains(target.player())) throw new IllegalArgumentException("Foreign training player");
            if (allocation.slotsFor(category) == 0) throw new IllegalArgumentException("Target category is not booked");
            if (target instanceof MapTarget map && !mapIds.contains(map.mapId()))
                throw new IllegalArgumentException("Training map is outside the loaded pool");
            if (!seen.computeIfAbsent(target.player(), ignored -> EnumSet.noneOf(Category.class)).add(category))
                throw new IllegalArgumentException("Duplicate player/category training target");
        }
        for (var player : roster) {
            for (var category : List.of(Category.ATTRIBUTE, Category.DISPOSITION, Category.MAP_KNOWLEDGE)) {
                if (allocation.slotsFor(category) > 0 && !seen.getOrDefault(player, EnumSet.noneOf(Category.class)).contains(category))
                    throw new IllegalArgumentException("Missing player/category training target");
            }
        }
    }

    /** Resolves legacy allocations to Aim, neutral aggression and the first content map.
     * Targets use sorted career IDs so lineup slot changes cannot change the resolved order.
     * @param club training club identity
     * @param absoluteWeek positive career week
     * @param allocation legacy category allocation
     * @param world current world supplying the training roster
     * @param mapIds loaded maps in content order
     * @return complete validated order
     * @throws NullPointerException if any argument or pool entry is null
     * @throws IllegalArgumentException if the calendar is inconsistent, club is unknown,
     *         tactics is booked or map training is booked without a loaded map
     */
    public static WeeklyTrainingOrder fromLegacy(ClubId club, int absoluteWeek, TrainingPlan allocation,
                                                 WorldState world, List<String> mapIds) {
        Objects.requireNonNull(allocation); mapIds = List.copyOf(mapIds);
        if (allocation.slotsFor(Category.MAP_KNOWLEDGE) > 0 && mapIds.isEmpty())
            throw new IllegalArgumentException("Map training requires a loaded map");
        var targets = new ArrayList<TrainingTarget>();
        for (var player : trainingRoster(world, club)) {
            if (allocation.slotsFor(Category.ATTRIBUTE) > 0) targets.add(new AttributeTarget(player, AttributeKey.AIM));
            if (allocation.slotsFor(Category.DISPOSITION) > 0) targets.add(new DispositionTarget(player, DispositionAxis.AGGRESSION, 0));
            if (allocation.slotsFor(Category.MAP_KNOWLEDGE) > 0) targets.add(new MapTarget(player, mapIds.getFirst()));
        }
        var order = new WeeklyTrainingOrder(club, absoluteWeek, allocation, targets);
        order.validate(world, mapIds);
        return order;
    }

    /** Internal roster seam: training covers every registered player of the club, including the bench. */
    private static List<CareerPlayerId> trainingRoster(WorldState world, ClubId club) {
        return world.club(club).registeredRoster().stream().sorted().toList();
    }

    /** Internal exhaustive category mapping keeps target dispatch within the sealed hierarchy. */
    private static Category categoryOf(TrainingTarget target) {
        return switch (target) {
            case AttributeTarget ignored -> Category.ATTRIBUTE;
            case DispositionTarget ignored -> Category.DISPOSITION;
            case MapTarget ignored -> Category.MAP_KNOWLEDGE;
        };
    }
}
