package io.github.unofficialret3.cssim.batch;

import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.data.JsonWriter;
import io.github.unofficialret3.cssim.engine.map.GridPosition;
import java.io.IOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.GZIPOutputStream;

/** Streams read-only Gate 4 spatial observations while accepting default match decisions. */
public final class Gate4SpatialCapture {
    /** Utility class; only {@link #capture(MatchSession, Writer)} performs observation. */
    private Gate4SpatialCapture() { }

    /**
     * Writes a fresh gzip sidecar for one active-pool series.
     *
     * @param args output path, seed, and optional pool path (blank selects active pool)
     * @throws Exception if inputs, simulation, or output fail
     */
    public static void main(String[] args) throws Exception {
        if (args.length < 2 || args.length > 3) {
            throw new IllegalArgumentException("OUT.jsonl.gz SEED [POOL.json]");
        }
        Path output = Path.of(args[0]);
        long seed = Long.parseLong(args[1]);
        var inputs = MatchInputs.load(args.length == 3 ? args[2] : "", 3);
        var session = new MatchSession(inputs, seed);
        try (var writer = new java.io.BufferedWriter(new java.io.OutputStreamWriter(
                new GZIPOutputStream(Files.newOutputStream(output,
                        java.nio.file.StandardOpenOption.CREATE_NEW)), StandardCharsets.UTF_8))) {
            capture(session, writer);
        }
        System.out.println(session.engine().state().eventStream().contentHash());
    }

    /**
     * Runs one automatic series at one-tick consumer pacing and writes versioned
     * JSON lines from already-decided spatial state. It never searches routes,
     * scores actions or consumes RNG; the caller owns and closes the writer.
     *
     * @param session fresh match session
     * @param writer sidecar destination
     * @throws IOException if the sidecar cannot be written
     * @throws NullPointerException if an argument is null
     */
    public static void capture(MatchSession session, Writer writer) throws IOException {
        java.util.Objects.requireNonNull(session, "session");
        java.util.Objects.requireNonNull(writer, "writer");
        int lastMap = -1, lastRound = -1, lastTick = -1;
        while (!session.engine().isFinished()) {
            session.advance(1, false);
            if (session.pending().isPresent()) session.acceptDefault();
            if (!session.hasRound() || session.engine().round().isOver()) continue;
            var context = session.engine().roundContext();
            int tick = session.engine().state().tickIndex();
            if (context.mapIndex() != lastMap || context.roundIndex() != lastRound) {
                lastMap = context.mapIndex();
                lastRound = context.roundIndex();
                lastTick = -1;
                var pressure = session.engine().round().pressureContext();
                var row = new LinkedHashMap<String, Object>();
                row.put("schemaVersion", 1);
                row.put("kind", "round");
                row.put("mapIndex", lastMap);
                row.put("roundIndex", lastRound);
                row.put("startTick", context.startTick());
                row.put("tScore", pressure.tScore());
                row.put("ctScore", pressure.ctScore());
                row.put("tStageWins", pressure.tStageWins());
                row.put("ctStageWins", pressure.ctStageWins());
                row.put("winTarget", pressure.winTarget());
                row.put("overtime", pressure.overtime());
                row.put("importance", pressure.importance());
                var mapId = session.engine().seriesMapOrder().get(lastMap);
                row.put("mapId", mapId.value());
                row.put("cellSize", session.inputs().setup().mapPool().stream()
                        .filter(template -> template.map().mapId().equals(mapId))
                        .findFirst().orElseThrow().map().cellSize());
                write(writer, row);
            }
            if (tick == lastTick) continue;
            lastTick = tick;
            var bomb = session.engine().round().bomb().state();
            GridPosition bombCell = switch (bomb) {
                case Planted planted -> planted.position();
                case Defusing defusing -> defusing.position();
                default -> null;
            };
            for (var snapshot : session.engine().spatialSnapshots()) {
                var row = new LinkedHashMap<String, Object>();
                row.put("schemaVersion", 1);
                row.put("kind", "player");
                row.put("mapIndex", lastMap);
                row.put("roundIndex", lastRound);
                row.put("tick", tick);
                row.put("player", snapshot.player().value());
                row.put("side", snapshot.side().name());
                row.put("alive", snapshot.alive());
                row.put("x", snapshot.position().x());
                row.put("y", snapshot.position().y());
                row.put("facingDegrees", snapshot.facingDegrees());
                row.put("action", snapshot.action().map(action -> action.getClass().getSimpleName()).orElse(""));
                row.put("destinationX", snapshot.destination().map(GridPosition::x).orElse(null));
                row.put("destinationY", snapshot.destination().map(GridPosition::y).orElse(null));
                row.put("remainingWaypoints", snapshot.remainingWaypointCount());
                row.put("bombX", bombCell == null ? null : bombCell.x());
                row.put("bombY", bombCell == null ? null : bombCell.y());
                var plan = snapshot.routePlan();
                row.put("routePlanTick", plan.map(SpatialSnapshot.RoutePlan::tick).orElse(null));
                row.put("routeQueries", plan.map(SpatialSnapshot.RoutePlan::queries).orElse(0));
                row.put("routeKind", plan.map(SpatialSnapshot.RoutePlan::kind).orElse(""));
                row.put("directCells", plan.flatMap(SpatialSnapshot.RoutePlan::direct)
                        .map(SpatialSnapshot.RouteCost::cells).orElse(null));
                row.put("riskAwareCells", plan.flatMap(SpatialSnapshot.RoutePlan::riskAware)
                        .map(SpatialSnapshot.RouteCost::cells).orElse(null));
                write(writer, row);
            }
        }
    }

    /** Internal line serializer keeps the sidecar deterministic and streaming. */
    private static void write(Writer writer, Map<String, Object> row) throws IOException {
        writer.write(JsonWriter.write(row));
        writer.write('\n');
    }
}
