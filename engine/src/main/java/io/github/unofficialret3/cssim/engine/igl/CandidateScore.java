package io.github.unofficialret3.cssim.engine.igl;

import io.github.unofficialret3.cssim.engine.tactics.GameplanDefinition;

import java.util.Objects;

/**
 * One candidate gameplan's scored breakdown (roadmap I, P5's I6 evaluator) — every
 * component kept separate so a caller can explain a selection without re-deriving it.
 *
 * @param plan                    the scored candidate
 * @param styleAffinity           how well {@code plan}'s tags match the IGL's ranked
 *                                preferences (higher is better)
 * @param estimatedTacticalValue  a pre-I9 prior on this plan's tactical value —
 *                                {@code 0.0} until Block I's P9 supplies real
 *                                evidence (see {@link TeamPlanEvaluator})
 * @param estimatedRiskMismatch   distance between {@code plan}'s implied risk and the
 *                                IGL's risk tolerance (lower is better)
 * @param noise                   this candidate's Leadership-scaled bounded error
 *                                draw, added to {@code estimatedTacticalValue}
 * @param totalScore              {@code styleAffinity + (estimatedTacticalValue +
 *                                noise) - estimatedRiskMismatch}
 */
public record CandidateScore(GameplanDefinition plan, double styleAffinity, double estimatedTacticalValue,
        double estimatedRiskMismatch, double noise, double totalScore) {

    /**
     * Validates a candidate score.
     *
     * @throws NullPointerException if {@code plan} is null
     */
    public CandidateScore {
        Objects.requireNonNull(plan, "plan");
    }
}
