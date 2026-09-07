package io.github.unofficialret3.cssim.engine.core;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HexFormat;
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

    /**
     * Computes a fingerprint of everything recorded so far, in emission order (roadmap
     * 1.1/1.3: "gleicher Seed ⇒ byte-identisches Ergebnis"). Two streams produced by
     * identical {@code (MatchSetup, Seed)} runs must return equal hashes; this is what
     * A5's determinism test and, later, cheap replay/regression comparisons rely on.
     *
     * Built from each event's canonical {@link Record#toString()} (records derive it
     * from their components, not object identity), digested with SHA-256 — deliberately
     * not {@link List#hashCode()}, whose 32-bit result collides far too easily once
     * batch runs are comparing thousands of streams (Block D).
     *
     * @return the lowercase hex-encoded SHA-256 digest of the recorded events
     */
    public String contentHash() {
        MessageDigest digest;
        try {
            digest = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            // Every conforming JVM must provide SHA-256 (JDK algorithm spec) - this
            // can't actually happen, so surface it as a programming-environment error.
            throw new IllegalStateException("SHA-256 not available", e);
        }
        for (Event event : events) {
            digest.update(event.toString().getBytes(StandardCharsets.UTF_8));
            digest.update((byte) '\n');
        }
        return HexFormat.of().formatHex(digest.digest());
    }
}
