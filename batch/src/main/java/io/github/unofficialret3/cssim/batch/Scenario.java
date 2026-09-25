package io.github.unofficialret3.cssim.batch;

import io.github.unofficialret3.cssim.engine.combat.WeaponCatalog;
import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.GridPosition;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import io.github.unofficialret3.cssim.engine.ai.AiWeights;
import io.github.unofficialret3.cssim.engine.ai.RoleAssignment;
import io.github.unofficialret3.cssim.engine.core.PlayerId;
import io.github.unofficialret3.cssim.engine.core.RoundSetup;
import io.github.unofficialret3.cssim.engine.core.Rng;
import io.github.unofficialret3.cssim.engine.igl.Recommendation;
import io.github.unofficialret3.cssim.engine.igl.TeamPlanEvaluator;
import io.github.unofficialret3.cssim.engine.tactics.GameplanDefinition;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Read-only inputs shared across independent round runs.
 * @param a team A roster
 * @param b team B roster
 * @param map map with T_SPAWN, CT_SPAWN, A_SITE and B_SITE zones
 * @param weapons versioned weapon catalog
 * @param weaponId shared C5 weapon for every player
 * @param aSide side held by team A for every sample
 * @param aiWeights immutable scoring weights for this scenario
 * @param planGraphs executable phase graphs
     * @param candidatePlans gameplans a designated IGL may be recommended (roadmap I, P5)
 */
public record Scenario(Roster a, Roster b, GridMap map, WeaponCatalog weapons, String weaponId, Side aSide, AiWeights aiWeights, List<GameplanDefinition> candidatePlans, List<io.github.unofficialret3.cssim.engine.tactics.GameplanPlan> planGraphs) {
    /** Creates a scenario from historical single-phase candidates.
     * @param a first roster
     * @param b second roster
     * @param map map
     * @param weapons catalog
     * @param weaponId weapon
     * @param aSide first team's side
     * @param aiWeights weights
     * @param candidatePlans single-phase candidates
     */
    public Scenario(Roster a, Roster b, GridMap map, WeaponCatalog weapons, String weaponId, Side aSide,
            AiWeights aiWeights, List<GameplanDefinition> candidatePlans) {
        this(a,b,map,weapons,weaponId,aSide,aiWeights,candidatePlans,List.of());
    }

    /**
     * Creates a scenario using bundled weights.
     * @param a team A
     * @param b team B
     * @param map map geometry
     * @param weapons catalog
     * @param weaponId shared weapon
     * @param aSide team A side
     * @throws IllegalArgumentException if inputs are invalid
     * @throws NullPointerException if an argument is null
     */
    public Scenario(Roster a, Roster b, GridMap map, WeaponCatalog weapons, String weaponId, Side aSide) {
        this(a, b, map, weapons, weaponId, aSide, Inputs.aiWeights(""), List.of());
    }

    /**
     * Creates a scenario with no gameplan candidates (roadmap I, P0-P4 behavior,
     * unchanged) - every caller predating roadmap I's P5.
     * @param a team A
     * @param b team B
     * @param map spatial input
     * @param weapons weapon catalog
     * @param weaponId shared weapon ID
     * @param aSide team A side
     * @param aiWeights scenario scoring weights
     */
    public Scenario(Roster a, Roster b, GridMap map, WeaponCatalog weapons, String weaponId, Side aSide, AiWeights aiWeights) {
        this(a, b, map, weapons, weaponId, aSide, aiWeights, List.of());
    }

    /**
     * Validates inputs before workers start.
     * @param a team A
     * @param b team B
     * @param map spatial input
     * @param weapons weapon catalog
     * @param weaponId shared weapon ID
     * @param aSide team A side
     * @param aiWeights scenario scoring weights
     * @param planGraphs executable phase graphs
     * @param candidatePlans gameplans a designated IGL may be recommended (roadmap
     *                       I, P5); need not cover every side - {@link
     *                       #toRoundSetup(Rng)} filters to compatible ones
     * @throws NullPointerException if an argument is null
     * @throws IllegalArgumentException if a weapon, role or required walkable zone is invalid
     */
    public Scenario {
        Objects.requireNonNull(a); Objects.requireNonNull(b); Objects.requireNonNull(map);
        Objects.requireNonNull(weapons); Objects.requireNonNull(aSide); Objects.requireNonNull(aiWeights);
        var catalog = Inputs.roles();
        for (var roster : List.of(a, b)) for (var member : roster.players()) {
            if (!member.role().isBlank()) catalog.require(member.role());
            if (!member.zone().isBlank() && zoneCells(map, member.zone()).isEmpty())
                throw new IllegalArgumentException("Role zone must contain walkable cells: " + member.zone());
            if (List.of("Anchor", "Entry", "MapControl").contains(member.role()) && member.zone().isBlank())
                throw new IllegalArgumentException("Role requires a zone: " + member.role());
        }
        planGraphs = List.copyOf(planGraphs);
        weapons.require(weaponId);
        candidatePlans = List.copyOf(Objects.requireNonNull(candidatePlans, "candidatePlans"));
        if (zoneCells(map, "T_SPAWN").size() < 5 || zoneCells(map, "CT_SPAWN").size() < 5
                || zoneCells(map, "A_SITE").isEmpty() || zoneCells(map, "B_SITE").isEmpty()) {
            throw new IllegalArgumentException("Map needs 5 walkable cells in each spawn and walkable A_SITE/B_SITE zones");
        }
    }

    /**
     * Creates one sweep variation for all five team A members, leaving team B fixed.
     * @param skill attribute to replace
     * @param value new skill value
     * @return independent immutable scenario
     * @throws IllegalArgumentException if value is outside [0, 100]
     * @throws NullPointerException if skill is null
     */
    public Scenario varying(Skill skill, double value) {
        var members = a.players().stream().map(member -> new Roster.Member(member.name(), skill.replace(member.attributes(), value), member.disposition(), member.role(), member.zone(), member.iglProfile())).toList();
        return new Scenario(new Roster(a.name(), members, a.iglName()), b, map, weapons, weaponId, aSide, aiWeights, candidatePlans, planGraphs);
    }

    /**
     * Fingerprints setup content, not file paths or object identities. Retain the original
     * files and code revision as well; a hash alone cannot reconstruct a replay.
     * @return SHA-256 of roster, geometry, weapon and scenario-policy inputs
     */
    // The hardcoded policy string's speed=/commands=/spawn=/rules= values describe
    // engine.core.StandardRound's actual constants (MOVE_SPEED_UNITS_PER_SECOND, the
    // T-then-CT aiPlayers ordering, the spawn-cell formula, and RoundRules respectively)
    // — keep them in sync by hand if those constants ever change, or this fingerprint
    // stops detecting scenarios that actually simulate differently.
    public String fingerprint() {
        StringBuilder text = new StringBuilder("I-v1-executable-tactics;utility=belief-geometry-resource-value;inventory=1-smoke-2-flash;molotov-ai=false;commands=T-first-CT-second;speed=200;combat=ongoing;target=retain-nearest-visible;fire-order=time-player-id;expectation=belief;movement=actual;facing=geometry-belief-intent-coverage;decision=scored-considerations-with-noise-hysteresis-disposition-and-roles;commit=30-ticks;armor=false;spawn=spread-row-major;rules=1150,32,100,400\n");
        text.append(io.github.unofficialret3.cssim.engine.ai.TacticalAi.PRESSURE_POLICY).append('\n');
        text.append(aiWeights.revision()).append('\n');
        // Map.copyOf iteration is randomized between JVMs; hash keys in sorted order.
        new java.util.TreeMap<>(aiWeights.weightsByAction()).forEach((action, weights) -> {
            text.append(action).append(':').append(new java.util.TreeMap<>(weights)).append('\n');
        });
        text.append(Inputs.roleSource()).append('\n');
        text.append(a).append('\n').append(b).append('\n').append(aSide).append('\n');
        text.append(weapons.revision()).append('\n').append(weapons.require(weaponId)).append('\n');
        text.append(map.mapId()).append(':').append(map.cellSize()).append(':').append(map.width()).append(':').append(map.height()).append('\n');
        for (int y = 0; y < map.height(); y++) for (int x = 0; x < map.width(); x++) text.append(map.cellAt(x,y)).append('\n');
        text.append(io.github.unofficialret3.cssim.engine.data.JsonWriter.write(
                io.github.unofficialret3.cssim.engine.tactics.TacticsJson.encode(tactics(Optional.empty())))).append('\n');
        try {
            return java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256")
                    .digest(text.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        } catch (java.security.NoSuchAlgorithmException impossible) { throw new AssertionError(impossible); }
    }

    /** {@link #buildPlayers()}'s return bundle - separates the flat player list both
     *  {@link #toRoundSetup()} overloads need from the per-team id lists only {@link
     *  #toRoundSetup(Rng)} uses to order players for {@link TeamPlanEvaluator}. */
    private record BuiltPlayers(List<RoundSetup.PlayerSetup> players, Map<PlayerId, RoleAssignment> roleAssignments,
            List<PlayerId> teamAPlayerIds, List<PlayerId> teamBPlayerIds) {
    }

    /** Shared player/role construction for both {@code toRoundSetup} overloads, so
     *  gameplan recommendation can never see a different player layout than the
     *  plain path does. */
    private BuiltPlayers buildPlayers() {
        List<RoundSetup.PlayerSetup> players = new ArrayList<>();
        Map<PlayerId, RoleAssignment> roleAssignments = new LinkedHashMap<>();
        List<PlayerId> teamAPlayerIds = new ArrayList<>();
        List<PlayerId> teamBPlayerIds = new ArrayList<>();
        var catalog = Inputs.roles();
        for (int team = 0; team < 2; team++) {
            Side side = team == 0 ? aSide : (aSide == Side.T ? Side.CT : Side.T);
            var cells = zoneCells(map, side == Side.T ? "T_SPAWN" : "CT_SPAWN");
            var roster = team == 0 ? a : b;
            List<PlayerId> teamIds = team == 0 ? teamAPlayerIds : teamBPlayerIds;
            for (int slot = 0; slot < 5; slot++) {
                var member = roster.players().get(slot);
                var id = new PlayerId(team * 5 + slot + 1);
                teamIds.add(id);
                var position = cells.get(slot * (cells.size() - 1) / 4);
                players.add(new RoundSetup.PlayerSetup(id, side, map.cellCenter(position),
                        member.attributes(), member.disposition(), member.name().equals(roster.iglName())));
                if (!member.role().isBlank()) {
                    roleAssignments.put(id, new RoleAssignment(catalog.require(member.role()),
                            member.zone().isBlank() ? Optional.empty() : Optional.of(new ZoneId(member.zone()))));
                }
            }
        }
        return new BuiltPlayers(players, roleAssignments, teamAPlayerIds, teamBPlayerIds);
    }

    /**
     * Converts this scenario into the engine-owned {@link RoundSetup} used to
     * assemble a standard round (roadmap I, P1) - the single construction path
     * {@code BatchRunner} and the viewer's standard {@code LiveRound} both use. Team
     * A occupies player ids 1-5, team B occupies ids 6-10, in roster slot order.
     * Never performs gameplan recommendation, regardless of designation or {@link
     * #candidatePlans} - see {@link #toRoundSetup(Rng)} for that.
     *
     * @return an immutable {@link RoundSetup} built from this scenario's rosters,
     *         map, weapon and weights, with no gameplan zone objectives
     */
    public RoundSetup toRoundSetup() {
        BuiltPlayers built = buildPlayers();
        return new RoundSetup(map, weapons.require(weaponId), built.players(), built.roleAssignments(), aiWeights, Map.of(), tactics(Optional.empty()));
    }

    /**
     * Converts this scenario into a {@link RoundSetup}, additionally recommending a
     * gameplan for each side that has both a designated IGL ({@link
     * Roster#iglName()} non-blank) and at least one compatible entry in {@link
     * #candidatePlans} (matching that side's {@link Side} and this scenario's own
     * {@link #map}'s {@code mapId}) - the slice's first real {@code Leadership}
     * consumer (roadmap I, P5). A side with no designation, or no compatible
     * candidates, contributes nothing, identical to {@link #toRoundSetup()}.
     *
     * @deprecated Legacy flattened-objective helper for historical tests. Production
     *             consumers must use {@link #toRoundSetup()} and Engine's RoundStart
     *             barrier, which retains full graphs and journals recommendation draws.
     * @param rng the caller's RNG instance, consumed by {@link
     *            TeamPlanEvaluator#recommend} once per compatible candidate, per
     *            designated side, in {@link #candidatePlans}' filtered order
     * @return an immutable {@link RoundSetup}, with gameplan zone objectives merged
     *         from every side's recommendation, if any
     * @throws NullPointerException if {@code rng} is null
     */
    @Deprecated
    public RoundSetup toRoundSetup(Rng rng) {
        Objects.requireNonNull(rng, "rng");
        BuiltPlayers built = buildPlayers();
        Map<PlayerId, ZoneId> gameplanZoneObjectives = new LinkedHashMap<>();
        for (int team = 0; team < 2; team++) {
            Side side = team == 0 ? aSide : (aSide == Side.T ? Side.CT : Side.T);
            var roster = team == 0 ? a : b;
            if (roster.iglName().isBlank()) {
                continue;
            }
            List<GameplanDefinition> compatiblePlans = candidatePlans.stream()
                    .filter(p -> p.side() == side && p.mapId().equals(map.mapId()))
                    .toList();
            if (compatiblePlans.isEmpty()) {
                continue;
            }
            List<PlayerId> orderedPlayerIds = team == 0 ? built.teamAPlayerIds() : built.teamBPlayerIds();
            var iglMember = roster.players().stream().filter(m -> m.name().equals(roster.iglName())).findFirst()
                    .orElseThrow(() -> new IllegalStateException(
                            "Roster " + roster.name() + "'s iglName " + roster.iglName() + " matches no member"));
            Recommendation recommendation = TeamPlanEvaluator.recommend(iglMember.iglProfile(),
                    iglMember.attributes().leadership(), compatiblePlans, orderedPlayerIds, side, rng,
                    java.util.Optional.empty());
            gameplanZoneObjectives.putAll(recommendation.assignment().zoneObjectivesByPlayer());
        }
        return new RoundSetup(map, weapons.require(weaponId), built.players(), built.roleAssignments(), aiWeights, gameplanZoneObjectives);
    }

    /** Creates shared tactics inputs with permitted carried opponent memory.
     * @param tendency observed T commitment, if any
     * @return immutable engine configuration
     */
    public io.github.unofficialret3.cssim.engine.tactics.RoundTactics tactics(Optional<io.github.unofficialret3.cssim.engine.igl.SiteCommitmentTendency> tendency) {
        var plans = new ArrayList<io.github.unofficialret3.cssim.engine.tactics.GameplanPlan>();
        for (var definition : candidatePlans) if (definition.mapId().equals(map.mapId()))
            plans.add(io.github.unofficialret3.cssim.engine.tactics.RoundTactics.single(definition));
        plans.addAll(planGraphs);
        var profiles = new java.util.EnumMap<Side, io.github.unofficialret3.cssim.engine.igl.IglProfile>(Side.class);
        for (int team=0; team<2; team++) {
            var roster=team==0 ? a : b;
            Side side=team==0 ? aSide : (aSide==Side.T ? Side.CT : Side.T);
            if (!roster.iglName().isBlank()) profiles.put(side,roster.players().stream()
                    .filter(m -> m.name().equals(roster.iglName())).findFirst().orElseThrow().iglProfile());
        }
        return plans.isEmpty() ? io.github.unofficialret3.cssim.engine.tactics.RoundTactics.NONE
                : new io.github.unofficialret3.cssim.engine.tactics.RoundTactics(plans,profiles,tendency,Inputs.roles());
    }

    /** Thin wrapper kept for this class's own call sites - the real scan is {@code GridMap.walkableCellsInZone}, shared with the map editor's completeness check. */
    static List<GridPosition> zoneCells(GridMap map, String zone) {
        return map.walkableCellsInZone(new ZoneId(zone));
    }
}
