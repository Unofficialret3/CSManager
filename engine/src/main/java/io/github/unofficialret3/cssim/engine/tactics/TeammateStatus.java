package io.github.unofficialret3.cssim.engine.tactics;

import io.github.unofficialret3.cssim.engine.core.PlayerId;
import io.github.unofficialret3.cssim.engine.map.ZoneId;

import java.util.Objects;
import java.util.Optional;

/**
 * One own-team player's coarse status as of the beginning of a tick (roadmap I,
 * P6/§7.2's "perfect own-team coordination approximation") — alive/zone only, never
 * exact position or health.
 *
 * @param id    the player
 * @param alive whether this player is currently alive
 * @param zone  this player's current zone, empty if dead (a dead player's last
 *              position isn't meaningful for readiness)
 */
public record TeammateStatus(PlayerId id, boolean alive, Optional<ZoneId> zone) {

    /**
     * Validates a status.
     *
     * @throws NullPointerException if {@code id} or {@code zone} is null
     */
    public TeammateStatus {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(zone, "zone");
    }
}
