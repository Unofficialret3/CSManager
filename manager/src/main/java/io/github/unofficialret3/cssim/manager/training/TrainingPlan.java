package io.github.unofficialret3.cssim.manager.training;
import java.util.*;
/** Validated club-wide weekly slot allocation; concrete developmental targets live in {@link WeeklyTrainingOrder}.
 * @param week local season week in [1,26]
 * @param allocations distinct categories with their slots
 */
public record TrainingPlan(int week,List<TrainingAllocation> allocations) {
    /** Maximum slots per week (proposal). */
    public static final int MAX_SLOTS=5;
    /** Latest local season week a plan can name: the 26-week large-world season; the legacy month ends earlier. */
    public static final int MAX_WEEK=26;
    /** Copies and validates the plan.
     * @throws NullPointerException if allocations is null
     * @throws IllegalArgumentException for a bad week, duplicate categories or more than five slots in total
     */
    public TrainingPlan {
        allocations=List.copyOf(allocations);
        if(week<1||week>MAX_WEEK||allocations.stream().map(TrainingAllocation::category).distinct().count()!=allocations.size()||allocations.stream().mapToLong(TrainingAllocation::slots).sum()>MAX_SLOTS)throw new IllegalArgumentException("Invalid training plan");
    }
    /** Creates a plan without any training.
     * @param week calendar week
     * @return empty plan
     */
    public static TrainingPlan empty(int week) { return new TrainingPlan(week,List.of()); }
    /** Sums committed slots.
     * @return total slots in [0,5]
     */
    public int total() { return allocations.stream().mapToInt(TrainingAllocation::slots).sum(); }
    /** Reads one category.
     * @param category focus to look up
     * @return committed slots, zero if absent
     */
    public int slotsFor(TrainingAllocation.Category category) { return allocations.stream().filter(a->a.category()==category).mapToInt(TrainingAllocation::slots).sum(); }
}
