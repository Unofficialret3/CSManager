package io.github.unofficialret3.cssim.engine.ai;

import java.util.Map;
import java.util.Objects;

/**
 * A versioned table of {@link Role}s (roadmap F6), loaded from {@code data/roles.json}
 * by {@link RoleCatalogLoader} — mirrors {@link AiWeights}'s own shape and purpose for
 * a different kind of versioned content.
 *
 * @param revision  nonblank content revision, independent of the JSON schema version
 * @param rolesByName every defined role, keyed by name
 */
public record RoleCatalog(String revision, Map<String, Role> rolesByName) {

    /**
     * Validates and copies a catalog.
     *
     * @throws NullPointerException     if an argument is null
     * @throws IllegalArgumentException if the revision is blank
     */
    public RoleCatalog {
        Objects.requireNonNull(revision, "revision");
        Objects.requireNonNull(rolesByName, "rolesByName");
        if (revision.isBlank()) {
            throw new IllegalArgumentException("revision must not be blank");
        }
        rolesByName = Map.copyOf(rolesByName);
    }

    /**
     * Looks up one role by name.
     *
     * @param name the role's name
     * @return the role
     * @throws IllegalArgumentException if no role with that name is defined
     */
    public Role require(String name) {
        Role role = rolesByName.get(name);
        if (role == null) {
            throw new IllegalArgumentException("unknown role: " + name);
        }
        return role;
    }

    /**
     * Returns whether a role with this name is defined.
     *
     * @param name the role's name
     * @return {@code true} if a role with that name is defined
     */
    public boolean contains(String name) {
        return rolesByName.containsKey(name);
    }
}
