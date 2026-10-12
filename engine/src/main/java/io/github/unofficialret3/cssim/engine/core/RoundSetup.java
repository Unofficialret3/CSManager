package io.github.unofficialret3.cssim.engine.core;

import io.github.unofficialret3.cssim.engine.ai.AiWeights;
import io.github.unofficialret3.cssim.engine.ai.RoleAssignment;
import io.github.unofficialret3.cssim.engine.combat.WeaponDefinition;
import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.Position;
import io.github.unofficialret3.cssim.engine.map.ZoneId;

import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Engine-owned, pure-engine-type description of one standard 5v5 round (roadmap I,
 * P1): map, weapon, ten players and their spawn positions/skills, role assignments and
 * AI scoring weights — though not literally everything a round needs to run, since
 * round timing rules and site zones are still hardcoded inside
 * {@link StandardRound#assemble} rather than carried by this type. Deliberately excludes
 * anything batch/viewer-specific (JSON, rosters, fingerprints, sweeps) — {@code
 * batch.Scenario} converts itself into one of these via {@code toRoundSetup()};
 * {@code engine} never depends on {@code batch}'s types (roadmap 1.1, CLAUDE.md).
 *
 * @param map             the map players spawn and move on
 * @param weapon          the shared weapon every player is treated as carrying
 *                        (roadmap 1.8/J: no economy/per-player loadout yet)
 * @param players         ten players, five per side; order follows whatever identity
 *                        scheme the caller used to build this setup — not necessarily
 *                        side order. This order is replay-affecting: it flows unchanged
 *                        into {@link RoundState#players()}, and
 *                        {@code RoundSimulator.detectFootsteps()} iterates it directly,
 *                        mutating belief state as it goes — so it must be stable for a
 *                        given logical setup, not re-derived or re-sorted between runs.
 *                        {@link StandardRound#assemble} also selects the bomb carrier as
 *                        the first entry in this list with {@link Side#T}
 * @param roleAssignments this round's role assignments, keyed by player (roadmap F6);
 *                        need not cover every player
 * @param aiWeights       per-action, per-consideration scoring weights (roadmap F2)
 * @param gameplanZoneObjectives legacy fixed zone objectives, which need not cover
 *                        every player; executable plans live in {@code tactics}
 * @param tactics immutable selection and phase execution configuration
 * @param mapKnowledge immutable knowledge for this map, covering every player exactly once
 */
public record RoundSetup(
        GridMap map,
        WeaponDefinition weapon,
        List<PlayerSetup> players,
        Map<PlayerId, RoleAssignment> roleAssignments,
        AiWeights aiWeights,
        Map<PlayerId, ZoneId> gameplanZoneObjectives,
        io.github.unofficialret3.cssim.engine.tactics.RoundTactics tactics,
        MapKnowledge mapKnowledge) {

    /** Creates a compatibility setup with neutral knowledge for its known map and roster.
     * @param map map
     * @param weapon shared weapon
     * @param players players in replay-affecting order
     * @param roleAssignments roles
     * @param aiWeights weights
     * @param gameplanZoneObjectives fixed objectives
     * @param tactics immutable tactic configuration
     * @throws NullPointerException if any argument or player is null
     * @throws IllegalArgumentException if player identities are duplicated or sides are not five versus five
     */
    public RoundSetup(GridMap map, WeaponDefinition weapon, List<PlayerSetup> players,
            Map<PlayerId, RoleAssignment> roleAssignments, AiWeights aiWeights,
            Map<PlayerId, ZoneId> gameplanZoneObjectives,
            io.github.unofficialret3.cssim.engine.tactics.RoundTactics tactics) {
        this(map, weapon, players, roleAssignments, aiWeights, gameplanZoneObjectives, tactics,
                MapKnowledge.neutral(map.mapId(), players.stream().map(PlayerSetup::id).toList()));
    }

    /** Compatibility constructor without automatic tactics.
     * @param map map
     * @param weapon shared weapon
     * @param players players
     * @param roleAssignments roles
     * @param aiWeights weights
     * @param gameplanZoneObjectives fixed objectives
     * @throws NullPointerException if any argument or player is null
     * @throws IllegalArgumentException if player identities are duplicated or sides are not five versus five
     */
    public RoundSetup(GridMap map, WeaponDefinition weapon, List<PlayerSetup> players,
            Map<PlayerId, RoleAssignment> roleAssignments, AiWeights aiWeights, Map<PlayerId, ZoneId> gameplanZoneObjectives) {
        this(map, weapon, players, roleAssignments, aiWeights, gameplanZoneObjectives, io.github.unofficialret3.cssim.engine.tactics.RoundTactics.NONE);
    }

    /**
     * Creates a round setup with no gameplan zone objectives (roadmap I, P0-P4
     * behavior, unchanged) — every caller predating roadmap I's P5.
     *
     * @param map             the map players spawn and move on
     * @param weapon          the shared weapon every player is treated as carrying
     * @param players         ten players, five per side
     * @param roleAssignments this round's role assignments, keyed by player
     * @param aiWeights       per-action, per-consideration scoring weights
     * @throws NullPointerException if any argument or player is null
     * @throws IllegalArgumentException if player identities are duplicated or sides are not five versus five
     */
    public RoundSetup(GridMap map, WeaponDefinition weapon, List<PlayerSetup> players,
            Map<PlayerId, RoleAssignment> roleAssignments, AiWeights aiWeights) {
        this(map, weapon, players, roleAssignments, aiWeights, Map.of());
    }

    /**
     * Validates and defensively copies a round setup.
     *
     * @param map map
     * @param weapon shared weapon
     * @param players players in replay-affecting order
     * @param roleAssignments roles
     * @param aiWeights weights
     * @param gameplanZoneObjectives fixed objectives
     * @param tactics immutable tactic configuration
     * @param mapKnowledge exact map and player knowledge snapshot
     * @throws NullPointerException     if any argument, or any element of
     *                                   {@code players}, is null
     * @throws IllegalArgumentException if {@code players} does not contain exactly
     *                                   five {@link Side#T} and five {@link Side#CT}
     *                                   entries, identities are duplicated, or knowledge
     *                                   has a different map or player coverage
     */
    public RoundSetup {
        Objects.requireNonNull(tactics, "tactics");
        Objects.requireNonNull(map, "map");
        Objects.requireNonNull(weapon, "weapon");
        Objects.requireNonNull(aiWeights, "aiWeights");
        Objects.requireNonNull(mapKnowledge, "mapKnowledge");
        players = List.copyOf(Objects.requireNonNull(players, "players"));
        roleAssignments = Map.copyOf(Objects.requireNonNull(roleAssignments, "roleAssignments"));
        gameplanZoneObjectives = Map.copyOf(Objects.requireNonNull(gameplanZoneObjectives, "gameplanZoneObjectives"));
        long tCount = players.stream().filter(p -> p.side() == Side.T).count();
        long ctCount = players.stream().filter(p -> p.side() == Side.CT).count();
        if (tCount != 5 || ctCount != 5) {
            throw new IllegalArgumentException(
                    "RoundSetup needs exactly five T and five CT players, got " + tCount + " T and " + ctCount + " CT");
        }
        mapKnowledge.validateFor(map.mapId(), players.stream().map(PlayerSetup::id).toList());
    }

    /** Copies this setup with replacement knowledge, preserving all original player order and fields.
     * @param replacement immutable knowledge for this map and complete roster
     * @return the validated replacement setup
     * @throws NullPointerException if replacement is null
     * @throws IllegalArgumentException if replacement has a different map or player coverage
     */
    public RoundSetup withMapKnowledge(MapKnowledge replacement) {
        return new RoundSetup(map, weapon, players, roleAssignments, aiWeights, gameplanZoneObjectives, tactics, replacement);
    }

    /**
     * One player's identity, side, spawn position and skills — everything
     * {@code StandardRound.assemble} needs to construct a {@link Player}.
     *
     * @param id              player identity
     * @param side            team side
     * @param spawn           where this player starts, in map units
     * @param attributes      skill attributes
     * @param disposition     tactical preferences (roadmap F5)
     * @param isDesignatedIgl whether this player is their side's designated IGL
     *                        (roadmap I, P7/§9) — fixed for the whole round
     */
    public record PlayerSetup(PlayerId id, Side side, Position spawn, Attributes attributes, Disposition disposition,
            boolean isDesignatedIgl) {

        /**
         * Creates a player setup with no IGL designation (roadmap I, P0-P6 behavior,
         * unchanged) — every caller predating roadmap I's P7.
         *
         * @param id          player identity
         * @param side        team side
         * @param spawn       where this player starts, in map units
         * @param attributes  skill attributes
         * @param disposition tactical preferences (roadmap F5)
         */
        public PlayerSetup(PlayerId id, Side side, Position spawn, Attributes attributes, Disposition disposition) {
            this(id, side, spawn, attributes, disposition, false);
        }

        /**
         * Validates a player setup.
         *
         * @throws NullPointerException if any argument is null
         */
        public PlayerSetup {
            Objects.requireNonNull(id, "id");
            Objects.requireNonNull(side, "side");
            Objects.requireNonNull(spawn, "spawn");
            Objects.requireNonNull(attributes, "attributes");
            Objects.requireNonNull(disposition, "disposition");
        }
    }
}
