package io.github.unofficialret3.cssim.engine.igl;

import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.map.MapId;

import java.util.Objects;

/**
 * One opponent side's observed bombsite-commitment tendency on one map (roadmap I,
 * P9/§11): a running estimate of how likely that side is to commit to A_SITE versus
 * B_SITE, learned from observed rounds. Immutable; {@link SiteCommitmentTracker#observe}
 * returns an updated copy rather than mutating in place, matching {@code
 * EnemyBelief}'s replace-not-mutate convention.
 *
 * @param observedSide     the side this tendency describes - always the opponent's
 *                         side from the observing IGL's perspective; this type itself
 *                         does not enforce that, it simply stores whichever side its
 *                         caller supplies
 * @param map              the map this tendency is scoped to; a tendency on one map
 *                         says nothing about another
 * @param opportunities    how many observed rounds have contributed evidence, capped
 *                         at {@link #EVIDENCE_WINDOW} - a reporting/confidence signal
 *                         only, it does not gate or scale the update formula itself
 * @param aSiteEstimate    current belief that this side commits to A_SITE, {@code [0,
 *                         1]}; the B_SITE estimate is implicitly {@code 1 -
 *                         aSiteEstimate}, since exactly one site is committed to per
 *                         observed round
 * @param lastUpdatedRound the round index this tendency last received an observation,
 *                         or {@code -1} if it has never been updated
 */
public record SiteCommitmentTendency(Side observedSide, MapId map, int opportunities,
        double aSiteEstimate, int lastUpdatedRound) {

    /** How many observed rounds a tendency's {@link #opportunities} can report at
     *  most - a chosen constant (not derived from the roadmap document), reflecting
     *  roughly one half's worth of rounds: long enough to support an opinion, short
     *  enough to stay a meaningful "how much recent evidence" signal. This bounds only
     *  the reported counter - it does not enter {@link SiteCommitmentTracker#observe}'s
     *  update formula, whose own exponential decay is what keeps old evidence from
     *  permanently dominating a changed opponent (roadmap I, §11.2). */
    public static final int EVIDENCE_WINDOW = 20;

    /** An unobserved tendency assumes no site lean - a chosen constant, matching
     *  {@code IglProfile#NEUTRAL}'s own "no information, no opinion" convention. */
    public static final double NEUTRAL_PRIOR = 0.5;

    /**
     * Validates and defensively copies a tendency.
     *
     * @throws NullPointerException     if {@code observedSide} or {@code map} is null
     * @throws IllegalArgumentException if {@code opportunities} is outside {@code [0,
     *                                  EVIDENCE_WINDOW]}, if {@code aSiteEstimate} is
     *                                  non-finite or outside {@code [0, 1]}, or if
     *                                  {@code lastUpdatedRound} is less than {@code -1}
     */
    public SiteCommitmentTendency {
        Objects.requireNonNull(observedSide, "observedSide");
        Objects.requireNonNull(map, "map");
        if (opportunities < 0 || opportunities > EVIDENCE_WINDOW) {
            throw new IllegalArgumentException(
                    "opportunities must be in [0, " + EVIDENCE_WINDOW + "], was " + opportunities);
        }
        if (!Double.isFinite(aSiteEstimate) || aSiteEstimate < 0 || aSiteEstimate > 1) {
            throw new IllegalArgumentException("aSiteEstimate must be in [0, 1], was " + aSiteEstimate);
        }
        if (lastUpdatedRound < -1) {
            throw new IllegalArgumentException("lastUpdatedRound must be -1 or nonnegative, was " + lastUpdatedRound);
        }
    }

    /**
     * Creates a fresh, unobserved tendency.
     *
     * @param observedSide the side this tendency will describe
     * @param map          the map this tendency is scoped to
     * @return a tendency with zero opportunities, {@link #NEUTRAL_PRIOR}, and no last
     *         updated round
     * @throws NullPointerException if either argument is null
     */
    public static SiteCommitmentTendency initial(Side observedSide, MapId map) {
        return new SiteCommitmentTendency(observedSide, map, 0, NEUTRAL_PRIOR, -1);
    }
}
