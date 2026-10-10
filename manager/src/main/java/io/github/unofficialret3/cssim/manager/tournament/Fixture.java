package io.github.unofficialret3.cssim.manager.tournament;
import io.github.unofficialret3.cssim.manager.world.ClubId;
import java.util.*;
/** Scheduled series with immutable seed, possibly awaiting earlier-round winners.
 * @param id official identity
 * @param seed series seed
 * @param clubA first participant if resolved
 * @param clubB second participant if resolved
 * @param winner accepted winner if complete
 */
public record Fixture(FixtureId id,long seed,Optional<ClubId> clubA,Optional<ClubId> clubB,Optional<ClubId> winner) {
    /** Validates participant and outcome coherence.
     * @throws NullPointerException if an input is null
     * @throws IllegalArgumentException for selfplay or unresolved/foreign winner
     */
    public Fixture { Objects.requireNonNull(id);Objects.requireNonNull(clubA);Objects.requireNonNull(clubB);Objects.requireNonNull(winner);
        if(clubA.isPresent()&&clubA.equals(clubB))throw new IllegalArgumentException("Self play");
        if(winner.isPresent()&&(clubA.isEmpty()||clubB.isEmpty()||(!winner.equals(clubA)&&!winner.equals(clubB))))throw new IllegalArgumentException("Invalid fixture winner"); }
    /** Reports readiness for a fresh series.
     * @return both participants resolved and no result yet
     */
    public boolean ready() { return clubA.isPresent()&&clubB.isPresent()&&winner.isEmpty(); }
}
