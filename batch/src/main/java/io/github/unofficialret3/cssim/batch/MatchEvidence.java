package io.github.unofficialret3.cssim.batch;

import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.data.JsonWriter;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.zip.GZIPOutputStream;

/** Opt-in raw full-series evidence for independent analysis, never a replay format. */
public final class MatchEvidence {
    /** Static exporter only. */
    private MatchEvidence() { }

    /** Batch-only post-buy player state; kept separate from the version-1 event stream. */
    record PlayerGear(int player, int armor, String primary, String primaryCategory) { }

    /** Batch-only round snapshot in lifecycle order. */
    record RoundGear(int mapIndex, int roundIndex, List<PlayerGear> players) {
        RoundGear { players = List.copyOf(players); }
    }

    /** Writes observed post-buy gear without changing event or replay identity. */
    static void writeLoadouts(Path directory, List<RoundGear> rounds) throws IOException {
        Files.writeString(directory.resolve("round-loadouts.json"),
                JsonWriter.write(value(Map.of("schemaVersion", 1, "rounds", rounds))) + "\n",
                StandardOpenOption.CREATE_NEW);
    }

    /** Writes every event and separate Java expectations into an existing report directory.
     * @param directory existing series report directory
     * @param session finished owning session
     * @throws IOException if output cannot be created
     * @throws IllegalStateException if the session is unfinished or an unsupported payload is encountered
     */
    public static void write(Path directory, MatchSession session) throws IOException {
        if (!session.engine().isFinished()) throw new IllegalStateException("Evidence requires a finished series");
        var engine = session.engine();
        var header = new LinkedHashMap<String, Object>();
        header.put("schemaVersion", 1);
        header.put("kind", "header");
        header.put("roster", MatchExport.roster(session.inputs().setup()).entrySet().stream()
                .map(e -> Map.of("player", e.getKey().value(), "team", e.getValue().value())).toList());
        var r = session.inputs().rating();
        header.put("rating", Map.of("killWeight", r.killWeight(), "damageWeight", r.damageWeight(),
                "survivalWeight", r.survivalWeight(), "killReference", r.killReference(),
                "damageReference", r.damageReference(), "survivalReference", r.survivalReference()));
        header.put("format", value(session.inputs().setup().format()));
        header.put("eventHash", engine.state().eventStream().contentHash());
        header.put("eventCount", engine.state().eventStream().events().size());
        header.put("aborted", engine.isAborted());
        header.put("winner", engine.seriesWinner().map(TeamId::value).orElse(""));
        header.put("mapWinners", value(engine.seriesMapWinners()));
        header.put("seriesScore", value(engine.seriesScore()));
        header.put("balances", engine.economy().accounts().stream()
                .map(a -> Map.of("player", a.player().value(), "balance", a.money())).toList());
        try (var writer = new BufferedWriter(new OutputStreamWriter(new GZIPOutputStream(
                Files.newOutputStream(directory.resolve("events.jsonl.gz"), StandardOpenOption.CREATE_NEW)), StandardCharsets.UTF_8))) {
            writer.write(JsonWriter.write(value(header))); writer.write('\n');
            for (Event event : engine.state().eventStream().events()) {
                writer.write(JsonWriter.write(Map.of("type", event.getClass().getSimpleName(),
                        "data", value(event), "canonical", event.toString())));
                writer.write('\n');
            }
        }
        Files.writeString(directory.resolve("java-statistics.json"), statistics(session) + "\n", StandardOpenOption.CREATE_NEW);
    }

    /** Encodes Java reductions independently from raw event export for comparison.
     * @param session owning session
     * @return canonical JSON containing every reducer field
     */
    public static String statistics(MatchSession session) {
        var events = session.engine().state().eventStream().events();
        var rounds = MatchStatistics.reduceRounds(events, MatchExport.roster(session.inputs().setup()));
        return JsonWriter.write(value(Map.of("rounds", rounds, "players", rounds.isEmpty() ? List.of()
                : MatchStatistics.aggregate(rounds, Optional.of(session.inputs().rating())),
                "economy", MatchStatistics.reduceEconomy(events))));
    }

    /** Records are reflected as data, with sorted object keys and original list/event order. */
    private static Object value(Object input) {
        if (input == null || input instanceof String || input instanceof Number || input instanceof Boolean) return input;
        if (input instanceof Enum<?> e) return e.name();
        if (input instanceof Optional<?> o) return o.map(MatchEvidence::value).orElse(null);
        if (input instanceof OptionalInt o) return o.isPresent() ? o.getAsInt() : null;
        if (input instanceof Collection<?> c) return c.stream().map(MatchEvidence::value).toList();
        if (input instanceof Map<?, ?> m) {
            var result = new TreeMap<String, Object>();
            m.forEach((k, v) -> result.put(k instanceof TeamId t ? t.value() : k.toString(), value(v)));
            return result;
        }
        if (input.getClass().isRecord()) {
            var result = new TreeMap<String, Object>();
            try {
                for (var component : input.getClass().getRecordComponents())
                    result.put(component.getName(), value(component.getAccessor().invoke(input)));
            } catch (ReflectiveOperationException error) { throw new IllegalStateException("Cannot export record", error); }
            return result;
        }
        throw new IllegalStateException("Unsupported evidence payload: " + input.getClass());
    }
}
