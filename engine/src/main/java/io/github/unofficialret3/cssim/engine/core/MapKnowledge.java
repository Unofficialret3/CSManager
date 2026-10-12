package io.github.unofficialret3.cssim.engine.core;

import io.github.unofficialret3.cssim.engine.map.MapId;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/** Immutable player knowledge for one identified map, independent of career state.
 * @param mapId the map this snapshot describes
 * @param players player entries, stored in ascending numeric identity order
 */
public record MapKnowledge(MapId mapId, List<Entry> players) {
    /** Versioned policy identifying the meaning of the recorded values. */
    public static final String POLICY = "map-knowledge-v1";

    /** Validates and freezes a map snapshot without rounding its values.
     * @param mapId the identified map
     * @param players player entries in any order
     * @throws NullPointerException if any input or entry is null
     * @throws IllegalArgumentException if player identities are duplicated
     */
    public MapKnowledge {
        Objects.requireNonNull(mapId, "mapId");
        players = List.copyOf(players).stream()
                .sorted(Comparator.comparingInt(entry -> entry.playerId().value())).toList();
        for (int i = 1; i < players.size(); i++) {
            if (players.get(i - 1).playerId().equals(players.get(i).playerId()))
                throw new IllegalArgumentException("Duplicate knowledge player: " + players.get(i).playerId());
        }
    }

    /** One player's exact knowledge value on this map.
     * @param playerId match-local player identity
     * @param value finite knowledge in the inclusive range 0 to 100
     */
    public record Entry(PlayerId playerId, double value) {
        /** Validates an individual knowledge value.
         * @param playerId match-local identity
         * @param value finite knowledge in the inclusive range 0 to 100
         * @throws NullPointerException if playerId is null
         * @throws IllegalArgumentException if value is nonfinite or outside 0 to 100
         */
        public Entry {
            Objects.requireNonNull(playerId, "playerId");
            if (!Double.isFinite(value) || value < 0 || value > 100)
                throw new IllegalArgumentException("Knowledge must be finite and in [0,100]: " + value);
        }
    }

    /** Creates compatibility values of exactly 50 for an already identified map and roster.
     * @param mapId the known map identity
     * @param players the complete known roster
     * @return immutable neutral knowledge in ascending identity order
     * @throws NullPointerException if mapId, players or any player is null
     * @throws IllegalArgumentException if player identities are duplicated
     */
    public static MapKnowledge neutral(MapId mapId, List<PlayerId> players) {
        return new MapKnowledge(mapId, players.stream().map(id -> new Entry(id, 50.0)).toList());
    }

    /** Returns a recorded value; missing identities are never defaulted.
     * @param playerId identity to look up
     * @return that player's exact frozen knowledge
     * @throws NullPointerException if playerId is null
     * @throws IllegalArgumentException if playerId is not recorded
     */
    public double value(PlayerId playerId) {
        Objects.requireNonNull(playerId, "playerId");
        for (Entry entry : players) if (entry.playerId().equals(playerId)) return entry.value();
        throw new IllegalArgumentException("Unknown knowledge player: " + playerId);
    }

    /** Tests whether every entry carries the legacy compatibility value.
     * @return true when every value is exactly 50
     */
    public boolean isNeutral() {
        return players.stream().allMatch(entry -> entry.value() == 50.0);
    }

    /** Restricted to core input consumers so setup and simulator enforce the same exact coverage. */
    void validateFor(MapId expectedMap, List<PlayerId> expectedPlayers) {
        if (!mapId.equals(Objects.requireNonNull(expectedMap, "expectedMap")))
            throw new IllegalArgumentException("Knowledge map does not match supplied map: " + mapId);
        var sorted = expectedPlayers.stream().sorted(Comparator.comparingInt(PlayerId::value)).toList();
        if (!players.stream().map(Entry::playerId).toList().equals(sorted))
            throw new IllegalArgumentException("Knowledge must cover each supplied player exactly once");
    }
}
