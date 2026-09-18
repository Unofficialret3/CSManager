package io.github.unofficialret3.cssim.engine.igl;

/**
 * A concise, structured reason a {@link TeamPlanEvaluator} recommendation was made
 * (roadmap I, §6.1) — a caller renders prose from these, never the reverse; multiple
 * may apply to one {@link Recommendation}.
 */
public enum ReasonCode {
    /** The selected plan also has the highest {@link CandidateScore#styleAffinity()} among candidates. */
    PREFERRED_STYLE,
    /** The selected plan also has the lowest {@link CandidateScore#estimatedRiskMismatch()} among candidates. */
    RISK_ALIGNED,
    /** The selected plan differs from the noise-free argmax — Leadership's bounded error changed the outcome. */
    NOISE_INFLUENCED_SELECTION,
    /** The designated IGL's Leadership is below 50 — a contextual flag independent of whether noise flipped this call. */
    LOW_LEADERSHIP
}
