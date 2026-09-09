package io.github.unofficialret3.cssim.engine.ai;

import java.util.List;
import java.util.Objects;

/**
 * A named bundle of {@link RoleRule}s (roadmap F6) — "what a player is told to do this
 * round," distinct from {@code Attributes} (capable of) and {@code Disposition}
 * (wants to). Loaded from {@code data/roles.json} by {@code RoleCatalogLoader}: a new
 * rule <em>type</em> is Java (rare), a new <em>role</em> is this record's data (the
 * common case) — a name plus a combination of already-existing rule types with their
 * own parameters.
 *
 * @param name  the role's name, e.g. {@code "Anchor"} — used only for logging/lookup,
 *              never pattern-matched by the engine
 * @param rules this role's core rules, applied in order
 */
public record Role(String name, List<RoleRule> rules) {

    /**
     * Validates and copies a role.
     *
     * @throws NullPointerException     if an argument or list element is null
     * @throws IllegalArgumentException if the name is blank
     */
    public Role {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(rules, "rules");
        if (name.isBlank()) {
            throw new IllegalArgumentException("name must not be blank");
        }
        rules = List.copyOf(rules);
    }
}
