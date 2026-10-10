package io.github.unofficialret3.cssim.manager.season;
import io.github.unofficialret3.cssim.manager.match.*;
/** Explicit revision-checked manager input. */
public sealed interface SeasonCommand permits SeasonCommand.BeginMatch,SeasonCommand.FinishMatch,SeasonCommand.NextWeek {
    /** Stable input identity for duplicate detection.
     * @return command identity
     */
    String id();
    /** Expected world revision before applying this command.
     * @return nonnegative revision
     */
    long revision();
    /** Freezes the next series.
     * @param id command identity
     * @param revision expected world revision
     * @param match prepared snapshot
     */
    record BeginMatch(String id,long revision,PreparedMatch match) implements SeasonCommand { }
    /** Accepts exactly one official result.
     * @param id command identity
     * @param revision expected world revision
     * @param result terminal engine outcome
     */
    record FinishMatch(String id,long revision,CompletedSeries result) implements SeasonCommand { }
    /** Acknowledges a completed weekly tournament.
     * @param id command identity
     * @param revision expected world revision
     */
    record NextWeek(String id,long revision) implements SeasonCommand { }
}
