package io.github.unofficialret3.cssim.manager.match;
import io.github.unofficialret3.cssim.manager.world.*;
import io.github.unofficialret3.cssim.manager.tournament.FixtureId;
import io.github.unofficialret3.cssim.batch.MatchStatistics;
import java.util.*;
/** Official terminal series result. Only the validated package-local adapter constructs
 * this value; callers cannot fabricate an official result through the public API.
 */
public final class CompletedSeries {
    private final FixtureId fixtureId;
    private final String snapshotHash;
    private final ClubId winner;
    private final int scoreA;
    private final int scoreB;
    private final List<PlayerResult> players;
    private final String eventHash;
    private final String replayJson;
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
    /** Restricted to the adapter package after terminal engine/seed/content validation. */
    CompletedSeries(FixtureId fixtureId,String snapshotHash,ClubId winner,int scoreA,int scoreB,List<PlayerResult> players,String eventHash,String replayJson) {
        Objects.requireNonNull(fixtureId);Objects.requireNonNull(winner);Objects.requireNonNull(snapshotHash);Objects.requireNonNull(eventHash);Objects.requireNonNull(replayJson);players=List.copyOf(players);
        if(scoreA<0||scoreB<0||scoreA==scoreB||players.size()!=10||players.stream().map(PlayerResult::careerId).distinct().count()!=10||!snapshotHash.matches("[a-f0-9]{64}")||!eventHash.matches("[a-f0-9]{64}")||replayJson.isBlank())throw new IllegalArgumentException("Invalid completed series");
        this.fixtureId=fixtureId;
        this.snapshotHash=snapshotHash;
        this.winner=winner;
        this.scoreA=scoreA;
        this.scoreB=scoreB;
        this.players=players;
        this.eventHash=eventHash;
        this.replayJson=replayJson;
    }
    /** Rebuilds a stored official result at the persistence boundary, checking everything that can be checked without replaying.
     * The frozen snapshot it belongs to must be supplied: hash, winner, score direction and the ten career identities must agree with it.
     * Replaying the stored input journal to prove the event hash is a separate, explicit verification step.
     * @param prepared the snapshot this result belongs to
     * @param winner career winner
     * @param scoreA engine team A map wins
     * @param scoreB engine team B map wins
     * @param players ten career-associated statlines in roster order
     * @param eventHash stored full event-stream digest
     * @param replayJson stored accepted input journal and frozen setup
     * @return the result, equal to the one that was stored
     * @throws NullPointerException if an argument is null
     * @throws IllegalArgumentException if the parts disagree with the snapshot or with each other
     */
    public static CompletedSeries restore(PreparedMatch prepared,ClubId winner,int scoreA,int scoreB,List<PlayerResult> players,String eventHash,String replayJson) {
        Objects.requireNonNull(prepared);Objects.requireNonNull(winner);
        if(!List.of(prepared.clubA(),prepared.clubB()).contains(winner)||(scoreA>scoreB)!=winner.equals(prepared.clubA()))throw new IllegalArgumentException("Stored winner disagrees with the score");
        if(!players.stream().map(PlayerResult::careerId).toList().equals(new ArrayList<>(prepared.playerIds().values())))throw new IllegalArgumentException("Stored statlines disagree with the snapshot roster");
        for(var p:players)if(!prepared.playerIds().get(p.stats().id()).equals(p.careerId()))throw new IllegalArgumentException("Stored statline is mapped to the wrong career");
        return new CompletedSeries(prepared.fixtureId(),prepared.snapshotHash(),winner,scoreA,scoreB,players,eventHash,replayJson);
    }
    /** Marker stored instead of the replay of a series nobody steered. */
    public static final String COMPACT_REPLAY="{}";
    /** Drops the replay text of a series that no human steered: its snapshot and seed reproduce it exactly, so storing it would only cost memory.
     * @return the same result with {@link #COMPACT_REPLAY} as replay
     */
    public CompletedSeries compact() { return replayJson.equals(COMPACT_REPLAY)?this:new CompletedSeries(fixtureId,snapshotHash,winner,scoreA,scoreB,players,eventHash,COMPACT_REPLAY); }
    /** Tells whether the replay text was dropped.
     * @return true if the result carries only the marker
     */
    public boolean isCompact() { return replayJson.equals(COMPACT_REPLAY); }
    /** Returns the official fixture.
     * @return official fixture
     */
    public FixtureId fixtureId() { return fixtureId; }
    /** Returns the frozen input digest.
     * @return frozen input digest
     */
    public String snapshotHash() { return snapshotHash; }
    /** Returns the career winner.
     * @return career winner
     */
    public ClubId winner() { return winner; }
    /** Returns the engine team A map wins.
     * @return engine team A map wins
     */
    public int scoreA() { return scoreA; }
    /** Returns the engine team B map wins.
     * @return engine team B map wins
     */
    public int scoreB() { return scoreB; }
    /** Returns the career-associated statlines.
     * @return career-associated statlines
     */
    public List<PlayerResult> players() { return players; }
    /** Returns the full event-stream digest.
     * @return full event-stream digest
     */
    public String eventHash() { return eventHash; }
    /** Returns the accepted input journal and frozen setup.
     * @return accepted input journal and frozen setup
     */
    public String replayJson() { return replayJson; }
    /** Compares immutable evidence and outcome, supporting exact duplicate detection.
     * @param other candidate result
     * @return whether every outcome/evidence field agrees
     */
    @Override public boolean equals(Object other) {
        return other instanceof CompletedSeries r && fixtureId.equals(r.fixtureId)&&snapshotHash.equals(r.snapshotHash)&&winner.equals(r.winner)&&scoreA==r.scoreA&&scoreB==r.scoreB&&players.equals(r.players)&&eventHash.equals(r.eventHash)&&replayJson.equals(r.replayJson);
    }
    /** Hashes immutable result evidence.
     * @return value hash
     */
    @Override public int hashCode() { return Objects.hash(fixtureId,snapshotHash,winner,scoreA,scoreB,players,eventHash,replayJson); }
}
