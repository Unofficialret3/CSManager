package io.github.unofficialret3.cssim.engine.igl;

import io.github.unofficialret3.cssim.engine.tactics.GameplanAssignment;
import io.github.unofficialret3.cssim.engine.tactics.GameplanDefinition;

import java.util.List;
import java.util.Objects;

/**
 * One {@link TeamPlanEvaluator} recommendation (roadmap I, §6.1): the selected plan,
 * its fixed-binding assignment, every candidate's score breakdown, and structured
 * reasons — a caller renders user-facing prose from {@link #reasons()}, never
 * inventing knowledge the evaluator didn't have.
 *
 * @param selected        the winning {@link GameplanDefinition}
 * @param assignment       {@code selected} bound to five players, in slot order
 * @param candidateScores  every candidate's score breakdown, sorted best-first by
 *                         {@link CandidateScore#totalScore()} — the "top
 *                         alternatives" view; slice past index 0 for alternatives
 *                         alone
 * @param reasons          structured reason codes for this selection
 */
public record Recommendation(GameplanDefinition selected, GameplanAssignment assignment,
        List<CandidateScore> candidateScores, List<ReasonCode> reasons) {

    /**
     * Validates and defensively copies a recommendation.
     *
     * @throws NullPointerException if any argument, or any element of {@code
     *                              candidateScores}/{@code reasons}, is null
     */
    public Recommendation {
        Objects.requireNonNull(selected, "selected");
        Objects.requireNonNull(assignment, "assignment");
        candidateScores = List.copyOf(Objects.requireNonNull(candidateScores, "candidateScores"));
        reasons = List.copyOf(Objects.requireNonNull(reasons, "reasons"));
    }
}
