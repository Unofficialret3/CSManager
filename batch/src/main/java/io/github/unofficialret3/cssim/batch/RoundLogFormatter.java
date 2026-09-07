package io.github.unofficialret3.cssim.batch;

import io.github.unofficialret3.cssim.engine.core.Engine;
import io.github.unofficialret3.cssim.engine.core.Event;
import io.github.unofficialret3.cssim.engine.core.Tick;

import java.util.Locale;

/**
 * Turns engine {@link Event}s into human-readable round-log lines. Lives in {@code batch},
 * not {@code engine} — the engine emits typed events and renders nothing itself (roadmap
 * 1.2); this is one of the stream's external consumers.
 *
 * The {@code switch} over {@link Event} is exhaustive because {@code Event} is sealed: the
 * compiler will refuse to build once a new event type (Block C onward) is added here without
 * a matching {@code case}.
 */
public final class RoundLogFormatter {

    /**
     * Creates a round-log formatter.
     */
    public RoundLogFormatter() {
    }

    /**
     * Formats a single event as one round-log line.
     *
     * @param event the event to format
     * @return a human-readable line, without a trailing newline
     */
    public String format(Event event) {
        return switch (event) {
            case Tick tick -> String.format(
                    Locale.ROOT,
                    "[tick %4d] %.1fs",
                    tick.tickIndex(),
                    tick.tickIndex() * Engine.TICK_MS / 1000.0);
        };
    }
}
