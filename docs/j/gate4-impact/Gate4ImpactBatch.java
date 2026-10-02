import io.github.unofficialret3.cssim.batch.MatchInputs;
import io.github.unofficialret3.cssim.batch.MatchEvidence;
import io.github.unofficialret3.cssim.batch.MatchSession;
import io.github.unofficialret3.cssim.engine.core.CombatImpactObservation;
import io.github.unofficialret3.cssim.engine.core.TeamId;
import io.github.unofficialret3.cssim.engine.data.JsonWriter;
import io.github.unofficialret3.cssim.engine.map.MapId;
import java.io.BufferedWriter;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPOutputStream;

/** Writes read-only impact observations during exact full-match control reexecution. */
public final class Gate4ImpactBatch {
    /** Static measurement entry point only. */
    private Gate4ImpactBatch() { }

    /**
     * Captures one fresh sidecar per declared control series.
     * @param args output directory, first seed, inclusive first/last series indexes,
     *             pool path, best-of and optional forced BO1 map
     * @throws Exception if content, simulation or output validation fails
     */
    public static void main(String[] args) throws Exception {
        if (args.length < 6 || args.length > 7) {
            throw new IllegalArgumentException("OUT_DIR FIRST_SEED FIRST_INDEX LAST_INDEX POOL BEST_OF [FORCE_MAP]");
        }
        Path directory = Path.of(args[0]);
        long firstSeed = Long.parseLong(args[1]);
        int first = Integer.parseInt(args[2]), last = Integer.parseInt(args[3]);
        int bestOf = Integer.parseInt(args[5]);
        if (first < 1 || last < first || firstSeed > Long.MAX_VALUE - last + 1) {
            throw new IllegalArgumentException("Invalid series range");
        }
        var inputs = MatchInputs.load(args[4], bestOf);
        Map<TeamId, List<MapId>> preferences = Map.of();
        if (args.length == 7) {
            if (bestOf != 1) throw new IllegalArgumentException("Forced map requires BO1");
            var map = new MapId(args[6]);
            if (inputs.setup().mapPool().stream().noneMatch(slot -> slot.map().mapId().equals(map))) {
                throw new IllegalArgumentException("Forced map not in pool");
            }
            preferences = Map.of(inputs.setup().teamA().id(), List.of(map),
                    inputs.setup().teamB().id(), List.of(map));
        }
        for (int index = first; index <= last; index++) {
            long seed = firstSeed + index - 1;
            var session = new MatchSession(inputs, seed, preferences);
            Path output = directory.resolve(String.format(java.util.Locale.ROOT, "series-%04d.jsonl.gz", index));
            long count = 0;
            try (var writer = new BufferedWriter(new OutputStreamWriter(
                    new GZIPOutputStream(Files.newOutputStream(output, StandardOpenOption.CREATE_NEW)),
                    StandardCharsets.UTF_8))) {
                while (!session.engine().isFinished()) {
                    session.advance(0, false);
                    if (session.pending().isPresent()) {
                        session.acceptDefault();
                        continue;
                    }
                    if (!session.hasRound() || session.engine().round().isOver()) continue;
                    var simulator = session.engine().simulator();
                    simulator.enableCombatImpactObservations();
                    var context = session.engine().roundContext();
                    session.engine().advanceOneTick();
                    for (var impact : simulator.combatImpactObservations()) {
                        writer.write(JsonWriter.write(row(context.mapIndex(), context.roundIndex(), impact)));
                        writer.newLine();
                        count++;
                    }
                }
            }
            if (session.engine().isAborted()) throw new IllegalStateException("Aborted impact capture");
            var signature = new LinkedHashMap<String, Object>();
            signature.put("index", index);
            signature.put("seed", seed);
            signature.put("eventHash", session.engine().state().eventStream().contentHash());
            signature.put("statisticsHash", hash(MatchEvidence.statistics(session)));
            signature.put("replayHash", hash(session.saveReplay()));
            signature.put("impacts", count);
            System.out.println(JsonWriter.write(signature));
            System.out.flush();
        }
    }

    /** Internal canonical UTF-8 hashing matches the frozen acceptance signature. */
    private static String hash(String text) throws java.security.NoSuchAlgorithmException {
        return java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256")
                .digest(text.getBytes(StandardCharsets.UTF_8)));
    }

    /** Internal serialization never asks the simulator to recompute an impact. */
    private static Map<String, Object> row(int map, int round, CombatImpactObservation impact) {
        var row = new LinkedHashMap<String, Object>();
        row.put("schemaVersion", 1);
        row.put("mapIndex", map);
        row.put("roundIndex", round);
        row.put("tickIndex", impact.tickIndex());
        row.put("offsetMs", impact.offsetMs());
        row.put("shooter", impact.shooter().value());
        row.put("target", impact.target().value());
        row.put("targetSide", impact.targetSide().name());
        row.put("armorBefore", impact.armor().map(CombatImpactObservation.Armor::before).orElse(null));
        row.put("armorUsed", impact.armor().map(CombatImpactObservation.Armor::used).orElse(null));
        row.put("helmet", impact.armor().map(CombatImpactObservation.Armor::helmet).orElse(null));
        row.put("healthDamage", impact.healthDamage());
        row.put("targetSeesShooter", impact.targetSeesShooter());
        row.put("supportingTeammates", impact.supportingTeammates().stream().map(id -> id.value()).toList());
        return row;
    }
}
