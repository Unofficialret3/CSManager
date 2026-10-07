package io.github.unofficialret3.cssim.batch;

import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.data.JsonWriter;
import io.github.unofficialret3.cssim.engine.map.MapId;
import java.io.BufferedWriter;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPOutputStream;

/** Observes two predeclared rounds without changing any complete-series decision. */
public final class Gate4StyleTrace {
    /** Command-line helper only; no mutable simulator state is shared. */
    private Gate4StyleTrace() { }

    /** Runs a complete style series and samples its first two rounds at one-second intervals.
     * @param args output gzip sidecar, seed, pool, best-of, map or dash, and style
     * @throws Exception if input, output, simulation, or canonical evidence fails
     */
    public static void main(String[] args) throws Exception {
        if (args.length != 6) throw new IllegalArgumentException("OUT SEED POOL BEST_OF MAP STYLE");
        long seed = Long.parseLong(args[1]);
        var inputs = Gate4StyleInputs.vary(MatchInputs.load(args[2], Integer.parseInt(args[3])), args[5]);
        Map<TeamId, List<MapId>> preferences = Map.of();
        if (!args[4].equals("-")) {
            if (Integer.parseInt(args[3]) != 1) throw new IllegalArgumentException("Forced map requires BO1");
            var map = new MapId(args[4]);
            if (inputs.setup().mapPool().stream().noneMatch(slot -> slot.map().mapId().equals(map)))
                throw new IllegalArgumentException("Forced map absent from pool");
            preferences = Map.of(inputs.setup().teamA().id(), List.of(map), inputs.setup().teamB().id(), List.of(map));
        }
        var session = new MatchSession(inputs, seed, preferences);
        var seen = new ArrayList<String>();
        String lastSample = "";
        try (var writer = new BufferedWriter(new OutputStreamWriter(new GZIPOutputStream(
                Files.newOutputStream(Path.of(args[0]), StandardOpenOption.CREATE_NEW)), StandardCharsets.UTF_8))) {
            while (!session.engine().isFinished()) {
                session.advance(1, true);
                if (!session.hasRound() || session.engine().round().isOver()) continue;
                var context = session.engine().roundContext();
                String key = context.mapIndex() + ":" + context.roundIndex();
                if (!seen.contains(key)) seen.add(key);
                if (seen.indexOf(key) >= 2) continue;
                var mapId = inputs.setup().mapPool().get(context.mapIndex()).map().mapId();
                var template = inputs.setup().mapPool().stream().filter(m -> m.map().mapId().equals(mapId)).findFirst().orElseThrow();
                var snapshots = session.engine().spatialSnapshots();
                if (seen.get(seen.size()-1).equals(key) && !key.equals(lastSample.split("/")[0])) {
                    var round = new LinkedHashMap<String, Object>();
                    round.put("kind", "round"); round.put("mapIndex", context.mapIndex());
                    round.put("roundIndex", context.roundIndex()); round.put("startTick", context.startTick());
                    round.put("map", mapId.value()); round.put("cellSize", template.map().cellSize());
                    round.put("sides", Map.of("T", context.sides().terrorists().value(), "CT", context.sides().counterTerrorists().value()));
                    round.put("bindings", Map.of("T", snapshots.stream().filter(s -> s.side()==Side.T).map(s -> s.player().value()).toList(),
                                                 "CT", snapshots.stream().filter(s -> s.side()==Side.CT).map(s -> s.player().value()).toList()));
                    round.put("graphs", template.tactics().plans().stream().map(plan -> {
                        var graph = new LinkedHashMap<String, Object>();
                        graph.put("id", plan.id()); graph.put("side", plan.side().name()); graph.put("startPhase", plan.startPhaseId());
                        graph.put("phases", plan.phases().stream().map(phase -> Map.of("id", phase.id(), "slots",
                            phase.definition().slots().stream().map(slot -> Map.of("role", slot.role(),
                                "zone", slot.zoneObjective().value(), "utility", slot.utilityObjective().toString())).toList())).toList());
                        return graph;
                    }).toList());
                    write(writer, round);
                    lastSample = key + "/-1";
                }
                int tick = session.engine().state().tickIndex();
                if ((tick-context.startTick())%10 != 0 || lastSample.equals(key + "/" + tick)) continue;
                var players = new ArrayList<Map<String, Object>>();
                for (var snapshot : snapshots) {
                    var player = new LinkedHashMap<String, Object>();
                    player.put("player", snapshot.player().value()); player.put("side", snapshot.side().name());
                    player.put("alive", snapshot.alive()); player.put("x", snapshot.position().x()); player.put("y", snapshot.position().y());
                    player.put("facingDegrees", snapshot.facingDegrees());
                    player.put("action", snapshot.action().map(a -> a.getClass().getSimpleName()).orElse(""));
                    player.put("destinationX", snapshot.destination().map(p -> p.x()).orElse(null));
                    player.put("destinationY", snapshot.destination().map(p -> p.y()).orElse(null));
                    players.add(player);
                }
                write(writer, Map.of("kind", "sample", "mapIndex", context.mapIndex(),
                    "roundIndex", context.roundIndex(), "tick", tick, "players", players));
                lastSample = key + "/" + tick;
            }
            if (session.engine().isAborted()) throw new IllegalStateException("Observed series aborted");
            var signature = Map.of("seed", seed, "eventHash", session.engine().state().eventStream().contentHash(),
                "statisticsHash", hash(MatchEvidence.statistics(session)), "replayHash", hash(session.saveReplay()), "aborted", false);
            write(writer, Map.of("kind", "signature", "signature", signature));
        }
    }

    /** Internal serialization observes immutable data only. */
    private static void write(BufferedWriter writer, Map<String, Object> row) throws Exception {
        writer.write(JsonWriter.write(row)); writer.write('\n');
    }

    /** Internal UTF-8 canonical hashing matches the unchanged producer. */
    private static String hash(String value) throws Exception {
        return HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256")
            .digest(value.getBytes(StandardCharsets.UTF_8)));
    }
}
