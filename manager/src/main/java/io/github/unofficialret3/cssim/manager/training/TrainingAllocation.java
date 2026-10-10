package io.github.unofficialret3.cssim.manager.training;
import java.util.Objects;
/** Slots a club commits to one training category in a week.
 * @param category training focus
 * @param slots committed slots, at least one
 */
public record TrainingAllocation(Category category,int slots) {
    /** Training foci of the early planning decision; none of them changes a player before Step 3. */
    public enum Category {
        /** Match attributes. */ ATTRIBUTE,
        /** Match dispositions. */ DISPOSITION,
        /** Map knowledge. */ MAP_KNOWLEDGE,
        /** Team tactics. */ TACTICS,
        /** Recovery. */ RECOVERY
    }
    /** Validates the allocation.
     * @throws NullPointerException if category is null
     * @throws IllegalArgumentException if slots is below one
     */
    public TrainingAllocation { Objects.requireNonNull(category);if(slots<1)throw new IllegalArgumentException("A training allocation needs at least one slot"); }
}
