package io.github.unofficialret3.cssim.engine.tactics;

import io.github.unofficialret3.cssim.engine.map.ZoneId;

import java.util.Objects;

/**
 * True when the bomb is planted specifically in {@code zone} (roadmap gate 2, §5)
 * — {@link BombStateIs} alone only knows {@code PLANTED} happened somewhere;
 * {@code core.Planted} already carries the site, this predicate is what exposes it
 * to tactic content, for CT retake's "fire only once planted at this specific site."
 *
 * @param zone the site to check
 */
public record BombPlantedInZone(ZoneId zone) implements CallPredicate {

    /** @throws NullPointerException if {@code zone} is null */
    public BombPlantedInZone {
        Objects.requireNonNull(zone, "zone");
    }

    /**
     * Evaluates whether the bomb is currently planted in {@link #zone}.
     *
     * @param view                  this tick's restricted evidence snapshot
     * @param activePhaseAssignment unused by this predicate
     * @return {@link TriState#TRUE} if {@code view.plantedSite()} holds {@link
     *     #zone}, {@link TriState#FALSE} otherwise (including when the bomb is not
     *     planted at all)
     * @throws NullPointerException if {@code view} is null
     */
    @Override
    public TriState evaluate(RestrictedRoundView view, GameplanAssignment activePhaseAssignment) {
        Objects.requireNonNull(view, "view");
        return view.plantedSite().map(zone::equals).orElse(false) ? TriState.TRUE : TriState.FALSE;
    }
}
