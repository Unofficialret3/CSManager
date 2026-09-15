package io.github.unofficialret3.cssim.batch;

import io.github.unofficialret3.cssim.engine.core.Attributes;
import java.util.List;
import io.github.unofficialret3.cssim.engine.core.Disposition;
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
     * @param attributes the eight implemented skills
     * @param disposition personal tactical preferences
     * @param role catalog name, or blank for no assignment
     * @param zone assigned zone, or blank for an unpinned role
     */
    public record Member(String name, Attributes attributes, Disposition disposition, String role, String zone) {
        /**
         * Creates a neutral, unassigned member for existing callers.
         * @param name player name
         * @param attributes skill values
         * @throws NullPointerException if an argument is null
         * @throws IllegalArgumentException if the name is blank
         */
        public Member(String name, Attributes attributes) {
            this(name, attributes, Disposition.NEUTRAL, "", "");
        }

        /**
         * Validates a roster member.
         * @param name player name
         * @param attributes skill values
         * @param disposition personal preferences
         * @param role catalog name or blank
         * @param zone assigned zone or blank
         * @throws NullPointerException if any argument is null
         * @throws IllegalArgumentException if the name is blank or a zone has no role
         */
        public Member {
            Objects.requireNonNull(name, "name");
            Objects.requireNonNull(attributes, "attributes");
            Objects.requireNonNull(disposition); Objects.requireNonNull(role); Objects.requireNonNull(zone);
            if (role.isBlank() && !zone.isBlank()) throw new IllegalArgumentException("Zone requires a role");
            if (name.isBlank()) throw new IllegalArgumentException("Player name must not be blank");
        }
    }
}
