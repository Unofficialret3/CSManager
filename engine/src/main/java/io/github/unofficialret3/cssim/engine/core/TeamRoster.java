package io.github.unofficialret3.cssim.engine.core;

import java.util.List;
import java.util.Objects;

/** Persistent roster with explicit, replay-affecting player order.
 * @param id team identity
 * @param players exactly five distinct player identities in roster-slot order
 */
public record TeamRoster(TeamId id, List<PlayerId> players) {
    /** Validates and copies the roster.
     * @throws NullPointerException if any input or player is null
     * @throws IllegalArgumentException if the roster is not five distinct players
     */
    public TeamRoster {
        Objects.requireNonNull(id, "id");
        players = List.copyOf(players);
        if (players.size() != 5) throw new IllegalArgumentException("A team needs five players");
        for (int i = 0; i < players.size(); i++) {
            if (players.subList(0, i).contains(players.get(i)))
                throw new IllegalArgumentException("Duplicate player: " + players.get(i));
        }
    }
}
