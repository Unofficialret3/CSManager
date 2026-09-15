package io.github.unofficialret3.cssim.engine.ai;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Which {@link Consideration}s apply to which action (roadmap F2) — the one part of
 * "Considerations mit Response-Kurven, Gewichte aus JSON" that stays code, not data
 * (this project's Approach B choice, DECISIONS.md 2026-09-09: curve *shape* and
 * *applicability* are Java, only the per-consideration *weight* is external JSON).
 * Shared by {@code TacticalAi} (to know what to score) and {@link AiWeightsLoader} (to
 * validate that {@code ai_weights.json} doesn't reference an unknown action or
 * consideration — the same "catch misspellings" rigor {@code WeaponCatalogLoader}
 * already applies to {@code weapons.json}).
 */
public final class ConsiderationRegistry {

    private static final Map<String, List<Consideration>> BY_ACTION = buildRegistry();

    private ConsiderationRegistry() {
    }

    /**
     * Returns the considerations that apply to one action.
     *
     * @param actionName the action's name, as returned by {@code TacticalAi}'s internal
     *                    action-name mapping
     * @return the considerations scored for that action; empty if the name is unknown
     */
    public static List<Consideration> considerationsFor(String actionName) {
        return BY_ACTION.getOrDefault(actionName, List.of());
    }

    /**
     * Returns every action name this registry knows about.
     *
     * @return the known action names
     */
    public static Set<String> actionNames() {
        return BY_ACTION.keySet();
    }

    private static Map<String, List<Consideration>> buildRegistry() {
        Consideration healthConfidence = new HealthConfidenceConsideration();
        Consideration healthUrgency = new HealthUrgencyConsideration();
        Consideration distanceConfidence = new DistanceConfidenceConsideration();
        Consideration teamBalance = new TeamBalanceConsideration();
        Consideration informationUrgency = new InformationUrgencyConsideration();
        Consideration beliefMatch = new BeliefMatchConsideration();
        Consideration threatAbsence = new ThreatAbsenceConsideration();
        Consideration fuseUrgency = new FuseUrgencyConsideration();
        Consideration teammatesCovering = new TeammatesCoveringConsideration();
        Consideration teamCommitment = new TeamCommitmentConsideration();
        Consideration boredom = new RepositionBoredomConsideration();
        Consideration pressure = new PressureConsideration();

        Map<String, List<Consideration>> registry = new LinkedHashMap<>();
        registry.put("Push", List.of(healthConfidence, distanceConfidence, teamBalance, teamCommitment));
        registry.put("Hold", List.of(healthConfidence, distanceConfidence, teamBalance, beliefMatch));
        registry.put("Fallback", List.of(healthUrgency, distanceConfidence));
        registry.put("Trade", List.of(beliefMatch, distanceConfidence, healthConfidence));
        registry.put("Peek", List.of(informationUrgency, beliefMatch));
        registry.put("Reposition", List.of(boredom));
        registry.put("Plant", List.of(threatAbsence, healthConfidence));
        registry.put("Defuse", List.of(fuseUrgency, threatAbsence, teammatesCovering));
        registry.put("PickupBomb", List.of(teamCommitment, distanceConfidence));
        // Roadmap H4: pressure covers the lone-anchor-buys-time case, teamCommitment
        // covers the T-throws-before-an-execute case - the same two-Consideration split
        // handles both roadmap DoD examples without a third, situational-only action.
        registry.put("ThrowSmoke", List.of(pressure, teamCommitment));
        registry.put("ThrowFlash", List.of(teamCommitment));
        return Map.copyOf(registry);
    }
}
