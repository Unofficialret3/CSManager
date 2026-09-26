package io.github.unofficialret3.cssim.engine.igl;

import io.github.unofficialret3.cssim.engine.core.Rng;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import io.github.unofficialret3.cssim.engine.tactics.GameplanDefinition;
import io.github.unofficialret3.cssim.engine.tactics.GameplanSlot;
import io.github.unofficialret3.cssim.engine.tactics.PhaseTransition;
import io.github.unofficialret3.cssim.engine.tactics.RestrictedRoundView;
import io.github.unofficialret3.cssim.engine.tactics.TacticArchetype;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Scores a phase's eligible {@code CALLER_ISSUED} follow-ups and picks one, or
 * none (roadmap gate 2, §4) — the judgment {@code GameplanPhaseExecutor} previously
 * had no way to make; eligibility (which options are even legal) stays the
 * existing {@link io.github.unofficialret3.cssim.engine.tactics.CallPredicate}
 * hierarchy's job, evaluated by the caller (Task 22) before this class ever sees
 * a candidate.
 */
public final class MidRoundCaller {

    private MidRoundCaller() {
    }

    /** One eligible follow-up: its transition, and the {@link GameplanDefinition}
     *  its target phase resolves to — read for site/tag evidence, never mutated. */
    public record CandidateOption(PhaseTransition transition, GameplanDefinition targetDefinition) {
        public CandidateOption {
            Objects.requireNonNull(transition, "transition");
            Objects.requireNonNull(targetDefinition, "targetDefinition");
        }
    }

    /**
     * @param chosen             the option to call, if any beat "keep current"
     * @param newLeadingOptionId the best-scoring candidate's target phase id this
     *                           evaluation, if any candidates existed — callers
     *                           track this across ticks and feed it back as {@code
     *                           previousLeadingOptionId} for the sticky-bonus term
     */
    public record Decision(Optional<PhaseTransition> chosen, Optional<String> newLeadingOptionId) {
    }

    /**
     * Scores every eligible option and decides whether to call one.
     *
     * @param view                   the deciding IGL's restricted view
     * @param eligibleOptions        this phase's {@code CALLER_ISSUED} options whose
     *                               predicate already evaluated {@code TRUE}, in the
     *                               phase's authored order (this order is also the
     *                               fixed order this call consumes {@code rng} in)
     * @param profile                the deciding IGL's profile
     * @param ticksInPhase           how long the current phase has been active
     * @param previousLeadingOptionId the prior evaluation's leading candidate's
     *                                target phase id, if any
     * @param rng                    the match's single RNG instance — exactly one
     *                                draw per candidate in {@code eligibleOptions},
     *                                in that list's order
     * @param weights                scoring coefficients
     * @return the decision
     * @throws NullPointerException if any argument is null
     */
    public static Decision choose(RestrictedRoundView view, List<CandidateOption> eligibleOptions, IglProfile profile,
            int ticksInPhase, Optional<String> previousLeadingOptionId, Rng rng, MidRoundWeights weights) {
        Objects.requireNonNull(view, "view");
        Objects.requireNonNull(eligibleOptions, "eligibleOptions");
        Objects.requireNonNull(profile, "profile");
        Objects.requireNonNull(previousLeadingOptionId, "previousLeadingOptionId");
        Objects.requireNonNull(rng, "rng");
        Objects.requireNonNull(weights, "weights");
        if (eligibleOptions.isEmpty()) {
            return new Decision(Optional.empty(), Optional.empty());
        }

        CandidateOption best = null;
        double bestScore = Double.NEGATIVE_INFINITY;
        for (CandidateOption option : eligibleOptions) {
            double score = score(view, option, profile, previousLeadingOptionId, rng, weights);
            if (score > bestScore) {
                bestScore = score;
                best = option;
            }
        }
        double keepScore = keepCurrentScore(profile, ticksInPhase, weights);
        String leadingId = best.transition().targetPhaseId();
        boolean forced = ticksInPhase >= forcedCallTicks(profile, weights);
        if (forced || bestScore > keepScore + weights.marginToCall()) {
            return new Decision(Optional.of(best.transition()), Optional.of(leadingId));
        }
        return new Decision(Optional.empty(), Optional.of(leadingId));
    }

    private static double score(RestrictedRoundView view, CandidateOption option, IglProfile profile,
            Optional<String> previousLeadingOptionId, Rng rng, MidRoundWeights weights) {
        Optional<ZoneId> site = impliedSite(option.targetDefinition());
        double confidence = site.map(z ->
                io.github.unofficialret3.cssim.engine.tactics.EnemyConfidenceInZoneAtLeast
                        .maxDecayedConfidenceInZone(view, z)).orElse(0.0);
        boolean hasEvidence = confidence > 0.0;
        // Zero evidence must stay neutral, not "confirmed weak": a genuinely-observed
        // low-confidence site (hasEvidence == true) still scores high weakness via
        // (1.0 - confidence), but an unobserved site contributes nothing here — the
        // uncertaintyPenalty term below is the only thing an evidence-free candidate
        // is scored against.
        double siteWeakness = hasEvidence ? (1.0 - confidence) : 0.0;
        double uncertaintyPenalty = hasEvidence ? 0.0
                : (1.0 - profile.riskTolerance()) / 2.0 * weights.uncertaintyPenaltyMagnitude();
        double tagBonus = topTagMatchBonus(option.targetDefinition().tags(), profile.tagPreferenceOrder(), weights);
        double stickyBonus = previousLeadingOptionId.equals(Optional.of(option.transition().targetPhaseId()))
                ? (1.0 - profile.adaptability()) * weights.stickyBonusMagnitude() : 0.0;
        double noise = (rng.nextDouble() - 0.5) * 2.0 * weights.noiseMagnitude();
        return siteWeakness - uncertaintyPenalty + tagBonus + stickyBonus + noise;
    }

    private static double topTagMatchBonus(java.util.Set<TacticArchetype> targetTags, List<TacticArchetype> preferenceOrder,
            MidRoundWeights weights) {
        for (int rank = 0; rank < preferenceOrder.size(); rank++) {
            if (targetTags.contains(preferenceOrder.get(rank))) {
                return (preferenceOrder.size() - rank) / (double) preferenceOrder.size() * weights.tagBonusMagnitude();
            }
        }
        return 0.0;
    }

    private static double keepCurrentScore(IglProfile profile, int ticksInPhase, MidRoundWeights weights) {
        double forcedCallTicks = forcedCallTicks(profile, weights);
        double remainingFraction = Math.max(0.0, 1.0 - ticksInPhase / forcedCallTicks);
        return remainingFraction * weights.keepCurrentBaseMagnitude();
    }

    /** The elapsed-phase-tick ceiling past which {@link #choose} forces a call
     *  regardless of margin (roadmap gate 2, §4.3) — {@code patience} interpolates
     *  this linearly between {@link MidRoundWeights#minForcedCallTicks()} at {@code
     *  patience == 0} and {@link MidRoundWeights#maxForcedCallTicks()} at {@code
     *  patience == 1}. Shared by {@link #choose}'s explicit forced-call check and by
     *  {@link #keepCurrentScore}'s decay, which must use the same ceiling — otherwise
     *  "keep current" could decay to a floor the forced-call check never reaches, or
     *  vice versa. */
    private static double forcedCallTicks(IglProfile profile, MidRoundWeights weights) {
        return weights.minForcedCallTicks()
                + profile.patience() * (weights.maxForcedCallTicks() - weights.minForcedCallTicks());
    }

    /** A candidate's implied site: the first slot in its target definition whose
     *  zone id is, or is a derived zone name-prefixed by, {@code A_SITE} or {@code
     *  B_SITE} — covers a direct site target (push/execute) and a derived staging
     *  zone (split/stage), both of which this analyzer/instantiator pipeline
     *  always names starting with the real site's own value. */
    private static Optional<ZoneId> impliedSite(GameplanDefinition definition) {
        for (GameplanSlot slot : definition.slots()) {
            String value = slot.zoneObjective().value();
            if (value.equals("A_SITE") || value.startsWith("__derived:A_SITE")) return Optional.of(new ZoneId("A_SITE"));
            if (value.equals("B_SITE") || value.startsWith("__derived:B_SITE")) return Optional.of(new ZoneId("B_SITE"));
        }
        return Optional.empty();
    }
}
