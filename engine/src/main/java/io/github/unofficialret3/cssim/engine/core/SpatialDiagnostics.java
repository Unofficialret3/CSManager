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
     * @return a one-line summary of tick/player/side/position/action/destination/facing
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
                + " candidates=" + snapshot.candidates().size();
    }
}
