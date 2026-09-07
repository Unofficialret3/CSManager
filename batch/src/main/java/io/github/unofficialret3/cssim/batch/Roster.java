package io.github.unofficialret3.cssim.batch;

import io.github.unofficialret3.cssim.engine.core.Attributes;
import java.util.List;
import java.util.Objects;

/**
 * Immutable five-player input, separate from per-round mutable engine players.
 * @param name nonblank team name
 * @param players five named players in stable slot order
 */
public record Roster(String name, List<Member> players) {
    /**
     * Copies and validates a roster.
     * @param name team name
     * @param players five distinct player names in slot order
     * @throws NullPointerException if an argument or member is null
     * @throws IllegalArgumentException if names are blank/duplicate or the size is not five
     */
    public Roster {
        Objects.requireNonNull(name, "name");
        players = List.copyOf(players);
        if (name.isBlank() || players.size() != 5) throw new IllegalArgumentException("Roster needs a name and five players");
        for (int i = 0; i < players.size(); i++) {
            for (int j = 0; j < i; j++) {
                if (players.get(i).name().equals(players.get(j).name())) throw new IllegalArgumentException("Duplicate player name");
            }
        }
    }

    /**
     * One roster slot; equipment remains C5's shared weapon until economy exists.
     * @param name nonblank player name
     * @param attributes the six currently implemented skills
     */
    public record Member(String name, Attributes attributes) {
        /**
         * Validates a roster member.
         * @param name player name
         * @param attributes skill values
         * @throws NullPointerException if either argument is null
         * @throws IllegalArgumentException if the name is blank
         */
        public Member {
            Objects.requireNonNull(name, "name");
            Objects.requireNonNull(attributes, "attributes");
            if (name.isBlank()) throw new IllegalArgumentException("Player name must not be blank");
        }
    }
}
