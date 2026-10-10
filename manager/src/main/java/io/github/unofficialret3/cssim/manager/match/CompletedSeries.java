package io.github.unofficialret3.cssim.manager.match;
import io.github.unofficialret3.cssim.manager.world.*;
import io.github.unofficialret3.cssim.manager.tournament.FixtureId;
import io.github.unofficialret3.cssim.batch.MatchStatistics;
import java.util.*;
/** Immutable terminal engine outcome; incomplete and aborted series never produce one.
 * @param fixtureId official fixture
 * @param snapshotHash identity of the frozen input
 * @param winner career club winner
 * @param scoreA team A map wins
 * @param scoreB team B map wins
 * @param players all ten career-associated player statlines
 * @param eventHash full engine event hash
 * @param replayJson accepted decision journal and frozen replay setup
 */
public record CompletedSeries(FixtureId fixtureId,String snapshotHash,ClubId winner,int scoreA,int scoreB,List<PlayerResult> players,String eventHash,String replayJson) {
    /** One complete engine statline associated with its career identity.
     * @param careerId persistent player identity
     * @param stats engine-derived per-series statistics
     */
    public record PlayerResult(CareerPlayerId careerId,MatchStatistics.PlayerMatchStats stats) {
        /** Requires complete associations.
         * @throws NullPointerException if input is null
         */
        public PlayerResult { Objects.requireNonNull(careerId);Objects.requireNonNull(stats); }
    }
    /** Validates terminal result shape.
     * @throws NullPointerException if input is null
     * @throws IllegalArgumentException if scores, hashes or players are invalid
     */
    public CompletedSeries {
        Objects.requireNonNull(fixtureId);Objects.requireNonNull(winner);Objects.requireNonNull(snapshotHash);Objects.requireNonNull(eventHash);Objects.requireNonNull(replayJson);players=List.copyOf(players);
        if(scoreA<0||scoreB<0||scoreA==scoreB||players.size()!=10||players.stream().map(PlayerResult::careerId).distinct().count()!=10||!snapshotHash.matches("[a-f0-9]{64}")||!eventHash.matches("[a-f0-9]{64}")||replayJson.isBlank())throw new IllegalArgumentException("Invalid completed series");
    }
}
