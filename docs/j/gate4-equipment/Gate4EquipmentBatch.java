import io.github.unofficialret3.cssim.batch.MatchInputs;
import io.github.unofficialret3.cssim.batch.MatchSession;
import io.github.unofficialret3.cssim.engine.core.Player;
import io.github.unofficialret3.cssim.engine.core.TeamId;
import io.github.unofficialret3.cssim.engine.data.JsonWriter;
import io.github.unofficialret3.cssim.engine.map.MapId;
import java.io.BufferedWriter;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPOutputStream;

/** Captures immutable end-round physical inventories from independent full-match replays. */
public final class Gate4EquipmentBatch {
    /** No instances of this command-line measurement helper are needed. */
    private Gate4EquipmentBatch() { }

    /**
     * Loads content once and writes one hash-checkable equipment sidecar per fresh series.
     *
     * @param args output directory, first seed, inclusive first/last series indexes,
     *             pool path, best-of, and optional forced BO1 map
     * @throws Exception if content, simulation, or evidence output fails
     */
    public static void main(String[] args) throws Exception {
        if (args.length < 6 || args.length > 7) {
            throw new IllegalArgumentException("OUT_DIR FIRST_SEED FIRST_INDEX LAST_INDEX POOL BEST_OF [FORCE_MAP]");
        }
        Path outputDirectory = Path.of(args[0]);
        long firstSeed = Long.parseLong(args[1]);
        int first = Integer.parseInt(args[2]);
        int last = Integer.parseInt(args[3]);
        int bestOf = Integer.parseInt(args[5]);
        if (first < 1 || last < first) throw new IllegalArgumentException("Invalid series range");
        var inputs = MatchInputs.load(args[4], bestOf);
        Map<TeamId, List<MapId>> preferences = Map.of();
        if (args.length == 7) {
            if (bestOf != 1) throw new IllegalArgumentException("Forced map requires BO1");
            var map = new MapId(args[6]);
            if (inputs.setup().mapPool().stream().noneMatch(slot -> slot.map().mapId().equals(map))) {
                throw new IllegalArgumentException("Forced map is not in pool");
            }
            preferences = Map.of(inputs.setup().teamA().id(), List.of(map),
                                 inputs.setup().teamB().id(), List.of(map));
        }
        for (int index = first; index <= last; index++) {
            long seed = firstSeed + index - 1;
            Path output = outputDirectory.resolve(String.format("series-%04d.jsonl.gz", index));
            var session = new MatchSession(inputs, seed, preferences);
            try (var writer = new BufferedWriter(new OutputStreamWriter(
                    new GZIPOutputStream(Files.newOutputStream(output, StandardOpenOption.CREATE_NEW)),
                    StandardCharsets.UTF_8))) {
                capture(session, writer);
            }
            System.out.println(index + " " + seed + " " + session.engine().state().eventStream().contentHash());
            System.out.flush();
        }
    }

    /** Writes each round's physical gear once, after the final simulation tick.
     * @param session fresh automatic full-match session
     * @param writer output for deterministic JSON lines
     * @throws java.io.IOException if writing fails
     * @throws NullPointerException if an argument is null
     */
    public static void capture(MatchSession session, java.io.Writer writer) throws java.io.IOException {
        java.util.Objects.requireNonNull(session, "session");
        java.util.Objects.requireNonNull(writer, "writer");
        int lastMap = -1, lastRound = -1;
        while (!session.engine().isFinished()) {
            // Opening/closing barriers do not consume a simulation tick. Step the
            // running round directly so its final physical gear is read before
            // MatchSession advances to the next round's buy decisions.
            session.advance(0, false);
            if (session.pending().isPresent()) {
                session.acceptDefault();
                continue;
            }
            if (!session.hasRound() || session.engine().round().isOver()) continue;
            session.engine().advanceOneTick();
            if (!session.engine().round().isOver()) continue;
            var context = session.engine().roundContext();
            if (context.mapIndex() == lastMap && context.roundIndex() == lastRound) continue;
            lastMap = context.mapIndex();
            lastRound = context.roundIndex();
            for (Player player : session.engine().round().players().stream()
                    .sorted(Comparator.comparingInt(p -> p.id().value())).toList()) {
                var gear = player.loadout().orElseThrow(() ->
                        new IllegalStateException("Economic player has no physical loadout"));
                var row = new LinkedHashMap<String, Object>();
                row.put("schemaVersion", 1);
                row.put("mapIndex", lastMap);
                row.put("roundIndex", lastRound);
                row.put("endTick", session.engine().state().tickIndex());
                row.put("player", player.id().value());
                row.put("side", player.side().name());
                row.put("alive", player.alive());
                row.put("primary", gear.primary());
                row.put("secondary", gear.secondary());
                row.put("armor", gear.armor());
                row.put("helmet", gear.helmet());
                row.put("kit", gear.kit());
                row.put("smokes", gear.smokes());
                row.put("flashes", gear.flashes());
                writer.write(JsonWriter.write(row));
                writer.write('\n');
            }
        }
    }
}
