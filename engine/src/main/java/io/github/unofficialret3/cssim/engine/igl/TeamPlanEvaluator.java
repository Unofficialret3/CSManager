package io.github.unofficialret3.cssim.engine.igl;

import io.github.unofficialret3.cssim.engine.core.PlayerId;
import io.github.unofficialret3.cssim.engine.core.Rng;
import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.tactics.GameplanAssignment;
import io.github.unofficialret3.cssim.engine.tactics.GameplanDefinition;
import io.github.unofficialret3.cssim.engine.tactics.GameplanSlot;
import io.github.unofficialret3.cssim.engine.tactics.TacticArchetype;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Roadmap I6's recommendation evaluator: scores every compatible {@link
 * GameplanDefinition} against one designated IGL's {@link IglProfile} and Leadership,
 * and selects one via deterministic argmax (roadmap I §6.1/§6.2) — a pure, stateless
 * function, never holding state between calls, so its reads are provably pure
 * (roadmap I §12's P5 exit criterion).
 */
public final class TeamPlanEvaluator {

    /** The bounded-uniform noise draw's magnitude at {@code leadership = 0},
     *  scaling to zero at {@code leadership = 100} — unsourced placeholder, same
     *  order of magnitude as a single top-ranked tag's {@link #styleAffinity}
     *  contribution, pending Block D6/G3 calibration like every other constant in
     *  this package. */
    private static final double NOISE_MAGNITUDE = 1.0;

    private TeamPlanEvaluator() {
    }

    /**
     * Recommends one gameplan for one side, from a fixed candidate list, using one
     * designated IGL's profile and Leadership.
     *
     * @param designatedIglProfile the designated IGL's {@link IglProfile}
     * @param leadership           the designated IGL's {@code Leadership} attribute,
     *                             in {@code [0, 100]} — scales only the bounded error
     *                             on the estimated tactical value, never {@link
     *                             #styleAffinity}
     * @param candidates           every compatible {@link GameplanDefinition} to
     *                             score, in the exact order RNG is consumed — never
     *                             re-sorted
     * @param orderedPlayers       this side's five players, in the stable slot order
     *                             the winning plan's {@link GameplanAssignment} binds
     *                             positionally
     * @param side                 the side this recommendation is for
     * @param rng                  the caller's RNG instance for this draw
     * @param opponentTendency    the opponent's learned site-commitment tendency, if
     *                             any - contributes a real {@code estimatedTacticalValue}
     *                             only when present; must describe the opponent, not
     *                             {@code side} itself, and must match the candidates'
     *                             map
     * @return the recommendation: selected plan, its fixed-binding assignment, every
     *         candidate's score breakdown (sorted best-first), and reason codes
     * @throws NullPointerException     if any argument is null
     * @throws IllegalArgumentException if {@code candidates} is empty, if any
     *                                  candidate's {@link GameplanDefinition#side()}
     *                                  does not equal {@code side}, if {@code
     *                                  orderedPlayers}' size does not match the
     *                                  selected plan's slot count (via {@link
     *                                  GameplanAssignment}), or if {@code leadership}
     *                                  is non-finite or outside [0, 100]
     *                                  , if {@code opponentTendency} is present and
     *                                  its {@code observedSide()} equals {@code side},
     *                                  or if its {@code map()} does not equal {@code
     *                                  candidates.get(0).mapId()}
     */
    public static Recommendation recommend(IglProfile designatedIglProfile, double leadership,
            List<GameplanDefinition> candidates, List<PlayerId> orderedPlayers, Side side, Rng rng,
            Optional<SiteCommitmentTendency> opponentTendency) {
        Objects.requireNonNull(designatedIglProfile, "designatedIglProfile");
        Objects.requireNonNull(candidates, "candidates");
        Objects.requireNonNull(orderedPlayers, "orderedPlayers");
        Objects.requireNonNull(side, "side");
        Objects.requireNonNull(rng, "rng");
        if (candidates.isEmpty()) {
            throw new IllegalArgumentException("candidates must not be empty");
        }
        if (!Double.isFinite(leadership) || leadership < 0 || leadership > 100) {
            throw new IllegalArgumentException("leadership must be in [0, 100], was " + leadership);
        }
        for (GameplanDefinition candidate : candidates) {
            if (candidate.side() != side) {
                throw new IllegalArgumentException(
                        "candidate " + candidate.id() + " is for " + candidate.side() + ", expected " + side);
            }
        }
        if (opponentTendency.isPresent()) {
            SiteCommitmentTendency tendency = opponentTendency.get();
            if (tendency.observedSide() == side) {
                throw new IllegalArgumentException("opponentTendency observes " + side
                        + " - it must describe the opponent, not the side being scored");
            }
            if (!tendency.map().equals(candidates.get(0).mapId())) {
                throw new IllegalArgumentException("opponentTendency's map " + tendency.map()
                        + " does not match candidates' map " + candidates.get(0).mapId());
            }
        }

        List<CandidateScore> scores = new ArrayList<>(candidates.size());
        for (GameplanDefinition candidate : candidates) {
            double styleAffinity = styleAffinity(candidate, designatedIglProfile);
            double estimatedTacticalValue = opponentTendency.map(tendency -> tacticalValue(candidate, tendency)).orElse(0.0);
            double estimatedRiskMismatch = Math.abs(impliedRisk(candidate) - designatedIglProfile.riskTolerance());
            double noise = (2 * rng.nextDouble() - 1) * NOISE_MAGNITUDE * (1 - leadership / 100.0);
            double totalScore = styleAffinity + (estimatedTacticalValue + noise) - estimatedRiskMismatch;
            scores.add(new CandidateScore(candidate, styleAffinity, estimatedTacticalValue, estimatedRiskMismatch, noise, totalScore));
        }

        CandidateScore best = scores.get(0);
        for (CandidateScore score : scores) {
            if (score.totalScore() > best.totalScore()) {
                best = score;
            }
        }
        GameplanAssignment assignment = new GameplanAssignment(best.plan(), orderedPlayers);

        List<CandidateScore> sorted = new ArrayList<>(scores);
        sorted.sort(Comparator.comparingDouble(CandidateScore::totalScore).reversed());

        List<ReasonCode> reasons = reasonsFor(best, scores, leadership);
        return new Recommendation(best.plan(), assignment, List.copyOf(sorted), reasons);
    }

    /** Sums {@code 1/(rank+1)} over every profile-preferred tag the candidate carries
     *  — higher-ranked preferences (lower index) contribute more, unranked tags
     *  contribute nothing. */
    private static double styleAffinity(GameplanDefinition candidate, IglProfile profile) {
        double affinity = 0.0;
        List<TacticArchetype> preferences = profile.tagPreferenceOrder();
        for (int i = 0; i < preferences.size(); i++) {
            if (candidate.tags().contains(preferences.get(i))) {
                affinity += 1.0 / (i + 1);
            }
        }
        return affinity;
    }

    /** Averages {@link #impliedRiskOf} over every tag the candidate carries, so a
     *  multi-tagged plan's risk lean isn't dominated by tag count; untagged plans
     *  read as risk-neutral (0.0). */
    private static double impliedRisk(GameplanDefinition candidate) {
        double total = 0.0;
        int count = 0;
        for (TacticArchetype tag : TacticArchetype.values()) {
            if (candidate.tags().contains(tag)) {
                total += impliedRiskOf(tag);
                count++;
            }
        }
        return count == 0 ? 0.0 : total / count;
    }

    /** {@code signedLean * candidateSiteLean(candidate) * support} (roadmap I,
     *  P9/§11): a centered opponent site-lean, times how strongly {@code candidate}
     *  anchors that same site, times a confidence scale from how much evidence backs
     *  the tendency - see the design spec's §1 worked example. */
    private static double tacticalValue(GameplanDefinition candidate, SiteCommitmentTendency tendency) {
        double signedLean = 2 * tendency.aSiteEstimate() - 1;
        double support = Math.min(1.0, tendency.opportunities() / (double) SiteCommitmentTendency.EVIDENCE_WINDOW);
        return signedLean * candidateSiteLean(candidate) * support;
    }

    /** How strongly a candidate's slots anchor A_SITE versus B_SITE, {@code [-1, 1]} -
     *  {@code 0.0} for a candidate with no site-targeting slots at all (e.g. every
     *  slot targets MID). Slots targeting neither site are excluded from both the
     *  numerator and denominator. */
    private static double candidateSiteLean(GameplanDefinition candidate) {
        int aCount = 0;
        int bCount = 0;
        for (GameplanSlot slot : candidate.slots()) {
            if (slot.zoneObjective().equals(SiteCommitmentTracker.A_SITE)) {
                aCount++;
            } else if (slot.zoneObjective().equals(SiteCommitmentTracker.B_SITE)) {
                bCount++;
            }
        }
        int total = aCount + bCount;
        return total == 0 ? 0.0 : (aCount - bCount) / (double) total;
    }

    /** Unsourced placeholder risk lean per tag, pending Block D6/G3 calibration — an
     *  exhaustive switch so a future archetype fails to compile here unscored. */
    private static double impliedRiskOf(TacticArchetype tag) {
        return switch (tag) {
            case RUSH -> 1.0;
            case FAST_TEMPO -> 0.6;
            case CONTACT_PLAY -> 0.4;
            case SPLIT -> 0.3;
            case MID_CONTROL -> 0.1;
            case DEFAULT -> 0.0;
            case ECO_ADAPTED -> -0.2;
            case UTILITY_HEAVY, EXECUTE -> -0.3;
            case LURK_HEAVY -> -0.4;
            case SLOW_TEMPO, RETAKE_ORIENTED -> -0.6;
        };
    }

    /** Derives {@link ReasonCode}s for the winning score by recomputing the
     *  noise-free argmax (via {@link #noiseFreeScore}) and comparing it, and every
     *  candidate's style/risk components, against {@code best} — never trusts {@code
     *  best.totalScore()} alone, since that already includes noise. */
    private static List<ReasonCode> reasonsFor(CandidateScore best, List<CandidateScore> scores, double leadership) {
        List<ReasonCode> reasons = new ArrayList<>();
        boolean maxStyleAffinity = scores.stream().allMatch(s -> s.styleAffinity() <= best.styleAffinity());
        if (maxStyleAffinity) {
            reasons.add(ReasonCode.PREFERRED_STYLE);
        }
        boolean minRiskMismatch = scores.stream().allMatch(s -> s.estimatedRiskMismatch() >= best.estimatedRiskMismatch());
        if (minRiskMismatch) {
            reasons.add(ReasonCode.RISK_ALIGNED);
        }
        CandidateScore noiseFreeBest = scores.get(0);
        double noiseFreeBestScore = noiseFreeScore(noiseFreeBest);
        for (CandidateScore score : scores) {
            double candidateNoiseFreeScore = noiseFreeScore(score);
            if (candidateNoiseFreeScore > noiseFreeBestScore) {
                noiseFreeBest = score;
                noiseFreeBestScore = candidateNoiseFreeScore;
            }
        }
        if (!noiseFreeBest.plan().equals(best.plan())) {
            reasons.add(ReasonCode.NOISE_INFLUENCED_SELECTION);
        }
        if (leadership < 50) {
            reasons.add(ReasonCode.LOW_LEADERSHIP);
        }
        return List.copyOf(reasons);
    }

    /** {@code totalScore} recomputed without the noise term, for reconstructing what
     *  the argmax would have been absent Leadership's bounded error. */
    private static double noiseFreeScore(CandidateScore score) {
        return score.styleAffinity() + score.estimatedTacticalValue() - score.estimatedRiskMismatch();
    }
}
