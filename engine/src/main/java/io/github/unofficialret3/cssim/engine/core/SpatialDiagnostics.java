package io.github.unofficialret3.cssim.engine.core;

/**
 * Renders a {@link SpatialSnapshot} as a single readable line for batch text output and
 * a viewer overlay (roadmap 2.1 §A). Purely a presentation of already-computed,
 * immutable diagnostic state: never rescoring, consuming RNG or mutating anything.
 */
public final class SpatialDiagnostics {
    private SpatialDiagnostics() { }

    /** Formats one snapshot as a single readable diagnostic line.
     * @param snapshot the snapshot to render
     * @return a one-line summary of tick/player/side/position/action/destination/facing,
     *         plus the cached spatial review summary and best candidate when present
     * @throws NullPointerException if {@code snapshot} is null
     */
    public static String text(SpatialSnapshot snapshot) {
        java.util.Objects.requireNonNull(snapshot, "snapshot");
        return "tick=" + snapshot.tick()
                + " player=" + snapshot.player().value()
                + " side=" + snapshot.side()
                + " alive=" + snapshot.alive()
                + " position=" + snapshot.position()
                + " action=" + snapshot.action().map(Object::toString).orElse("none")
                + " destination=" + snapshot.destination().map(Object::toString).orElse("none")
                + " remainingWaypoints=" + snapshot.remainingWaypointCount()
                + " route=" + snapshot.route()
                + " facingDegrees=" + snapshot.facingDegrees()
                + " attentionZone=" + snapshot.attentionZone().map(Object::toString).orElse("none")
                + " attentionAnchor=" + snapshot.attentionAnchor().map(Object::toString).orElse("none")
                + " candidates=" + snapshot.candidates().size()
                + snapshot.review().map(r -> " review=[tick=" + r.tick() + " key=" + r.key()
                        + " selected=" + r.selected().map(Object::toString).orElse("none")
                        + " decision=" + r.decision() + " routeQueries=" + r.routeQueries()
                        + " refused=" + r.refusedRouteQueries() + " inspected=" + r.inspectedEntries()
                        + " scored=" + r.candidateCount() + " threat=" + r.threat()
                        + (r.fallbackReason().isBlank() ? "" : " fallback=" + r.fallbackReason())
                        + (r.objectiveOverride().isBlank() ? "" : " override=" + r.objectiveOverride()) + "]")
                        .orElse("")
                + (snapshot.candidates().isEmpty() ? "" : " best=" + describe(snapshot.candidates().get(0)));
    }

    /** Renders one candidate's cell, total and terms compactly. */
    private static String describe(SpatialSnapshot.Candidate candidate) {
        StringBuilder text = new StringBuilder(candidate.position().toString()).append(" score=")
                .append(String.format(java.util.Locale.ROOT, "%.3f", candidate.score()));
        for (SpatialSnapshot.ScoreTerm term : candidate.terms()) {
            text.append(' ').append(term.label()).append('=')
                    .append(String.format(java.util.Locale.ROOT, "%.2f", term.value()));
        }
        if (!candidate.label().isBlank()) text.append(" label=").append(candidate.label());
        return text.toString();
    }
}
