package io.github.unofficialret3.cssim.engine.tactics;

import io.github.unofficialret3.cssim.engine.core.Side;

import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * A map-agnostic tactic, written once and instantiated per map/site by {@code
 * TemplateInstantiator} against a {@code MapAnalysis} (roadmap gate 2, §3.1) — the
 * source content for gate 2's seven fixed tactics (t-push, t-split, t-default,
 * ct-heavy, ct-heavy-mid, ct-explore, ct-retake).
 *
 * @param id          stable template identifier (e.g. {@code "t-push"})
 * @param side        the side this template is for
 * @param perSite     whether this template instantiates once per eligible site
 *                     ({@code A_SITE}/{@code B_SITE}) or once globally
 * @param tags        this template's style tags
 * @param phases      this template's phases
 * @param startPhaseId the phase a round starts in when this template is chosen
 *                     directly (not reached via another template's follow-up)
 */
public record GameplanTemplate(String id, Side side, boolean perSite, Set<TacticArchetype> tags,
        List<TemplatePhase> phases, String startPhaseId) {

    /**
     * Validates this template.
     *
     * @throws NullPointerException     if any argument, or any list/set element, is null
     * @throws IllegalArgumentException if {@code id} or {@code startPhaseId} is
     *                                  blank, {@code phases} is empty, two phases
     *                                  share an id, any phase's slotGroups don't sum
     *                                  to exactly five, or {@code startPhaseId}/any
     *                                  transition target references an unknown
     *                                  phase of this same template (a {@code
     *                                  CALLER_ISSUED} transition's target phase is
     *                                  exempt — it may belong to another template
     *                                  the instantiator merges in, per Task 17)
     */
    public GameplanTemplate {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(side, "side");
        tags = Set.copyOf(Objects.requireNonNull(tags, "tags"));
        phases = List.copyOf(Objects.requireNonNull(phases, "phases"));
        Objects.requireNonNull(startPhaseId, "startPhaseId");
        if (id.isBlank()) throw new IllegalArgumentException("id must not be blank");
        if (startPhaseId.isBlank()) throw new IllegalArgumentException("startPhaseId must not be blank");
        if (phases.isEmpty()) throw new IllegalArgumentException("phases must not be empty");
        List<String> phaseIds = phases.stream().map(TemplatePhase::id).toList();
        for (int i = 0; i < phaseIds.size(); i++) {
            if (phaseIds.indexOf(phaseIds.get(i)) != i) {
                throw new IllegalArgumentException("Duplicate phase id: " + phaseIds.get(i));
            }
        }
        if (!phaseIds.contains(startPhaseId)) {
            throw new IllegalArgumentException("startPhaseId " + startPhaseId + " references no phase");
        }
        for (TemplatePhase phase : phases) {
            int total = phase.slotGroups().stream().mapToInt(TemplateSlotGroup::size).sum();
            if (total != 5) {
                throw new IllegalArgumentException("Phase " + phase.id()
                        + " has slotGroups that sum to " + total + ", must be exactly 5");
            }
            for (TemplateTransition transition : phase.transitions()) {
                if (transition.kind() == TransitionKind.PRE_AGREED && !phaseIds.contains(transition.targetPhaseId())) {
                    throw new IllegalArgumentException("Phase " + phase.id()
                            + " has a PRE_AGREED transition to unknown phase " + transition.targetPhaseId());
                }
            }
        }
    }
}
