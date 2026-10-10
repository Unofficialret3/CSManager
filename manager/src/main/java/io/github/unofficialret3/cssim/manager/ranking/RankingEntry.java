package io.github.unofficialret3.cssim.manager.ranking;
import io.github.unofficialret3.cssim.manager.world.ClubId;
import java.util.Objects;
/** One club's current global ranking value.
 * @param club club identity
 * @param rating current integer rating (may be negative after losses)
 */
public record RankingEntry(ClubId club,int rating) {
    /** Requires club identity.
     * @throws NullPointerException if club is null
     */
    public RankingEntry { Objects.requireNonNull(club); }
}
