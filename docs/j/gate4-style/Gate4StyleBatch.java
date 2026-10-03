package io.github.unofficialret3.cssim.batch;

import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.data.JsonWriter;
import io.github.unofficialret3.cssim.engine.map.MapId;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/** Runs full-match declared style comparisons with exact live/replay reconciliation. */
public final class Gate4StyleBatch {
    /** Command-line entry point only. */
    private Gate4StyleBatch() { }

    /**
     * Executes a fresh declared range and emits a signature only after replay agreement.
     * @param args output directory, first seed, count, pool, best-of, forced map or dash,
     *             declared style input
     * @throws Exception if content, range, output, live simulation or replay verification fails
     */
    public static void main(String[] args) throws Exception {
        if (args.length != 7) throw new IllegalArgumentException(
                "OUT SEED COUNT POOL BEST_OF MAP_OR_DASH STYLE");
        Path output = Path.of(args[0]);
        long seed = Long.parseLong(args[1]);
        int count = Integer.parseInt(args[2]);
        int bestOf = Integer.parseInt(args[4]);
        if (count < 1 || count > 1000 || seed > Long.MAX_VALUE - count + 1) {
            throw new IllegalArgumentException("Invalid seed/count range");
        }
        var inputs = Gate4StyleInputs.vary(MatchInputs.load(args[3], bestOf), args[6]);
        Map<TeamId, List<MapId>> preferences = Map.of();
        if (!args[5].equals("-")) {
            if (bestOf != 1) throw new IllegalArgumentException("Forced map requires BO1");
            var map = new MapId(args[5]);
            if (inputs.setup().mapPool().stream().noneMatch(slot -> slot.map().mapId().equals(map))) {
                throw new IllegalArgumentException("Forced map absent from pool");
            }
            preferences = Map.of(inputs.setup().teamA().id(), List.of(map),
                    inputs.setup().teamB().id(), List.of(map));
        }
        Files.createDirectory(output);
        Files.writeString(output.resolve("protocol.json"), JsonWriter.write(Map.of(
                "schemaVersion", 1, "firstSeed", seed, "count", count, "bestOf", bestOf,
                "forceMap", args[5], "style", args[6],
                "pool", args[3])) + "\n", StandardOpenOption.CREATE_NEW);
        for (int index = 0; index < count; index++) {
            var session = new MatchSession(inputs, seed + index, preferences);
            var loadouts = MatchAcceptance.finishWithLoadouts(session, 2000);
            if (session.engine().isAborted()) throw new IllegalStateException("Sweep series aborted");
            var expected = signature(session, seed + index);
            var replay = MatchSession.replay(inputs, session.saveReplay());
            while (!replay.engine().isFinished()) {
                replay.advance(37, true);
                if (replay.atReplayPrefixEnd()) throw new IllegalStateException("Unexpected replay prefix");
            }
            if (!expected.equals(signature(replay, seed + index))) {
                throw new IllegalStateException("Live/replay evidence mismatch at seed " + (seed + index));
            }
            Path directory = output.resolve(String.format(Locale.ROOT, "series-%04d", index + 1));
            MatchExport.write(directory, session);
            MatchEvidence.write(directory, session);
            MatchEvidence.writeLoadouts(directory, loadouts);
            Files.writeString(directory.resolve("signature.json"), JsonWriter.write(expected) + "\n",
                    StandardOpenOption.CREATE_NEW);
            System.out.println(JsonWriter.write(expected));
            System.out.flush();
        }
    }

    /** Internal evidence identity excludes pacing and filesystem paths. */
    private static Map<String, Object> signature(MatchSession session, long seed) throws Exception {
        return Map.of("seed", seed, "eventHash", session.engine().state().eventStream().contentHash(),
                "statisticsHash", hash(MatchEvidence.statistics(session)),
                "replayHash", hash(io.github.unofficialret3.cssim.engine.replay.FullMatchReplay.write(
                        session.engine(), session.inputs().setup(), seed, session.inputs().economy(),
                        session.inputs().veto(), session.inputs().weapons(), session.inputs().roles(),
                        session.inputs().weights())), "aborted", session.engine().isAborted());
    }

    /** Internal hashing matches the existing canonical UTF-8 control signature. */
    private static String hash(String text) throws Exception {
        return HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256")
                .digest(text.getBytes(StandardCharsets.UTF_8)));
    }
}
