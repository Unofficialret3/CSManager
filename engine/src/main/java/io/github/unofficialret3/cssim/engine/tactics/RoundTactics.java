package io.github.unofficialret3.cssim.engine.tactics;

import io.github.unofficialret3.cssim.engine.ai.RoleCatalog;
import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.igl.*;
import java.util.*;

/** Immutable selection inputs shared by live, batch and replay.
 * @param plans candidate graphs, canonicalized by side then ID
 * @param profiles participating sides' designated caller profiles
 * @param tendency permitted opponent memory, if present
 * @param roles catalog resolving authored slot roles
 */
public record RoundTactics(List<GameplanPlan> plans, Map<Side, IglProfile> profiles,
        Optional<SiteCommitmentTendency> tendency, RoleCatalog roles) {
    /** No tactics: preserves the independent-round compatibility path. */
    public static final RoundTactics NONE = new RoundTactics(List.of(), Map.of(), Optional.empty(), new RoleCatalog("none", Map.of()));
    /** Copies inputs and rejects duplicate candidate identities.
     * @throws NullPointerException for null inputs
     * @throws IllegalArgumentException for duplicate identities
     */
    public RoundTactics {
        plans = plans.stream().sorted(Comparator.comparing((GameplanPlan p) -> p.side().name()).thenComparing(GameplanPlan::id)).toList();
        profiles = Map.copyOf(profiles);
        Objects.requireNonNull(tendency); Objects.requireNonNull(roles);
        for (int i=1; i<plans.size(); i++) if (plans.get(i).side()==plans.get(i-1).side() && plans.get(i).id().equals(plans.get(i-1).id()))
            throw new IllegalArgumentException("Duplicate tactic identity: " + plans.get(i).id());
    }
    /** Converts a historical single-phase definition into an executable graph.
     * @param definition single-phase content
     * @return equivalent graph
     */
    public static GameplanPlan single(GameplanDefinition definition) {
        return new GameplanPlan(definition.id(), definition.revision(), definition.mapId(), definition.side(),
                definition.displayName(), List.of(new GameplanPhase("start", definition, List.of())), "start");
    }
    /** Resolves a side-local candidate identity.
     * @param side selecting side
     * @param id plan identity
     * @return matching graph
     * @throws IllegalArgumentException for an unavailable choice
     */
    public GameplanPlan require(Side side, String id) {
        return plans.stream().filter(p -> p.side()==side && p.id().equals(id)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Unavailable " + side + " tactic: " + id));
    }
    /** Returns the graph's initial definition using the graph identity for selection.
     * @param plan graph
     * @return initial objectives and selection metadata
     */
    public static GameplanDefinition initial(GameplanPlan plan) {
        var d=plan.phases().stream().filter(p -> p.id().equals(plan.startPhaseId())).findFirst().orElseThrow().definition();
        return new GameplanDefinition(plan.id(), plan.revision(), plan.mapId(), plan.side(), plan.displayName(), d.tags(), d.slots());
    }
    /** Validates configuration without consuming RNG.
     * @param setup round input
     * @throws IllegalArgumentException if a participating side lacks exactly one IGL or content is incompatible
     */
    public void validate(RoundSetup setup) {
        for (var plan : plans) {
            if (!plan.mapId().equals(setup.map().mapId())) throw new IllegalArgumentException("Tactic map mismatch");
            validateCoordination(plan);
            for(var phase:plan.phases()) for(var transition:phase.transitions())
                validatePredicateZones(transition.predicate(),setup.map());
            for (var phase : plan.phases()) for (var slot : phase.definition().slots()) {
                if (setup.map().walkableCellsInZone(slot.zoneObjective()).isEmpty()) throw new IllegalArgumentException("Unknown tactic zone");
                if (!slot.role().isBlank()) roles.require(slot.role());
                slot.utilityObjective().ifPresent(u -> {
                    if(u.kind()==UtilityKind.MOLOTOV || setup.map().walkableCellsInZone(u.zone()).isEmpty())
                        throw new IllegalArgumentException("Unsupported utility request");
                });
            }
        }
        for (Side side : List.of(Side.T, Side.CT)) if (profiles.containsKey(side) && plans.stream().anyMatch(p -> p.side()==side)) {
            if (setup.players().stream().filter(p -> p.side()==side && p.isDesignatedIgl()).count()!=1)
                throw new IllegalArgumentException("Tactics require exactly one designated IGL for " + side);
        }
        tendency.ifPresent(t -> { if (!t.map().equals(setup.map().mapId()) || t.observedSide()!=Side.T)
            throw new IllegalArgumentException("Only same-map T commitment memory is supported"); });
    }
    /** Rejects misspelled evidence zones before a conditional graph can silently wait forever. */
    private static void validatePredicateZones(CallPredicate predicate, io.github.unofficialret3.cssim.engine.map.GridMap map) {
        var zones = new ArrayList<io.github.unofficialret3.cssim.engine.map.ZoneId>();
        if(predicate instanceof EnemyUtilityObserved p) zones.add(p.zone());
        if(predicate instanceof EnemyConfidenceInZoneAtLeast p) zones.add(p.zone());
        if(predicate instanceof EstimatedResistanceAtMost p) { zones.add(p.zone());zones.addAll(p.alternativeZones()); }
        for(var zone:zones) if(map.walkableCellsInZone(zone).isEmpty())
            throw new IllegalArgumentException("Unknown predicate zone: "+zone);
        if(predicate instanceof AllOf p) p.predicates().forEach(child -> validatePredicateZones(child,map));
        if(predicate instanceof AnyOf p) p.predicates().forEach(child -> validatePredicateZones(child,map));
    }

    /** Shared validation for file-loaded and programmatically supplied coordination
     * graphs; public so template-sourced pool entries assembled outside {@code
     * engine.tactics} (e.g. {@code batch.MatchInputs}) can validate instantiated
     * plans the same way {@link #validate} validates file-loaded ones.
     * @param plan graph to validate
     * @throws IllegalArgumentException if predicate nesting exceeds four levels, or
     *                                   a readiness wait lacks an unconditional
     *                                   pre-agreed deadline to a terminal fallback
     */
    public static void validateCoordination(GameplanPlan plan) {
        for (var phase : plan.phases()) {
            for (var transition : phase.transitions()) validateDepth(transition.predicate(), 0);
            if (!phase.transitions().stream().anyMatch(t -> waitsForReadiness(t.predicate()))) continue;
            boolean fallback = phase.transitions().stream().anyMatch(t ->
                    t.kind() == TransitionKind.PRE_AGREED
                    && t.predicate() instanceof ElapsedRoundTicksAtLeast
                    && plan.phases().stream().anyMatch(destination ->
                            destination.id().equals(t.targetPhaseId()) && destination.transitions().isEmpty()));
            if (!fallback) throw new IllegalArgumentException(
                    "Readiness wait requires an unconditional pre-agreed deadline to a terminal fallback");
        }
    }

    /** Traversal is bounded before inspecting readiness leaves in authored expressions. */
    private static void validateDepth(CallPredicate predicate, int depth) {
        if (depth > 4) throw new IllegalArgumentException("Predicate nesting exceeds four levels");
        if (predicate instanceof AllOf all) all.predicates().forEach(p -> validateDepth(p, depth + 1));
        if (predicate instanceof AnyOf any) any.predicates().forEach(p -> validateDepth(p, depth + 1));
    }

    /** Both movement and utility waits need a path out when a recipient cannot comply. */
    private static boolean waitsForReadiness(CallPredicate predicate) {
        return predicate instanceof UtilityEffectReady || predicate instanceof TeammateReady
                || predicate instanceof AllOf all && all.predicates().stream().anyMatch(RoundTactics::waitsForReadiness)
                || predicate instanceof AnyOf any && any.predicates().stream().anyMatch(RoundTactics::waitsForReadiness);
    }

    /** Computes both teams' recommendations in canonical order on the existing RNG.
     * @param setup round input
     * @param rng match RNG
     * @return immutable recommendations
     */
    public Map<Side, Recommendation> recommend(RoundSetup setup, Rng rng) {
        Map<Side, RoundStartRecommender.SideInput> inputs=new EnumMap<>(Side.class);
        for (Side side : List.of(Side.T, Side.CT)) {
            var candidates=plans.stream().filter(p -> p.side()==side).map(RoundTactics::initial).toList();
            if (!profiles.containsKey(side) || candidates.isEmpty()) continue;
            var igl=setup.players().stream().filter(p -> p.side()==side && p.isDesignatedIgl()).findFirst().orElseThrow();
            var ids=setup.players().stream().filter(p -> p.side()==side).map(RoundSetup.PlayerSetup::id).toList();
            inputs.put(side,new RoundStartRecommender.SideInput(profiles.get(side),igl.attributes().leadership(),candidates,ids,
                    side==Side.CT ? tendency : Optional.empty()));
        }
        return Map.copyOf(RoundStartRecommender.recommend(inputs,rng));
    }
}
