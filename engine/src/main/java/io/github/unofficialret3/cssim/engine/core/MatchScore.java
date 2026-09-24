package io.github.unofficialret3.cssim.engine.core;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/** Immutable persistent-team round-win tally (J-06, roadmap J3 &#167;8) — deliberately keyed
 * by {@link TeamId}, never {@link Side}, since a side swap must never transfer score
 * between teams. Used both for the cumulative map score and, separately, for one
 * overtime block's own local win count.
 * @param wins each participating team's current win count
 */
public record MatchScore(Map<TeamId, Integer> wins) {
    /** Validates shape.
     * @throws NullPointerException if wins or a key/value is null
     * @throws IllegalArgumentException if it does not name exactly two teams, or a count is negative
     */
    public MatchScore {
        wins = Map.copyOf(wins);
        if (wins.size() != 2) throw new IllegalArgumentException("Score tracks exactly two teams");
        for (var v : wins.values()) if (v < 0) throw new IllegalArgumentException("Negative score");
    }

    /** Creates a fresh 0-0 score for two teams.
     * @param a first team
     * @param b second team
     * @return zeroed score
     * @throws NullPointerException if either team is null
     * @throws IllegalArgumentException if the teams are equal
     */
    public static MatchScore initial(TeamId a, TeamId b) {
        Objects.requireNonNull(a); Objects.requireNonNull(b);
        if (a.equals(b)) throw new IllegalArgumentException("Teams must differ");
        return new MatchScore(Map.of(a, 0, b, 0));
    }

    /** Returns one team's current win count.
     * @param team persistent team
     * @return nonnegative win count
     * @throws NullPointerException if team is null
     * @throws IllegalArgumentException if team is unknown to this score
     */
    public int wins(TeamId team) {
        Integer v = wins.get(Objects.requireNonNull(team));
        if (v == null) throw new IllegalArgumentException("Unknown team: " + team);
        return v;
    }

    /** Returns a successor with one team's win count incremented by one.
     * @param winner the team that won this round
     * @return incremented score
     * @throws NullPointerException if winner is null
     * @throws IllegalArgumentException if winner is unknown to this score
     */
    public MatchScore increment(TeamId winner) {
        wins(winner); // validates
        var copy = new LinkedHashMap<>(wins);
        copy.merge(winner, 1, Integer::sum);
        return new MatchScore(copy);
    }

    /** Returns a successor with both teams reset to zero, keeping the same team identities.
     * @return zeroed score for the same two teams
     */
    public MatchScore zeroed() {
        var copy = new LinkedHashMap<TeamId, Integer>();
        for (var team : wins.keySet()) copy.put(team, 0);
        return new MatchScore(copy);
    }
}
