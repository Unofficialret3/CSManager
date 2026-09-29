package io.github.unofficialret3.cssim.batch;

import io.github.unofficialret3.cssim.engine.data.JsonWriter;
import io.github.unofficialret3.cssim.engine.core.TeamId;
import io.github.unofficialret3.cssim.engine.map.MapId;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.stream.IntStream;

/** Reproducible technical cohort; parallelism is exclusively across independent series. */
public final class MatchAcceptance {
    /** Static acceptance entry point only. */
    private MatchAcceptance() { }

    /** Runs serial, one-tick replay and bounded-parallel copies of the same cohort.
     * Arguments: fresh output directory, optional count (default 20), first seed
     * (default 1101100000), optional external pool configuration, best-of
     * (default 3), and forced map for BO1 stratification.
     * @param args command-line arguments
     * @throws Exception if inputs/output are invalid, any comparison fails or a series aborts
     */
    public static void main(String[] args) throws Exception {
        if (args.length < 1 || args.length > 6) throw new IllegalArgumentException("OUT [COUNT [SEED [POOL.json [BEST_OF [FORCE_MAP]]]]]");
        Path out = Path.of(args[0]);
        int count = args.length > 1 ? Integer.parseInt(args[1]) : 20;
        long seed = args.length > 2 ? Long.parseLong(args[2]) : 1_101_100_000L;
        if (count < 1 || count > 1000 || seed > Long.MAX_VALUE - count + 1)
            throw new IllegalArgumentException("Invalid count/seed range");
        if (Files.exists(out)) throw new IllegalArgumentException("Output already exists: " + out);
        int bestOf = args.length > 4 ? Integer.parseInt(args[4]) : 3;
        var inputs = MatchInputs.load(args.length > 3 ? args[3] : MatchInputs.DIAGNOSTIC_POOL, bestOf);
        String forceMap = args.length > 5 ? args[5] : "";
        if (!forceMap.isBlank() && bestOf != 1)
            throw new IllegalArgumentException("Forced map requires BO1");
        Map<TeamId, List<MapId>> preferences = Map.of();
        if (!forceMap.isBlank()) {
            var map = new MapId(forceMap);
            if (inputs.setup().mapPool().stream().noneMatch(slot -> slot.map().mapId().equals(map)))
                throw new IllegalArgumentException("Forced map is not in pool: " + forceMap);
            preferences = Map.of(inputs.setup().teamA().id(), List.of(map),
                    inputs.setup().teamB().id(), List.of(map));
        }
        final Map<TeamId, List<MapId>> forcedPreferences = preferences;
        Files.createDirectories(out);
        Files.writeString(out.resolve("protocol.json"), JsonWriter.write(new TreeMap<>(Map.of(
                "schemaVersion", 1, "count", count, "firstSeed", seed, "bestOf", bestOf,
                "parallelWorkers", 2, "liveTickBudget", 2000, "replayTickBudget", 1,
                "diagnostic", inputs.diagnostic(), "pool", inputs.name(), "forceMap", forceMap))) + "\n");
        var serial = new ArrayList<Map<String, Object>>();
        for (int index = 0; index < count; index++) {
            var session = new MatchSession(inputs, seed + index, forcedPreferences);
            var loadouts = finishWithLoadouts(session, 2000);
            Path directory = out.resolve(String.format(Locale.ROOT, "series-%04d", index + 1));
            MatchExport.write(directory, session);
            MatchEvidence.write(directory, session);
            MatchEvidence.writeLoadouts(directory, loadouts);
            var replay = MatchSession.replay(inputs, session.saveReplay());
            finish(replay, 1);
            var signature = signature(session, seed + index);
            if (!signature.equals(signature(replay, seed + index)))
                throw new IllegalStateException("One-tick replay mismatch at seed " + (seed + index));
            serial.add(signature);
            System.out.println("Serial/replay " + (index + 1) + "/" + count + ": " + signature.get("eventHash"));
        }
        List<Map<String, Object>> parallel;
        try (var pool = new ForkJoinPool(2)) {
            parallel = pool.submit(() -> IntStream.range(0, count).parallel().mapToObj(index -> {
                var session = new MatchSession(inputs, seed + index, forcedPreferences);
                finish(session, 37);
                return signature(session, seed + index);
            }).toList()).get();
        }
        if (!serial.equals(parallel)) throw new IllegalStateException("Serial/parallel signature mismatch");
        Files.writeString(out.resolve("signatures.json"), JsonWriter.write(serial) + "\n");
        Files.writeString(out.resolve("verification.json"), JsonWriter.write(new TreeMap<>(Map.of(
                "serialParallelIdentical", true, "oneTickReplayIdentical", true, "series", count,
                "aborts", serial.stream().filter(s -> Boolean.TRUE.equals(s.get("aborted"))).count()))) + "\n");
        if (serial.stream().anyMatch(s -> Boolean.TRUE.equals(s.get("aborted"))))
            throw new IllegalStateException("Cohort includes safety aborts; evidence retained, acceptance failed");
        System.out.println("All " + count + " serial/parallel/replay signatures match; no aborts.");
    }

    /** A prefix cannot be silently completed by invented decisions. */
    private static void finish(MatchSession session, int budget) {
        while (!session.engine().isFinished()) {
            session.advance(budget, true);
            if (session.atReplayPrefixEnd()) throw new IllegalStateException("Unexpected replay prefix");
        }
    }

    /** Observes both teams' committed gear at each RoundStart without consuming a tick or RNG. */
    static List<MatchEvidence.RoundGear> finishWithLoadouts(MatchSession session, int budget) {
        var snapshots = new ArrayList<MatchEvidence.RoundGear>();
        while (!session.engine().isFinished()) {
            session.advance(budget, false);
            if (session.atReplayPrefixEnd()) throw new IllegalStateException("Unexpected replay prefix");
            if (session.pending().isEmpty()) continue;
            if (session.pending().orElseThrow() instanceof io.github.unofficialret3.cssim.engine.core.RoundStart) {
                var engine = session.engine();
                var context = engine.roundContext();
                var players = new ArrayList<MatchEvidence.PlayerGear>();
                for (var account : engine.economy().accounts()) {
                    var gear = account.loadout();
                    var primary = gear.primary();
                    var category = primary.isBlank() ? "" : session.inputs().weapons().require(primary).category().name();
                    players.add(new MatchEvidence.PlayerGear(account.player().value(), gear.armor(), primary, category));
                }
                snapshots.add(new MatchEvidence.RoundGear(context.mapIndex(), context.roundIndex(), players));
            }
            session.acceptDefault();
        }
        return List.copyOf(snapshots);
    }

    /** Canonical data excludes OS paths, locale, wall time and compressed-file bytes. */
    private static Map<String, Object> signature(MatchSession session, long seed) {
        return new TreeMap<>(Map.of("seed", seed, "eventHash", session.engine().state().eventStream().contentHash(),
                "statisticsHash", hash(MatchEvidence.statistics(session)),
                "replayHash", hash(io.github.unofficialret3.cssim.engine.replay.FullMatchReplay.write(
                        session.engine(), session.inputs().setup(), seed, session.inputs().economy(), session.inputs().veto(),
                        session.inputs().weapons(), session.inputs().roles(), session.inputs().weights())),
                "aborted", session.engine().isAborted(),
                "winner", session.engine().seriesWinner().map(t -> t.value()).orElse(""),
                "mapWinners", session.engine().seriesMapWinners().stream().map(t -> t.value()).toList()));
    }

    /** SHA-256 hashes the exact UTF-8 canonical reducer representation. */
    private static String hash(String text) {
        try {
            return HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256")
                    .digest(text.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        } catch (java.security.NoSuchAlgorithmException impossible) { throw new AssertionError(impossible); }
    }
}
