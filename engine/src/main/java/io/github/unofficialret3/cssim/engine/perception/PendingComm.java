package io.github.unofficialret3.cssim.engine.perception;

import io.github.unofficialret3.cssim.engine.core.PlayerId;
import io.github.unofficialret3.cssim.engine.map.ZoneId;

import java.util.Objects;

/**
 * A relayed sighting waiting to arrive (roadmap E3) — queued by {@link Comms#relay} and
 * delivered by {@code RoundSimulator} once {@code deliveryTick} arrives, the same way a
 * real callout is heard a moment after the sighting itself, not instantly.
 *
 * @param recipient    who this message is being relayed to
 * @param enemyId      the enemy the message is about
 * @param zone         the zone the sender saw them in — content isn't corrupted by a
 *                     bad comms roll in this model, only dropped entirely or trusted
 *                     less; see {@link Comms}'s class doc for why
 * @param confidence   the belief's confidence once delivered, already discounted by
 *                     both sides' {@code Communication}
 * @param deliveryTick the tick this message arrives and is written into the
 *                     recipient's belief state
 */
public record PendingComm(PlayerId recipient, PlayerId enemyId, ZoneId zone, double confidence, int deliveryTick) {

    /**
     * Validates this pending message.
     *
     * @throws NullPointerException     if {@code recipient}, {@code enemyId}, or
     *                                  {@code zone} is null
     * @throws IllegalArgumentException if {@code deliveryTick} is negative, or
     *                                  {@code confidence} is outside {@code [0, 1]}
     */
    public PendingComm {
        Objects.requireNonNull(recipient, "recipient");
        Objects.requireNonNull(enemyId, "enemyId");
        Objects.requireNonNull(zone, "zone");
        if (deliveryTick < 0) {
            throw new IllegalArgumentException("deliveryTick must be nonnegative, was " + deliveryTick);
        }
        if (!Double.isFinite(confidence) || confidence < 0 || confidence > 1) {
            throw new IllegalArgumentException("confidence must be in [0, 1], was " + confidence);
        }
    }
}
