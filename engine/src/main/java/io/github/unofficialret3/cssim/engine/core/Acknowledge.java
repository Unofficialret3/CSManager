package io.github.unofficialret3.cssim.engine.core;

/**
 * A no-op decision: "continue, nothing to choose yet." The only {@link Decision} that
 * exists before Block C/I introduce real choices (tactics, side selection, ...).
 */
public record Acknowledge() implements Decision {
}
