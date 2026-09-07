package io.github.unofficialret3.cssim.batch;

import io.github.unofficialret3.cssim.engine.core.*;
import java.util.List;

/**
 * Immutable ordered samples and aggregates from one batch.
 * @param rounds results in seed/index order
 * @param teams A then B aggregate metrics
 * @param players player summaries in roster order
 * @param duration round duration distribution
 */
public record BatchReport(List<RoundSample> rounds, List<TeamSummary> teams, List<PlayerSummary> players, DurationSummary duration) {
    /**
     * Copies list inputs to isolate the result from later mutation.
     * @param rounds results in seed/index order
     * @param teams A then B aggregate metrics
     * @param players player summaries in roster order
     * @param duration round duration distribution
     * @throws NullPointerException if a list or list entry is null
     */
    public BatchReport {
        rounds = List.copyOf(rounds);
        teams = List.copyOf(teams);
        players = List.copyOf(players);
    }
}
