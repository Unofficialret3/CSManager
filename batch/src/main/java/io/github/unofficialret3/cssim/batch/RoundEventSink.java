package io.github.unofficialret3.cssim.batch;

import io.github.unofficialret3.cssim.engine.core.EventStream;
import java.io.IOException;

/**
 * Receives one finished round's raw event stream before the batch reduces and discards it
 * (roadmap D6). Exists so an exporter can persist events without {@link RoundSample}
 * retaining them: at 100,000 rounds keeping every stream would not fit in memory, which is
 * why {@link BatchRunner#runWithEvents} streams one round at a time instead.
 */
@FunctionalInterface
public interface RoundEventSink {

    /**
     * Accepts one completed round's events.
     *
     * @param index zero-based batch index, matching {@link RoundSample#index()}
     * @param seed the actual engine seed used for this round
     * @param stream the round's complete event stream; valid only for the duration of this
     *               call, since the caller is free to discard it afterwards
     * @throws IOException if the sink cannot persist the round
     */
    void accept(int index, long seed, EventStream stream) throws IOException;
}
