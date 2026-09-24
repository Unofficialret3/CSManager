package io.github.unofficialret3.cssim.engine.core;

import java.util.Objects;

/** The two persistent teams' current playing sides.
 * @param terrorists team currently playing T
 * @param counterTerrorists team currently playing CT
 */
public record SideAssignment(TeamId terrorists, TeamId counterTerrorists) {
    /** Validates that the sides belong to different teams.
     * @throws NullPointerException if either team is null
     * @throws IllegalArgumentException if both sides name the same team
     */
    public SideAssignment {
        Objects.requireNonNull(terrorists, "terrorists");
        Objects.requireNonNull(counterTerrorists, "counterTerrorists");
        if (terrorists.equals(counterTerrorists)) throw new IllegalArgumentException("Teams must differ");
    }
    /** Resolves the current team for a side.
     * @param side playing side
     * @return persistent team identity
     * @throws NullPointerException if side is null
     */
    public TeamId teamOn(Side side) {
        return switch (side) { case T -> terrorists; case CT -> counterTerrorists; };
    }
    /** Resolves a participating team's current side.
     * @param team persistent identity
     * @return current side
     * @throws NullPointerException if team is null
     * @throws IllegalArgumentException if team does not participate
     */
    public Side sideOf(TeamId team) {
        Objects.requireNonNull(team, "team");
        if (terrorists.equals(team)) return Side.T;
        if (counterTerrorists.equals(team)) return Side.CT;
        throw new IllegalArgumentException("Unknown team: " + team);
    }
    /** Exchanges sides while preserving team identities.
     * @return swapped assignment
     */
    public SideAssignment swapped() { return new SideAssignment(counterTerrorists, terrorists); }
}
