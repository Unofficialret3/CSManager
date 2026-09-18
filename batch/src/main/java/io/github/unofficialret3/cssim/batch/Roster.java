package io.github.unofficialret3.cssim.batch;

import io.github.unofficialret3.cssim.engine.core.Attributes;
import java.util.List;
import io.github.unofficialret3.cssim.engine.core.Disposition;
import io.github.unofficialret3.cssim.engine.igl.IglProfile;
import java.util.Objects;

/**
 * Immutable five-player input, separate from per-round mutable engine players.
 * @param name nonblank team name
 * @param players five named players in stable slot order
 * @param iglName the designated IGL's player name (roadmap I, P5), or blank for no
 *                designation
 */
public record Roster(String name, List<Member> players, String iglName) {
    /**
     * Creates a roster with no IGL designation (roadmap I, P0-P4 behavior,
     * unchanged) - every caller predating roadmap I's P5.
     * @param name team name
     * @param players five named players in slot order
     */
    public Roster(String name, List<Member> players) {
        this(name, players, "");
    }

    /**
     * Copies and validates a roster.
     * @param name team name
     * @param players five distinct player names in slot order
     * @param iglName the designated IGL's player name (roadmap I, P5), or blank for
     *                no designation - stable identity, not the current CT/T side
     * @throws NullPointerException if an argument or member is null
     * @throws IllegalArgumentException if names are blank/duplicate, the size is not
     *                five, or {@code iglName} is non-blank and matches no member
     */
    public Roster {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(iglName, "iglName");
        players = List.copyOf(players);
        if (name.isBlank() || players.size() != 5) throw new IllegalArgumentException("Roster needs a name and five players");
        for (int i = 0; i < players.size(); i++) {
            for (int j = 0; j < i; j++) {
                if (players.get(i).name().equals(players.get(j).name())) throw new IllegalArgumentException("Duplicate player name");
            }
        }
        if (!iglName.isBlank() && players.stream().noneMatch(m -> m.name().equals(iglName))) {
            throw new IllegalArgumentException("Unknown IGL name: " + iglName);
        }
    }

    /**
     * One roster slot; equipment remains C5's shared weapon until economy exists.
     * @param name nonblank player name
     * @param attributes the eight implemented skills
     * @param disposition personal tactical preferences
     * @param role catalog name, or blank for no assignment
     * @param zone assigned zone, or blank for an unpinned role
     * @param iglProfile this player's IGL leadership style (roadmap I, P5)
     */
    public record Member(String name, Attributes attributes, Disposition disposition, String role, String zone, IglProfile iglProfile) {
        /**
         * Creates a neutral, unassigned member for existing callers.
         * @param name player name
         * @param attributes skill values
         * @throws NullPointerException if an argument is null
         * @throws IllegalArgumentException if the name is blank
         */
        public Member(String name, Attributes attributes) {
            this(name, attributes, Disposition.NEUTRAL, "", "", IglProfile.NEUTRAL);
        }

        /**
         * Creates a member with no {@link IglProfile} (roadmap I, P0-P4 behavior,
         * unchanged) - every caller predating roadmap I's P5.
         * @param name player name
         * @param attributes skill values
         * @param disposition personal preferences
         * @param role catalog name or blank
         * @param zone assigned zone or blank
         */
        public Member(String name, Attributes attributes, Disposition disposition, String role, String zone) {
            this(name, attributes, disposition, role, zone, IglProfile.NEUTRAL);
        }

        /**
         * Validates a roster member.
         * @param name player name
         * @param attributes skill values
         * @param disposition personal preferences
         * @param role catalog name or blank
         * @param zone assigned zone or blank
         * @param iglProfile this player's IGL leadership style (roadmap I, P5) -
         *                   every player gets a valid profile, even when inactive
         * @throws NullPointerException if any argument is null
         * @throws IllegalArgumentException if the name is blank or a zone has no role
         */
        public Member {
            Objects.requireNonNull(name, "name");
            Objects.requireNonNull(attributes, "attributes");
            Objects.requireNonNull(disposition); Objects.requireNonNull(role); Objects.requireNonNull(zone);
            Objects.requireNonNull(iglProfile, "iglProfile");
            if (role.isBlank() && !zone.isBlank()) throw new IllegalArgumentException("Zone requires a role");
            if (name.isBlank()) throw new IllegalArgumentException("Player name must not be blank");
        }
    }
}
