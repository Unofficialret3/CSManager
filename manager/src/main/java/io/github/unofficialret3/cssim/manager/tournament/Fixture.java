package io.github.unofficialret3.cssim.manager.tournament;
import io.github.unofficialret3.cssim.manager.world.ClubId;
import java.util.*;
/** Scheduled series with immutable seed, possibly awaiting earlier-round winners.
 * @param id official identity
 * @param seed series seed
 * @param clubA first participant if resolved
 * @param clubB second participant if resolved
 * @param winner accepted winner if complete
 * @param stage stage label such as {@code gA:r2}, {@code qf:1} or {@code final}; blank for the legacy eight-team bracket
 * @param bestOf maps in this series (1, 3 or 5), or 0 for the career's default length
 */
public record Fixture(FixtureId id,long seed,Optional<ClubId> clubA,Optional<ClubId> clubB,Optional<ClubId> winner,String stage,int bestOf) {
    /** Validates participant and outcome coherence.
     * @throws NullPointerException if an input is null
     * @throws IllegalArgumentException for selfplay, unresolved/foreign winner or an unsupported series length
     */
    public Fixture { Objects.requireNonNull(id);Objects.requireNonNull(clubA);Objects.requireNonNull(clubB);Objects.requireNonNull(winner);Objects.requireNonNull(stage);
        if(clubA.isPresent()&&clubA.equals(clubB))throw new IllegalArgumentException("Self play");
        if(bestOf!=0&&bestOf!=1&&bestOf!=3&&bestOf!=5)throw new IllegalArgumentException("Unsupported series length");
        if(winner.isPresent()&&(clubA.isEmpty()||clubB.isEmpty()||(!winner.equals(clubA)&&!winner.equals(clubB))))throw new IllegalArgumentException("Invalid fixture winner"); }
    /** Creates a fixture of the legacy eight-team bracket: no stage label and the career's default series length.
     * @param id official identity
     * @param seed series seed
     * @param clubA first participant if resolved
     * @param clubB second participant if resolved
     * @param winner accepted winner if complete
     */
    public Fixture(FixtureId id,long seed,Optional<ClubId> clubA,Optional<ClubId> clubB,Optional<ClubId> winner) { this(id,seed,clubA,clubB,winner,"",0); }
    /** Reports readiness for a fresh series.
     * @return both participants resolved and no result yet
     */
    public boolean ready() { return clubA.isPresent()&&clubB.isPresent()&&winner.isEmpty(); }
    /** Returns the loser of a completed series.
     * @return the participant who did not win, empty while undecided
     */
    public Optional<ClubId> loser() { return winner.isEmpty()?Optional.empty():winner.equals(clubA)?clubB:clubA; }
    /** Copies the fixture with participants and result replaced.
     * @param a new first participant
     * @param b new second participant
     * @param w new winner
     * @return fixture with the same identity, seed, stage and length
     */
    public Fixture with(Optional<ClubId> a,Optional<ClubId> b,Optional<ClubId> w) { return new Fixture(id,seed,a,b,w,stage,bestOf); }
}
