package io.github.unofficialret3.cssim.manager.development;

import io.github.unofficialret3.cssim.manager.world.WorldState;
import java.util.Objects;

/** One atomic immutable weekly settlement; callers publish all three values together.
 * @param world replacement career world
 * @param development replacement development and canonical journal
 * @param report this week's immutable evidence
 */
public record DevelopmentUpdate(WorldState world, DevelopmentState development, DevelopmentReport report) {
    /** Requires a complete atomic update.
     * @throws NullPointerException if any component is null
     */
    public DevelopmentUpdate { Objects.requireNonNull(world); Objects.requireNonNull(development); Objects.requireNonNull(report); }
}
