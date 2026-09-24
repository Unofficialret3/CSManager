package io.github.unofficialret3.cssim.engine.core;

/** Bounded lifecycle configuration; economy is a separate versioned contract.
 * @param bestOf number of maps in a BO1, BO3 or BO5
 * @param regulationRoundsPerHalf regulation half length
 * @param overtimeRoundsPerHalf overtime half length; tied blocks repeat
 * @param maxRoundsPerMap safety limit that aborts, never awards a winner
 * @param maxTicksPerSeries global simulated-tick safety limit
 */
public record MatchFormat(int bestOf, int regulationRoundsPerHalf, int overtimeRoundsPerHalf,
        int maxRoundsPerMap, int maxTicksPerSeries) {
    /** Validates lifecycle bounds and prevents score arithmetic overflow.
     * @throws IllegalArgumentException if format or bounds are invalid
     */
    public MatchFormat {
        if (bestOf != 1 && bestOf != 3 && bestOf != 5)
            throw new IllegalArgumentException("bestOf must be 1, 3 or 5");
        if (regulationRoundsPerHalf <= 0 || overtimeRoundsPerHalf <= 0
                || regulationRoundsPerHalf > Integer.MAX_VALUE / 2
                || overtimeRoundsPerHalf > Integer.MAX_VALUE / 2
                || maxRoundsPerMap < 2L * regulationRoundsPerHalf + 2L * overtimeRoundsPerHalf
                || maxTicksPerSeries <= 0)
            throw new IllegalArgumentException("Invalid match limits");
    }
    /** Returns how many map wins finish the series.
     * @return strict majority of scheduled maps
     */
    public int mapsToWin() { return bestOf / 2 + 1; }

    /** Returns the round-win count that finishes regulation outright (J-06, roadmap J3).
     * @return one more than a regulation half's round count
     */
    public int regulationWinTarget() { return regulationRoundsPerHalf + 1; }

    /** Returns the block-local round-win count that finishes an overtime block.
     * @return one more than an overtime half's round count
     */
    public int overtimeWinTarget() { return overtimeRoundsPerHalf + 1; }
}
