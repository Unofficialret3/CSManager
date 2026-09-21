package io.github.unofficialret3.cssim.engine.igl;

import io.github.unofficialret3.cssim.engine.map.ZoneId;

import java.util.Objects;

/**
 * Folds observed rounds into a {@link SiteCommitmentTendency} (roadmap I, P9/§11.2).
 * Stateless by design, matching {@link TeamPlanEvaluator}'s shape in this same package
 * (final class, private constructor, all-static methods) - so its reads are provably
 * pure. {@code batch.SequenceRunner} (roadmap I, P9b) drives a sequence of rounds and
 * folds each observation through this class, but keeps no stateful container of its
 * own either - a caller threads one {@link SiteCommitmentTendency} through
 * successive {@link #observe} calls directly.
 */
public final class SiteCommitmentTracker {

    public static final ZoneId A_SITE = new ZoneId("A_SITE");
    public static final ZoneId B_SITE = new ZoneId("B_SITE");

    private SiteCommitmentTracker() {
    }

    /**
     * Folds one observed round's site commitment into a tendency. A round with no
     * observation is simply never passed here - the caller decides whether a round
     * produced an observation at all; this method only ever sees clean, real ones,
     * which is how roadmap I §11.2's "in a no-opportunity round, add no negative
     * evidence" is implemented: there is no code path here that could add one.
     *
     * @param current       the tendency before this round's observation
     * @param committedSite the site the opponent committed to this round - must be
     *                      A_SITE or B_SITE
     * @param adaptability  this IGL's {@link IglProfile#adaptability()}, {@code [0, 1]}
     * @param roundIndex    the round this observation came from; must be strictly
     *                      greater than {@code current.lastUpdatedRound()}
     * @return an updated tendency; {@code current} is unchanged
     * @throws NullPointerException     if {@code current} or {@code committedSite} is null
     * @throws IllegalArgumentException if {@code committedSite} is neither A_SITE nor
     *                                  B_SITE, if {@code adaptability} is outside
     *                                  {@code [0, 1]}, or if {@code roundIndex} does not
     *                                  strictly exceed {@code current.lastUpdatedRound()}
     */
    public static SiteCommitmentTendency observe(SiteCommitmentTendency current,
            ZoneId committedSite, double adaptability, int roundIndex) {
        Objects.requireNonNull(current, "current");
        Objects.requireNonNull(committedSite, "committedSite");
        if (!committedSite.equals(A_SITE) && !committedSite.equals(B_SITE)) {
            throw new IllegalArgumentException("committedSite must be A_SITE or B_SITE, was " + committedSite);
        }
        if (!Double.isFinite(adaptability) || adaptability < 0 || adaptability > 1) {
            throw new IllegalArgumentException("adaptability must be in [0, 1], was " + adaptability);
        }
        if (roundIndex <= current.lastUpdatedRound()) {
            throw new IllegalArgumentException("roundIndex must strictly exceed lastUpdatedRound ("
                    + current.lastUpdatedRound() + "), was " + roundIndex);
        }
        double observedOutcome = committedSite.equals(A_SITE) ? 1.0 : 0.0;
        double updatedEstimate = current.aSiteEstimate() + adaptability * (observedOutcome - current.aSiteEstimate());
        int updatedOpportunities = Math.min(current.opportunities() + 1, SiteCommitmentTendency.EVIDENCE_WINDOW);
        return new SiteCommitmentTendency(current.observedSide(), current.map(), updatedOpportunities,
                updatedEstimate, roundIndex);
    }
}
