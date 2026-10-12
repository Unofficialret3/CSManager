package io.github.unofficialret3.cssim.batch;

import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.data.*;
import io.github.unofficialret3.cssim.engine.map.MapId;
import io.github.unofficialret3.cssim.engine.replay.*;
import org.junit.jupiter.api.Test;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

/** Package-private characterization belongs to batch, which owns series consumers. */
class MapKnowledgeCompatibilityTest {
    private static final String BASE = "ebb27201577dbc2843ac9fb423390fb155751b63";
    private static final String POOL = "data/match-pools/active-v1.json";

    /** Expected bytes are read-only; generation is available only through the explicit main. */
    @Test void legacyFixturesReproduceBaseline() throws Exception {
        Map<?, ?> root;
        try (var stream = getClass().getResourceAsStream("/map-knowledge-v1/legacy.json")) {
            root = (Map<?, ?>) JsonParser.parse(new String(Objects.requireNonNull(stream).readAllBytes(), StandardCharsets.UTF_8));
        }
        assertEquals(BASE, root.get("baselineCommit"));
        for (Object value : (List<?>) root.get("series")) {
            var expected = (Map<?, ?>) value;
            var inputs = MatchInputs.load("", ((Number) expected.get("bestOf")).intValue());
            var actual = captureSeries(inputs, Long.parseLong((String) expected.get("seed")), (String) expected.get("forceMap"));
            assertEquals(JsonWriter.write(expected), JsonWriter.write(actual), "live fixture " + expected.get("forceMap"));
            var prefix = MatchSession.replay(inputs, (String) expected.get("prefixReplayJson"));
            prefix.advance(2000, true);
            assertTrue(prefix.atReplayPrefixEnd());
            assertEquals(expected.get("prefixEventHash"), prefix.engine().state().eventStream().contentHash());
            prefix.resumePrefix(); finish(prefix);
            assertEquals(expected.get("eventHash"), prefix.engine().state().eventStream().contentHash());
            var replay = MatchSession.replay(inputs, (String) expected.get("replayJson"));
            finish(replay);
            assertEquals(expected.get("eventHash"), replay.engine().state().eventStream().contentHash());
            assertEquals(expected.get("replayJson"), replayJson(replay, Long.parseLong((String) expected.get("seed"))));
            if (expected.get("forceMap").equals("Map1")) {
                assertEquals("6ac22889f13bd87e3f92de8bb4a5e007f7d72348ef8c307b19f06f65183ed4ec", expected.get("eventHash"));
                assertEquals("484000d3d3e49330dc30a09d76348ba626b9d05821b78007bdd877e09e4b408a", expected.get("replayHash"));
            }
        }
        var inputs = MatchInputs.load("", 1);
        var expected = (Map<?, ?>) root.get("round");
        assertEquals(JsonWriter.write(expected), JsonWriter.write(captureRound(inputs)));
        var loaded = ReplayLoader.load((String) expected.get("replayJson"), inputs.setup().mapPool().getFirst().map(), inputs.weapons(), inputs.roles(), inputs.weights());
        var replay = roundEngine(loaded.roundSetup(), loaded.seed(), loaded.journal());
        assertEquals(expected.get("eventHash"), replay.state().eventStream().contentHash());
        assertEquals(expected.get("replayJson"), ReplayWriter.write(loaded.roundSetup(), loaded.seed(), replay.journal(), inputs.roles().revision(), inputs.weights().revision(), inputs.weapons().revision()));
    }

    /** Saved series prefixes own their knowledge even when current templates change. */
    @Test void prefixRestartKeepsRecordedKnowledge() throws Exception {
        var base = MatchInputs.load("", 1);
        var pool = new ArrayList<RoundSetup>();
        for (int index = 0; index < 7; index++) {
            var round = base.setup().mapPool().get(index);
            final int mapIndex = index;
            pool.add(round.withMapKnowledge(new MapKnowledge(round.map().mapId(), round.players().stream()
                    .map(p -> new MapKnowledge.Entry(p.id(), mapIndex % 2 == 1 ? 50 : p.id().value() == 1 ? 0 : p.id().equals(round.players().getLast().id()) ? 100 : mapIndex + p.id().value() + .125)).toList())));
        }
        assertEquals(0, pool.getFirst().mapKnowledge().value(new PlayerId(1)));
        assertEquals(100, pool.getFirst().mapKnowledge().value(pool.getFirst().players().getLast().id()));
        var setup = new FullMatchSetup(base.setup().teamA(), base.setup().teamB(), pool, base.setup().format());
        var frozen = base.withSetup(setup);
        var changedPool = pool.stream().map(round -> round.withMapKnowledge(new MapKnowledge(round.map().mapId(),
                round.players().stream().map(p -> new MapKnowledge.Entry(p.id(), 100)).toList()))).toList();
        var current = base.withSetup(new FullMatchSetup(setup.teamA(), setup.teamB(), changedPool, setup.format()));
        var live = new MatchSession(frozen, 4240011000L);
        live.advance(0, false);
        while (!(live.pending().orElseThrow() instanceof BuyStart)) { live.acceptDefault(); live.advance(0, false); }
        String prefixJson = live.saveReplay();
        String prefixHash = live.engine().state().eventStream().contentHash();
        finish(live);
        String terminalJson = live.saveReplay();
        var repeated = new MatchSession(frozen, 4240011000L);
        finish(repeated);
        assertEquals(live.engine().state().eventStream().contentHash(), repeated.engine().state().eventStream().contentHash(),
                "identical nonneutral snapshots and seeds must reproduce the complete event stream");
        assertEquals(terminalJson, repeated.saveReplay());
        var repeatedPlayback = MatchSession.replay(current, repeated.saveReplay());
        finish(repeatedPlayback);
        assertEquals(live.engine().state().eventStream().contentHash(), repeatedPlayback.engine().state().eventStream().contentHash());
        assertEquals(terminalJson, replayJson(repeatedPlayback, 4240011000L));
        System.out.println("nonneutral full-series seed=4240011000 eventHash=" + live.engine().state().eventStream().contentHash()
                + " replayHash=" + hash(terminalJson) + " repeated/live/playback equal");
        var root = (Map<?, ?>) JsonParser.parse(terminalJson);
        assertEquals(3.0, root.get("schemaVersion"));
        assertEquals(3.0, ((Map<?, ?>) root.get("setup")).get("schemaVersion"));
        assertNotEquals(hash(FullMatchManifest.write(base.setup())), hash(FullMatchManifest.write(setup)));
        var replay = MatchSession.replay(current, terminalJson); finish(replay);
        assertEquals(pool.stream().map(RoundSetup::mapKnowledge).toList(), replay.inputs().setup().mapPool().stream().map(RoundSetup::mapKnowledge).toList());
        assertEquals(live.engine().state().eventStream().contentHash(), replay.engine().state().eventStream().contentHash());
        assertEquals(terminalJson, replayJson(replay, 4240011000L));
        var prefix = MatchSession.replay(current, prefixJson);
        prefix.advance(2000, true); assertTrue(prefix.atReplayPrefixEnd());
        assertEquals(prefixHash, prefix.engine().state().eventStream().contentHash());
        assertEquals(setup, prefix.inputs().setup());
        prefix.reset(); prefix.advance(2000, true); assertTrue(prefix.atReplayPrefixEnd());
        assertEquals(prefixHash, prefix.engine().state().eventStream().contentHash());
        prefix.resumePrefix(); finish(prefix);
        assertEquals(live.engine().state().eventStream().contentHash(), prefix.engine().state().eventStream().contentHash());
        assertEquals(terminalJson, prefix.saveReplay());
        var legacy = new MatchSession(base, 4240011000L); legacy.advance(0, false);
        String legacyJson = legacy.saveReplay();
        assertEquals(base.setup(), MatchSession.replay(current, legacyJson).inputs().setup());
        for (String invalid : List.of(
                terminalJson.replaceFirst("\"schemaVersion\":3", "\"schemaVersion\":2"),
                legacyJson.replaceFirst("\"schemaVersion\":2", "\"schemaVersion\":3"),
                legacyJson.replaceFirst("\"schemaVersion\":2", "\"schemaVersion\":1"))) {
            assertNotEquals(terminalJson, invalid);
            assertThrows(IllegalArgumentException.class, () -> MatchSession.replay(current, invalid));
        }
        var attributes = pool.stream().map(round -> {
            var players = new ArrayList<>(round.players()); var p = players.getFirst(); var a = p.attributes();
            players.set(0, new RoundSetup.PlayerSetup(p.id(), p.side(), p.spawn(),
                    new Attributes(a.aim() + .125, a.rifling(), a.awping(), a.reaction(), a.gameSense(), a.consistency(), a.communication(), a.discipline(), a.leadership(), a.composure()), p.disposition(), p.isDesignatedIgl()));
            return new RoundSetup(round.map(), round.weapon(), players, round.roleAssignments(), round.aiWeights(), round.gameplanZoneObjectives(), round.tactics(), round.mapKnowledge());
        }).toList();
        var changedAttributes = base.withSetup(new FullMatchSetup(setup.teamA(), setup.teamB(), attributes, setup.format()));
        assertThrows(IllegalArgumentException.class, () -> MatchSession.replay(changedAttributes, terminalJson));
        assertThrows(IllegalArgumentException.class, () -> MatchSession.replay(changedAttributes, legacyJson));
    }

    /** Explicit offline capture only; refuses replacement of retained expected files.
     * @param args fresh fixture output path
     * @throws Exception if capture, simulation, hashing or output fails
     */
    public static void main(String[] args) throws Exception {
        if (args.length != 1) throw new IllegalArgumentException("Fresh fixture path required");
        var root = object("schemaVersion", 1, "baselineCommit", BASE, "poolSelector", POOL);
        var fixtures = new ArrayList<Object>();
        var bo1 = MatchInputs.load(POOL, 1);
        for (int index = 0; index < 7; index++) {
            var fixture = captureSeries(bo1, 4240011000L + index, "Map" + (index + 1));
            fixtures.add(fixture); System.out.println(fixture.get("forceMap") + " " + fixture.get("eventHash"));
        }
        fixtures.add(captureSeries(MatchInputs.load(POOL, 3), 4240000000L, ""));
        root.put("series", fixtures); root.put("round", captureRound(bo1));
        var pins = new LinkedHashMap<String, Object>();
        for (String directory : List.of("engine/src/main", "batch/src/main", "manager/src/main", "data")) {
            try (var paths = Files.walk(Path.of(directory))) {
                for (var file : paths.filter(Files::isRegularFile).sorted().toList()) pins.put(file.toString(), hash(Files.readAllBytes(file)));
            }
        }
        root.put("sourceContentPins", pins);
        var target = Path.of(args[0]); Files.createDirectories(target.getParent());
        Files.writeString(target, JsonWriter.write(root) + "\n", StandardOpenOption.CREATE_NEW);
    }

    /** Captures existing live driving rules without assertions or expected-output writes. */
    private static Map<String, Object> captureSeries(MatchInputs inputs, long seed, String forceMap) throws Exception {
        Map<TeamId, List<MapId>> preferences = forceMap.isEmpty() ? Map.of() : Map.of(inputs.setup().teamA().id(), List.of(new MapId(forceMap)), inputs.setup().teamB().id(), List.of(new MapId(forceMap)));
        var session = new MatchSession(inputs, seed, preferences);
        session.advance(0, false);
        while (!(session.pending().orElseThrow() instanceof BuyStart)) { session.acceptDefault(); session.advance(0, false); }
        String prefix = session.saveReplay();
        String prefixHash = session.engine().state().eventStream().contentHash();
        finish(session);
        if (session.engine().isAborted()) throw new IllegalStateException("Baseline aborted");
        String manifest = FullMatchManifest.write(inputs.setup()), replay = session.saveReplay();
        return object("bestOf", inputs.setup().format().bestOf(), "seed", Long.toString(seed), "forceMap", forceMap,
                "contentHashes", inputs.setup().mapPool().stream().map(RoundContent::hash).toList(),
                "frozenRoundJson", inputs.setup().mapPool().stream().map(round -> ReplayWriter.write(round, seed, List.of(), inputs.roles().revision(), inputs.weights().revision(), inputs.weapons().revision())).toList(),
                "manifestJson", manifest, "manifestHash", hash(manifest), "prefixReplayJson", prefix,
                "prefixReplayHash", hash(prefix), "prefixEventHash", prefixHash,
                "replayJson", replay, "replayHash", hash(replay), "eventHash", session.engine().state().eventStream().contentHash(),
                "statisticsHash", hash(MatchEvidence.statistics(session)));
    }

    /** A bounded series must finish without fabricating decisions at an exhausted prefix. */
    private static void finish(MatchSession session) {
        int advances = 0;
        while (!session.engine().isFinished()) {
            session.advance(2000, true);
            if (session.atReplayPrefixEnd() || ++advances > 10000) throw new IllegalStateException("Incomplete baseline series");
        }
    }

    /** Loaded playback is serialized through the codec because saveReplay requires live ownership. */
    private static String replayJson(MatchSession session, long seed) {
        var inputs = session.inputs();
        return FullMatchReplay.write(session.engine(), inputs.setup(), seed, inputs.economy(), inputs.veto(), inputs.weapons(), inputs.roles(), inputs.weights());
    }

    /** One genuine standalone round records accepted side decisions using its supported schema. */
    private static Map<String, Object> captureRound(MatchInputs inputs) throws Exception {
        var setup = inputs.setup().mapPool().getFirst();
        long seed = 4240040000L;
        var engine = roundEngine(setup, seed, List.of());
        String replay = ReplayWriter.write(setup, seed, engine.journal(), inputs.roles().revision(), inputs.weights().revision(), inputs.weapons().revision());
        return object("seed", Long.toString(seed), "mapId", setup.map().mapId().value(), "contentHash", RoundContent.hash(setup), "eventHash", engine.state().eventStream().contentHash(), "replayJson", replay, "replayHash", hash(replay));
    }

    /** Empty journal means live default decisions; recorded decisions use the same barrier APIs. */
    private static Engine roundEngine(RoundSetup setup, long seed, List<AcceptedInput> journal) {
        var engine = new Engine(setup, seed);
        engine.advanceToNextDecisionPoint(); engine.submit(new Acknowledge()); engine.advanceToNextDecisionPoint();
        if (journal.isEmpty()) { engine.submit(Side.T, new Acknowledge()); engine.submit(Side.CT, new Acknowledge()); }
        else for (var input : journal) engine.submit(input.side(), input.decision());
        while (!engine.isFinished()) engine.advanceOneTick();
        return engine;
    }

    /** Fixed insertion order retains exact JSON bytes independently of arbitrary map iteration. */
    private static LinkedHashMap<String, Object> object(Object... pairs) {
        var result = new LinkedHashMap<String, Object>();
        for (int i = 0; i < pairs.length; i += 2) result.put((String) pairs[i], pairs[i + 1]);
        return result;
    }

    /** Evidence hashes use exact UTF-8 bytes, with no newline or locale normalization. */
    private static String hash(String value) throws Exception { return hash(value.getBytes(StandardCharsets.UTF_8)); }
    /** Byte hashing also pins files without decoding or rewriting their contents. */
    private static String hash(byte[] value) throws Exception { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value)); }
}
