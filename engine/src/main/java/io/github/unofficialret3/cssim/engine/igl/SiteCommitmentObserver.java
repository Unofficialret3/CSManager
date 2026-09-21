package io.github.unofficialret3.cssim.engine.igl;

import io.github.unofficialret3.cssim.engine.core.BombPlanted;
import io.github.unofficialret3.cssim.engine.core.Event;
import io.github.unofficialret3.cssim.engine.core.EventStream;
import io.github.unofficialret3.cssim.engine.map.ZoneId;

import java.util.Objects;
import java.util.Optional;

/**
 * Reads which bombsite, if any, was committed to during a finished round (roadmap I,
 * P9/§11.1) - the one unambiguous public fact available. A round with no {@link
 * BombPlanted} event produced no observable commitment; this returns empty rather than
 * guessing from partial information, matching {@code SiteCommitmentTracker}'s own
 * "no-opportunity round, no call to observe" convention. The returned {@link ZoneId},
 * when present, is always one of {@code StandardRound}'s two hardcoded bomb sites -
 * {@link SiteCommitmentTracker#observe} rejects anything else.
 */
public final class SiteCommitmentObserver {

    private SiteCommitmentObserver() {
    }

    /**
     * Derives this round's committed site, if any.
     *
     * @param events a finished round's event stream
     * @return the planted site, or empty if no plant occurred this round
     * @throws NullPointerException if {@code events} is null
     */
    public static Optional<ZoneId> deriveObservedSite(EventStream events) {
        Objects.requireNonNull(events, "events");
        for (Event event : events.events()) {
            if (event instanceof BombPlanted planted) {
                return Optional.of(planted.site());
            }
        }
        return Optional.empty();
    }
}
