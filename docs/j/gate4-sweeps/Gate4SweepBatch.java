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

/** Runs full-match one-attribute comparisons with exact live/replay reconciliation. */
public final class Gate4SweepBatch {
    /** Command-line entry point only. */
    private Gate4SweepBatch() { }

    /** Package-local targeting is an experiment input, never a simulator policy. */
    enum Scope { TEAM, IGL }

    /** Replaces one declared axis across every map, keeping all other content identical. */
    static MatchInputs vary(MatchInputs inputs, Skill skill, double value, Scope scope) {
        Objects.requireNonNull(inputs);
        Objects.requireNonNull(skill);
        Objects.requireNonNull(scope);
        if (!Double.isFinite(value) || value < 0 || value > 100) {
            throw new IllegalArgumentException("Attribute must be finite and in [0, 100]");
        }
        var setup = inputs.setup();
        var targets = setup.mapPool().get(0).players().stream()
                .filter(p -> setup.teamA().players().contains(p.id()))
                .filter(p -> scope == Scope.TEAM || p.isDesignatedIgl())
                .map(RoundSetup.PlayerSetup::id).toList();
        if (targets.isEmpty()) throw new IllegalArgumentException("No eligible designated team A caller");
        var maps = new ArrayList<RoundSetup>();
        for (var map : setup.mapPool()) {
            var players = map.players().stream().map(p -> targets.contains(p.id())
                    ? new RoundSetup.PlayerSetup(p.id(), p.side(), p.spawn(),
                            skill.replace(p.attributes(), value), p.disposition(), p.isDesignatedIgl())
                    : p).toList();
            maps.add(new RoundSetup(map.map(), map.weapon(), players, map.roleAssignments(),
                    map.aiWeights(), map.gameplanZoneObjectives(), map.tactics()));
        }
        return inputs.withSetup(new FullMatchSetup(setup.teamA(), setup.teamB(), maps, setup.format()));
    }

    /**
     * Executes a fresh declared range and emits a signature only after replay agreement.
     * @param args output directory, first seed, count, pool, best-of, forced map or dash,
     *             attribute, value and scope TEAM or IGL
     * @throws Exception if content, range, output, live simulation or replay verification fails
     */
    public static void main(String[] args) throws Exception {
        if (args.length != 9) throw new IllegalArgumentException(
                "OUT SEED COUNT POOL BEST_OF MAP_OR_DASH SKILL VALUE TEAM_OR_IGL");
        Path output = Path.of(args[0]);
        long seed = Long.parseLong(args[1]);
        int count = Integer.parseInt(args[2]);
        int bestOf = Integer.parseInt(args[4]);
        if (count < 1 || count > 1000 || seed > Long.MAX_VALUE - count + 1) {
            throw new IllegalArgumentException("Invalid seed/count range");
        }
        var skill = Skill.valueOf(args[6]);
        double value = Double.parseDouble(args[7]);
        var scope = Scope.valueOf(args[8]);
        var inputs = vary(MatchInputs.load(args[3], bestOf), skill, value, scope);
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
                "forceMap", args[5], "skill", skill.name(), "value", value, "scope", scope.name(),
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
