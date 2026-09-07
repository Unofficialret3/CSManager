package io.github.unofficialret3.cssim.batch;

import io.github.unofficialret3.cssim.engine.core.*;
import java.util.List;

/**
 * Compact result; full event streams are discarded after aggregation.
 * @param index zero-based batch index
 * @param seed actual engine seed
 * @param aSide team A side
 * @param winner winning side
 * @param reason round end reason
 * @param ticks elapsed simulation ticks
 * @param planted whether a plant completed
 * @param eventHash canonical engine event hash
 * @param players immutable per-player results in roster order
 */
public record RoundSample(int index, long seed, Side aSide, Side winner, RoundEndReason reason, int ticks, boolean planted, String eventHash, List<PlayerRound> players) {
    /**
     * Copies list inputs to isolate the result from later mutation.
     * @param index zero-based batch index
     * @param seed actual engine seed
     * @param aSide team A side
     * @param winner winning side
     * @param reason round end reason
     * @param ticks elapsed simulation ticks
     * @param planted whether a plant completed
     * @param eventHash canonical engine event hash
     * @param players immutable per-player results in roster order
     * @throws NullPointerException if a list or list entry is null
     */
    public RoundSample {
        players = List.copyOf(players);
    }
}
