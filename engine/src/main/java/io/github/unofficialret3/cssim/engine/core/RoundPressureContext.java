package io.github.unofficialret3.cssim.engine.core;

/** Immutable public pre-round score snapshot for decision noise (J-09).
 * Stage wins mean regulation wins or wins in the current overtime block; cumulative
 * scores are retained for diagnostics but never mistaken for OT matchpoint.
 * @param tScore cumulative map wins of the team currently playing T
 * @param ctScore cumulative map wins of the team currently playing CT
 * @param tStageWins T team's wins in the active regulation/OT block
 * @param ctStageWins CT team's wins in the active regulation/OT block
 * @param winTarget wins needed to finish the active stage
 * @param overtime whether the active stage is overtime
 */
public record RoundPressureContext(int tScore, int ctScore, int tStageWins, int ctStageWins,
        int winTarget, boolean overtime) {
    /** No match importance for old standalone and fixed-count round diagnostics. */
    public static final RoundPressureContext NEUTRAL = new RoundPressureContext(0, 0, 0, 0, 13, false);
    private static final double PROGRESS_WEIGHT = 0.25;
    private static final double MAP_POINT_WEIGHT = 0.35;
    private static final double OVERTIME_WEIGHT = 0.20;
    /** Canonical formula and constants included in replay/content fingerprints. */
    public static final String POLICY = "J09-pressure-v1;importance=" + PROGRESS_WEIGHT
            + "*max(stage)/target*(1-abs(stageDifference)/target)+" + MAP_POINT_WEIGHT
            + "*eitherMapPoint+" + OVERTIME_WEIGHT + "*OT;combine=n+(1-n)*importance;stakes=0;experience=0";

    /** Validates public score bounds; terminal stage scores remain inspectable.
     * @throws IllegalArgumentException if scores are negative/inconsistent or target is below two
     */
    public RoundPressureContext {
        if (winTarget < 2 || tScore < 0 || ctScore < 0 || tStageWins < 0 || ctStageWins < 0
                || tStageWins > tScore || ctStageWins > ctScore
                || tStageWins > winTarget || ctStageWins > winTarget)
            throw new IllegalArgumentException("Invalid pressure score context");
    }

    /** Reports whether this side can finish the map by winning the next round.
     * @param side current side
     * @return true at one win below the active stage's win target
     * @throws NullPointerException if side is null
     */
    public boolean mapPoint(Side side) {
        java.util.Objects.requireNonNull(side);
        return (side == Side.T ? tStageWins : ctStageWins) == winTarget - 1;
    }

    /** Computes bounded importance exclusively from public facts; no RNG or hidden state.
     * The coefficients are uncalibrated simulator policy, not psychological estimates.
     * @return importance in [0, 0.8]
     */
    public double importance() {
        double progress = Math.max(tStageWins, ctStageWins) / (double) winTarget;
        double closeness = 1 - Math.abs((double) tStageWins - ctStageWins) / winTarget;
        return PROGRESS_WEIGHT * progress * closeness
                + (mapPoint(Side.T) || mapPoint(Side.CT) ? MAP_POINT_WEIGHT : 0)
                + (overtime ? OVERTIME_WEIGHT : 0);
    }
}
