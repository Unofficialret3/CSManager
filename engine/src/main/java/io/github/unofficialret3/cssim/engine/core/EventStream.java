package io.github.unofficialret3.cssim.engine.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The engine's output: an ordered, append-only record of everything that happened in a
 * match (roadmap 1.2). Backed by an {@link ArrayList}, never a {@code Hash*} collection
 * — iteration order here is the round-log's and the future determinism hash's (A5) order,
 * so it must be exactly emission order, every time (roadmap 1.1).
 *
 * {@link #add(Event)} is public because event-producing code will eventually live across
 * several {@code engine} packages (combat, perception, ai, …), not just {@code core}, and
 * Java's package-private access can't span packages within the same module. Only engine
 * code should call it in practice — {@code batch}/{@code viewer} consume the stream, they
 * don't append to it.
 */
public final class EventStream {

    private final List<Event> events = new ArrayList<>();

    /**
     * Creates an empty event stream.
     */
    public EventStream() {
    }

    /**
     * Appends an event. Must be called in the exact order the event occurred in the
     * simulation — this order is the stream's only notion of "when" relative to other
     * events at the same tick (roadmap 1.1: fixed consumption/emission order).
     *
     * @param event the event to record
     */
    public void add(Event event) {
        events.add(event);
    }

    /**
     * Returns every event recorded so far, in emission order.
     *
     * @return an unmodifiable view of the recorded events
     */
    public List<Event> events() {
        return Collections.unmodifiableList(events);
    }
}
