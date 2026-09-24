package io.github.unofficialret3.cssim.engine.core;

import java.util.Objects;

/** Persistent team identity, independent of map and playing side.
 * @param value stable lowercase identifier
 */
public record TeamId(String value) {
    /** Validates a persistent identifier.
     * @throws NullPointerException if value is null
     * @throws IllegalArgumentException if value is not a lowercase identifier
     */
    public TeamId {
        Objects.requireNonNull(value, "value");
        if (!value.matches("[a-z][a-z0-9_]*")) throw new IllegalArgumentException("Invalid team ID: " + value);
    }
}
