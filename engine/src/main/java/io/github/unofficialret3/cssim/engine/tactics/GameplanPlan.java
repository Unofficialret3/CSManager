package io.github.unofficialret3.cssim.engine.tactics;

import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.map.MapId;

import java.util.List;
import java.util.Objects;

/**
 * A bounded phase graph for one side on one map (roadmap I, P6): a named, revisioned
 * set of {@link GameplanPhase}s, each wrapping an unmodified P3 {@link
 * GameplanDefinition}, linked by {@link PhaseTransition}s. A single-phase, no-
 * transition plan (P3-P5's entire existing model) is representable as a trivial
 * one-node graph.
 *
 * @param id           stable plan identifier
 * @param revision     content revision, independent of any JSON schema version
 * @param mapId        the map this plan is authored for — every phase's own {@code
 *                     definition.mapId()} must match
 * @param side         the side this plan is authored for — every phase's own {@code
 *                     definition.side()} must match
 * @param displayName  human-readable name
 * @param phases       this plan's phases, at most {@link #MAX_PHASES}
 * @param startPhaseId the {@link GameplanPhase#id()} a round starts in
 */
public record GameplanPlan(String id, String revision, MapId mapId, Side side, String displayName,
        List<GameplanPhase> phases, String startPhaseId) {

    /** Hard cap on phase count — "bounded" (roadmap I, P6/§7.1), unsourced placeholder. */
    public static final int MAX_PHASES = 8;

    /**
     * Validates and defensively copies a plan.
     *
     * @throws NullPointerException     if any argument, or any element of {@code
     *                                  phases}, is null
     * @throws IllegalArgumentException if {@code id}/{@code revision}/{@code
     *                                  displayName}/{@code startPhaseId} is blank, if
     *                                  {@code phases} is empty or exceeds {@link
     *                                  #MAX_PHASES}, if two phases share an {@code id},
     *                                  if {@code startPhaseId} or any transition's
     *                                  {@code targetPhaseId} references an unknown
     *                                  phase, or if any phase's {@code definition}'s
     *                                  {@code mapId}/{@code side} doesn't match this
     *                                  plan's own
     */
    public GameplanPlan {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(revision, "revision");
        Objects.requireNonNull(mapId, "mapId");
        Objects.requireNonNull(side, "side");
        Objects.requireNonNull(displayName, "displayName");
        phases = List.copyOf(Objects.requireNonNull(phases, "phases"));
        Objects.requireNonNull(startPhaseId, "startPhaseId");
        if (id.isBlank()) throw new IllegalArgumentException("id must not be blank");
        if (revision.isBlank()) throw new IllegalArgumentException("revision must not be blank");
        if (displayName.isBlank()) throw new IllegalArgumentException("displayName must not be blank");
        if (startPhaseId.isBlank()) throw new IllegalArgumentException("startPhaseId must not be blank");
        if (phases.isEmpty() || phases.size() > MAX_PHASES) {
            throw new IllegalArgumentException("GameplanPlan needs 1-" + MAX_PHASES + " phases, got " + phases.size());
        }
        for (int i = 0; i < phases.size(); i++) {
            for (int j = 0; j < i; j++) {
                if (phases.get(i).id().equals(phases.get(j).id())) {
                    throw new IllegalArgumentException("Duplicate phase id: " + phases.get(i).id());
                }
            }
            GameplanDefinition definition = phases.get(i).definition();
            if (!definition.mapId().equals(mapId)) {
                throw new IllegalArgumentException("Phase " + phases.get(i).id() + " is for map " + definition.mapId() + ", expected " + mapId);
            }
            if (definition.side() != side) {
                throw new IllegalArgumentException("Phase " + phases.get(i).id() + " is for " + definition.side() + ", expected " + side);
            }
        }
        List<String> phaseIds = phases.stream().map(GameplanPhase::id).toList();
        if (!phaseIds.contains(startPhaseId)) {
            throw new IllegalArgumentException("startPhaseId " + startPhaseId + " references no phase");
        }
        for (GameplanPhase phase : phases) {
            for (PhaseTransition transition : phase.transitions()) {
                if (!phaseIds.contains(transition.targetPhaseId())) {
                    throw new IllegalArgumentException("Phase " + phase.id() + " has a transition to unknown phase " + transition.targetPhaseId());
                }
            }
        }
    }
}
