package io.github.unofficialret3.cssim.batch;

import java.util.Objects;

/**
 * Common-random-number comparison of team A outcomes, paired by index and seed.
 * @param baseline reference batch
 * @param variant changed batch
 */
public record ComparisonReport(BatchReport baseline, BatchReport variant) {
    /**
     * Rejects reports that cannot be paired, rather than silently comparing unrelated samples.
     * @param baseline reference batch
     * @param variant changed batch
     * @throws NullPointerException if either report is null
     * @throws IllegalArgumentException if empty, unequal in length, or not aligned by index and seed
     */
    public ComparisonReport {
        Objects.requireNonNull(baseline); Objects.requireNonNull(variant);
        if (baseline.rounds().isEmpty() || baseline.rounds().size() != variant.rounds().size())
            throw new IllegalArgumentException("Comparison needs equal nonempty batches");
        for (int i = 0; i < baseline.rounds().size(); i++) {
            var a = baseline.rounds().get(i); var b = variant.rounds().get(i);
            if (a.index() != i || b.index() != i || a.seed() != b.seed())
                throw new IllegalArgumentException("Comparison requires aligned indices and seeds");
        }
    }

    /** Counts beneficial outcome changes.
     * @return count of baseline A losses that become variant A wins */
    public int gainedWins() { return changed(1); }

    /** Counts adverse outcome changes.
     * @return count of baseline A wins that become variant A losses */
    public int lostWins() { return changed(-1); }

    /** Counts unchanged win/loss outcomes.
     * @return count of pairs with the same team A win/loss outcome */
    public int unchanged() { return changed(0); }

    /** Computes the mean paired win indicator difference.
     * @return variant minus baseline A win rate, in [-1,1], not percentage points */
    public double winRateChange() { return (gainedWins()-lostWins())/(double)baseline.rounds().size(); }

    private int changed(int target) {
        int count = 0;
        for (int i = 0; i < baseline.rounds().size(); i++) {
            var a = baseline.rounds().get(i); var b = variant.rounds().get(i);
            int delta = (b.winner() == b.aSide() ? 1 : 0) - (a.winner() == a.aSide() ? 1 : 0);
            if (delta == target) count++;
        }
        return count;
    }
}
