package io.github.unofficialret3.cssim.manager.match;
import io.github.unofficialret3.cssim.manager.season.*;
/** Official result facade; all world mutation remains in SeasonCoordinator. */
public final class MatchCompletion {
    /** Stateless boundary. */
    private MatchCompletion() { }
    /** Applies one completed BO atomically and exactly once.
     * @param state official season
     * @param prepared active immutable snapshot
     * @param result terminal outcome
     * @return resulting season
     * @throws IllegalArgumentException if input is unrelated, stale or conflicting
     * @throws NullPointerException if input is null
     */
    public static SeasonState apply(SeasonState state,PreparedMatch prepared,CompletedSeries result) { return SeasonCoordinator.complete(state,prepared,result); }
}
