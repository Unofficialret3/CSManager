package io.github.unofficialret3.cssim.engine.tactics;

import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.map.MapId;

import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * A typed, single-phase gameplan (roadmap I, I1/§4.2) — a named, tagged, five-slot
 * assignment of zone (and optional utility) objectives for one side on one map. No
 * phase graph yet: Block I's P6 is what turns this into a bounded sequence of these.
 *
 * @param id          stable tactic identifier
 * @param revision    content revision, independent of any JSON schema version
 * @param mapId       the map this plan is authored for
 * @param side        the side this plan is authored for
 * @param displayName human-readable name
 * @param tags        this plan's declared style tags (roadmap I-B); deduplicated.
 *                    Lookup-only: iteration order is not guaranteed stable, do not
 *                    rely on it.
 * @param slots       exactly five player slots, in stable authoring order
 */
public record GameplanDefinition(
        String id, String revision, MapId mapId, Side side, String displayName,
        Set<TacticArchetype> tags, List<GameplanSlot> slots) {

    /**
     * Validates and defensively copies a gameplan definition.
     *
     * @throws NullPointerException     if any argument, or any element of {@code
     *                                   slots}, is null
     * @throws IllegalArgumentException if {@code id}, {@code revision} or {@code
     *                                   displayName} is blank, if {@code slots} does
     *                                   not contain exactly five entries, or if {@code
     *                                   tags} contains both {@link
     *                                   TacticArchetype#SLOW_TEMPO} and {@link
     *                                   TacticArchetype#FAST_TEMPO}
     */
    public GameplanDefinition {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(revision, "revision");
        Objects.requireNonNull(mapId, "mapId");
        Objects.requireNonNull(side, "side");
        Objects.requireNonNull(displayName, "displayName");
        tags = Set.copyOf(Objects.requireNonNull(tags, "tags"));
        slots = List.copyOf(Objects.requireNonNull(slots, "slots"));
        if (id.isBlank()) {
            throw new IllegalArgumentException("id must not be blank");
        }
        if (revision.isBlank()) {
            throw new IllegalArgumentException("revision must not be blank");
        }
        if (displayName.isBlank()) {
            throw new IllegalArgumentException("displayName must not be blank");
        }
        if (slots.size() != 5) {
            throw new IllegalArgumentException("GameplanDefinition needs exactly five slots, got " + slots.size());
        }
        if (tags.contains(TacticArchetype.SLOW_TEMPO) && tags.contains(TacticArchetype.FAST_TEMPO)) {
            throw new IllegalArgumentException("tags cannot contain both SLOW_TEMPO and FAST_TEMPO");
        }
    }
}
