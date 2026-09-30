package io.github.unofficialret3.cssim.batch;

import io.github.unofficialret3.cssim.engine.ai.ZoneObjective;
import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.data.JsonWriter;
import io.github.unofficialret3.cssim.engine.map.GridPosition;
import io.github.unofficialret3.cssim.engine.map.MapId;
import java.io.IOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.List;
import java.util.zip.GZIPOutputStream;

/** Streams read-only Gate 4 spatial observations while accepting default match decisions. */
public final class Gate4SpatialCapture {
    /** Utility class; only {@link #capture(MatchSession, Writer)} performs observation. */
    private Gate4SpatialCapture() { }

    /**
     * Writes a fresh gzip sidecar for one active-pool series.
     *
     * @param args output path, seed, optional pool path, best-of and forced BO1 map
     * @throws Exception if inputs, simulation, or output fail
     */
    public static void main(String[] args) throws Exception {
        if (args.length < 2 || args.length > 5) {
            throw new IllegalArgumentException("OUT.jsonl.gz SEED [POOL.json [BEST_OF [FORCE_MAP]]]");
        }
        Path output = Path.of(args[0]);
        long seed = Long.parseLong(args[1]);
        int bestOf = args.length > 3 ? Integer.parseInt(args[3]) : 3;
        var inputs = MatchInputs.load(args.length > 2 ? args[2] : "", bestOf);
        Map<io.github.unofficialret3.cssim.engine.core.TeamId, List<MapId>> preferences = Map.of();
        if (args.length > 4) {
            if (bestOf != 1) throw new IllegalArgumentException("Forced map requires BO1");
            var map = new MapId(args[4]);
            if (inputs.setup().mapPool().stream().noneMatch(slot -> slot.map().mapId().equals(map)))
                throw new IllegalArgumentException("Forced map is not in pool: " + args[4]);
            preferences = Map.of(inputs.setup().teamA().id(), List.of(map),
                    inputs.setup().teamB().id(), List.of(map));
        }
        var session = new MatchSession(inputs, seed, preferences);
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
                var selectedMap = session.inputs().setup().mapPool().get(lastMap).map();
                row.put("mapId", selectedMap.mapId().value());
                row.put("cellSize", selectedMap.cellSize());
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
                row.put("actionZone", snapshot.action().map(action -> action instanceof ZoneObjective zoned
                        ? zoned.zone().value() : null).orElse(null));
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
