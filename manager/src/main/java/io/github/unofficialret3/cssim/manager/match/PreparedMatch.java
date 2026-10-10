package io.github.unofficialret3.cssim.manager.match;
import io.github.unofficialret3.cssim.manager.world.*;
import io.github.unofficialret3.cssim.manager.tournament.FixtureId;
import io.github.unofficialret3.cssim.engine.core.PlayerId;
import io.github.unofficialret3.cssim.batch.MatchInputs;
import java.util.*;
/** Frozen career-to-engine series boundary.
 * @param fixtureId official fixture
 * @param revision world revision before match start
 * @param seed immutable fixture seed
 * @param clubA career club represented by engine team A
 * @param clubB career club represented by engine team B
 * @param playerIds match-local to career identities, in roster order
 * @param inputs frozen engine inputs
 * @param snapshotHash canonical setup and identity digest
 */
public record PreparedMatch(FixtureId fixtureId,long revision,long seed,ClubId clubA,ClubId clubB,Map<PlayerId,CareerPlayerId> playerIds,MatchInputs inputs,String snapshotHash) {
    /** Copies the identity map and validates complete mapping.
     * @throws NullPointerException if input is null
     * @throws IllegalArgumentException for invalid revision, identities or mapping
     */
    public PreparedMatch {
        Objects.requireNonNull(fixtureId);Objects.requireNonNull(clubA);Objects.requireNonNull(clubB);Objects.requireNonNull(inputs);Objects.requireNonNull(snapshotHash);
        playerIds=Collections.unmodifiableMap(new LinkedHashMap<>(playerIds));
        if(revision<0||clubA.equals(clubB)||playerIds.size()!=10||playerIds.values().stream().distinct().count()!=10||!snapshotHash.matches("[a-f0-9]{64}"))throw new IllegalArgumentException("Invalid prepared match");
        var ids=new ArrayList<>(inputs.setup().teamA().players());ids.addAll(inputs.setup().teamB().players());
        if(!new ArrayList<>(playerIds.keySet()).equals(ids)||playerIds.values().stream().anyMatch(Objects::isNull))throw new IllegalArgumentException("Invalid career ID mapping");
    }
}
