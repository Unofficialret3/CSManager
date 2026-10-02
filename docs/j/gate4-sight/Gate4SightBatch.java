import io.github.unofficialret3.cssim.batch.MatchInputs;
import io.github.unofficialret3.cssim.batch.MatchEvidence;
import io.github.unofficialret3.cssim.batch.MatchSession;
import io.github.unofficialret3.cssim.engine.core.DynamicSightObservation;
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

/** Writes read-only dynamic sight aggregates during exact full-match control reexecution. */
public final class Gate4SightBatch {
    /** Static measurement entry point only. */
    private Gate4SightBatch() { }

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
            Aggregate aggregate = null;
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
                    simulator.enableDynamicSightObservations();
                    var context = session.engine().roundContext();
                    session.engine().advanceOneTick();
                    if (aggregate == null || aggregate.map != context.mapIndex()
                            || aggregate.round != context.roundIndex()) {
                        if (aggregate != null) throw new IllegalStateException("Undrained round");
                        aggregate = new Aggregate(context.mapIndex(), context.roundIndex(), context.startTick());
                    }
                    aggregate.accept(simulator.dynamicSightObservation().orElseThrow());
                    if (session.engine().round().isOver()) {
                        writer.write(JsonWriter.write(aggregate.row()));
                        writer.newLine();
                        aggregate = null;
                        count++;
                    }
                }
            }
            if (session.engine().isAborted()) throw new IllegalStateException("Aborted sight capture");
            var signature = new LinkedHashMap<String, Object>();
            signature.put("index", index);
            signature.put("seed", seed);
            signature.put("eventHash", session.engine().state().eventStream().contentHash());
            signature.put("statisticsHash", hash(MatchEvidence.statistics(session)));
            signature.put("replayHash", hash(session.saveReplay()));
            if (aggregate != null) throw new IllegalStateException("Incomplete sight round");
            signature.put("rounds", count);
            System.out.println(JsonWriter.write(signature));
            System.out.flush();
        }
    }

    /** Internal canonical UTF-8 hashing matches the frozen acceptance signature. */
    private static String hash(String text) throws java.security.NoSuchAlgorithmException {
        return java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256")
                .digest(text.getBytes(StandardCharsets.UTF_8)));
    }

    /** Internal per-round accumulator stores counts, never replay frames. */
    static final class Aggregate {
        final int map, round, start;
        long ticks;
        final java.util.TreeMap<Integer, Map<String, Object>> players = new java.util.TreeMap<>();
        final java.util.TreeMap<Integer, Map<String, Object>> smokes = new java.util.TreeMap<>();
        long bombTicks, defusingTicks, defuserSeenTicks;
        Aggregate(int map, int round, int start) { this.map = map; this.round = round; this.start = start; }

        /** Internal counter uses integral player/pair intervals. */
        private static void add(Map<String, Object> row, String key) {
            row.put(key, ((Number) row.getOrDefault(key, 0L)).longValue() + 1L);
        }

        /** Internal consumption requires every completed simulation interval exactly once. */
        void accept(DynamicSightObservation sample) {
            if (sample.tickIndex() != start + ticks) throw new IllegalArgumentException("Sight tick gap");
            ticks++;
            var alive = new java.util.TreeMap<Integer, DynamicSightObservation.Actor>();
            for (var actor : sample.actors()) {
                int id = actor.player().value();
                alive.put(id, actor);
                var row = players.computeIfAbsent(id, ignored -> {
                    var fresh = new LinkedHashMap<String, Object>();
                    fresh.put("player", id); fresh.put("side", actor.side().name());
                    for (String field : List.of("aliveTicks", "RUNNING", "WALKING", "JUST_STOPPED", "STANDING",
                            "exposedTicks", "exposedJustStoppedTicks", "exposedStandingTicks", "directedPairTicks",
                            "actualSightPairTicks", "withoutSmokePairTicks", "smokeOccludedPairTicks",
                            "unknownSmokePairTicks", "bombPhaseAliveTicks", "bombSeenTicks")) fresh.put(field, 0L);
                    return fresh;
                });
                if (!row.get("side").equals(actor.side().name())) throw new IllegalArgumentException("Side drift");
                add(row, "aliveTicks"); add(row, actor.movement().name());
                boolean exposed = sample.pairs().stream().anyMatch(pair -> pair.target().equals(actor.player()) && pair.visible());
                if (exposed) {
                    add(row, "exposedTicks");
                    if (actor.movement().name().equals("JUST_STOPPED")) add(row, "exposedJustStoppedTicks");
                    if (actor.movement().name().equals("STANDING")) add(row, "exposedStandingTicks");
                }
                if (sample.bomb().isPresent()) {
                    add(row, "bombPhaseAliveTicks");
                    if (sample.bomb().get().livingPlayersSeeingBomb().contains(actor.player())) add(row, "bombSeenTicks");
                }
            }
            for (var pair : sample.pairs()) {
                var row = players.get(pair.observer().value());
                if (row == null || !alive.containsKey(pair.target().value())) throw new IllegalArgumentException("Nonliving pair");
                add(row, "directedPairTicks");
                if (pair.visible()) add(row, "actualSightPairTicks");
                if (pair.visibleWithoutSmoke()) add(row, "withoutSmokePairTicks");
                if (pair.visibleWithoutSmoke() && !pair.visible()) add(row, "smokeOccludedPairTicks");
                if (pair.unattributedSmoke()) add(row, "unknownSmokePairTicks");
                for (int id : pair.occludingSmokeThrowIds()) {
                    var smoke = smokes.computeIfAbsent(id, ignored -> {
                        var fresh = new LinkedHashMap<String, Object>();
                        fresh.put("throwId", id); fresh.put("T", 0L); fresh.put("CT", 0L); return fresh;
                    });
                    add(smoke, alive.get(pair.observer().value()).side().name());
                }
            }
            if (sample.bomb().isPresent()) {
                bombTicks++;
                var bomb = sample.bomb().get();
                if (bomb.defuser().isPresent()) {
                    defusingTicks++;
                    if (!bomb.enemyPlayersSeeingDefuser().isEmpty()) defuserSeenTicks++;
                }
            }
        }

        /** Internal export retains opportunity denominators and separate overlapping attribution. */
        Map<String, Object> row() {
            var row = new LinkedHashMap<String, Object>();
            row.put("schemaVersion", 1); row.put("mapIndex", map); row.put("roundIndex", round);
            row.put("startTick", start); row.put("ticks", ticks);
            row.put("players", List.copyOf(players.values())); row.put("smokes", List.copyOf(smokes.values()));
            row.put("bombTicks", bombTicks); row.put("defusingTicks", defusingTicks);
            row.put("defuserSeenTicks", defuserSeenTicks);
            return row;
        }
    }
}
