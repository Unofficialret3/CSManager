package io.github.unofficialret3.cssim.manager.season;
import io.github.unofficialret3.cssim.manager.tournament.TournamentId;
import io.github.unofficialret3.cssim.manager.world.CareerPlayerId;
import java.util.Objects;
/** One title won by one career: the five players who won the final series of a tournament each receive one.
 * @param player the winning career
 * @param tournament the tournament that was won
 * @param seasonIndex one-based season of the tournament
 * @param points one point for an ordinary title, three for a Major
 */
public record Trophy(CareerPlayerId player,TournamentId tournament,int seasonIndex,int points) {
    /** Validates the title.
     * @throws NullPointerException if an identity is null
     * @throws IllegalArgumentException if the season or points are not positive
     */
    public Trophy { Objects.requireNonNull(player);Objects.requireNonNull(tournament);if(seasonIndex<1||points<1)throw new IllegalArgumentException("Invalid trophy"); }
}
