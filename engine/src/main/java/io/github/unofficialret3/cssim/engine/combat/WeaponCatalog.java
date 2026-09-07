package io.github.unofficialret3.cssim.engine.combat;

import java.util.List;
import java.util.Objects;

/**
 * A versioned immutable weapon table in source order. It belongs to setup/content,
 * never to a global mutable registry; future replays must retain the content revision.
 * @param revision nonblank content revision, independent of the JSON schema version
 * @param weapons nonempty definitions in deterministic source order, with unique IDs
 */
public record WeaponCatalog(String revision, List<WeaponDefinition> weapons) {
    /**
     * Validates and copies a table, rejecting ambiguous IDs.
     * @param revision nonblank content revision
     * @param weapons nonempty definitions with unique IDs
     * @throws NullPointerException if an argument or weapon entry is null
     * @throws IllegalArgumentException if the revision is blank, the table is empty or IDs repeat
     */
    public WeaponCatalog {
        Objects.requireNonNull(revision, "revision");
        weapons = List.copyOf(weapons);
        if (revision.isBlank() || weapons.isEmpty()) {
            throw new IllegalArgumentException("revision and weapons must not be empty");
        }
        for (int i = 0; i < weapons.size(); i++) {
            for (int j = 0; j < i; j++) {
                if (weapons.get(i).id().equals(weapons.get(j).id())) {
                    throw new IllegalArgumentException("duplicate weapon id: " + weapons.get(i).id());
                }
            }
        }
    }

    /**
     * Resolves an ID without falling back to a different weapon.
     * @param id stable weapon identifier
     * @return the matching immutable definition
     * @throws NullPointerException if id is null
     * @throws IllegalArgumentException if the ID is unknown
     */
    public WeaponDefinition require(String id) {
        Objects.requireNonNull(id, "id");
        for (WeaponDefinition weapon : weapons) {
            if (weapon.id().equals(id)) return weapon;
        }
        throw new IllegalArgumentException("unknown weapon id: " + id);
    }
}
