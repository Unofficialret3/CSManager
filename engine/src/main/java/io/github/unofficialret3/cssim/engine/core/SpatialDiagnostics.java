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
     *         plus the cached spatial review summary, best candidate, route plan and
     *         attention decision when present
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
                + (snapshot.candidates().isEmpty() ? "" : " best=" + describe(snapshot.candidates().get(0)))
                + snapshot.routePlan().map(SpatialDiagnostics::describe).orElse("")
                + snapshot.attention().map(SpatialDiagnostics::describe).orElse("");
    }

    /** Renders one stored attention decision compactly (roadmap §2.1-E). */
    private static String describe(SpatialSnapshot.Attention attention) {
        StringBuilder text = new StringBuilder(" attention=[tick=").append(attention.tick())
                .append(" anchor=").append(attention.anchor()).append(" id=").append(attention.anchorId())
                .append(" decision=").append(attention.decision())
                .append(String.format(java.util.Locale.ROOT, " score=%.3f evidence=%.2f", attention.score(), attention.evidence()))
                .append(" intent=").append(attention.intentSource())
                .append(" ranked=").append(attention.candidateCount());
        for (SpatialSnapshot.ScoreTerm term : attention.terms()) {
            text.append(' ').append(term.label()).append('=')
                    .append(String.format(java.util.Locale.ROOT, "%.2f", term.value()));
        }
        if (!attention.evidenceLabels().isEmpty()) text.append(" because=").append(attention.evidenceLabels());
        if (!attention.knownHazards().isEmpty()) text.append(" knownHazards=").append(attention.knownHazards());
        return text.append(']').toString();
    }

    /** Renders one cached route-policy plan compactly (roadmap §2.1-D). */
    private static String describe(SpatialSnapshot.RoutePlan plan) {
        return " routePlan=[tick=" + plan.tick() + " purpose=" + plan.purpose() + " trigger=" + plan.trigger()
                + " to=" + plan.destination() + " status=" + plan.status() + " kind=" + plan.kind()
                + " reason=" + plan.reason() + " threat=" + plan.threat()
                + " deadline=" + plan.deadlineTicks().map(Object::toString).orElse("none")
                + plan.direct().map(c -> " direct=" + describe(c)).orElse("")
                + plan.riskAware().map(c -> " riskAware=" + describe(c)).orElse("")
                + " queries=" + plan.queries()
                + " nextCorner=" + plan.nextCorner().map(Object::toString).orElse("none") + "]";
    }

    /** Renders one corridor cost breakdown compactly. */
    private static String describe(SpatialSnapshot.RouteCost cost) {
        return String.format(java.util.Locale.ROOT, "%.2fc/%.2fr/%dt", cost.cells(), cost.risk(), cost.travelTicks());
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
