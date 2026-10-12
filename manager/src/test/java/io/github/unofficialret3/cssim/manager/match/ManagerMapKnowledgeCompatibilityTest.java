package io.github.unofficialret3.cssim.manager.match;

import io.github.unofficialret3.cssim.manager.data.*;
import io.github.unofficialret3.cssim.manager.world.*;
import io.github.unofficialret3.cssim.manager.tournament.*;
import io.github.unofficialret3.cssim.batch.*;
import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.data.*;
import io.github.unofficialret3.cssim.engine.replay.*;
import org.junit.jupiter.api.Test;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

/** Package-private manager characterization keeps career dependencies out of batch. */
class ManagerMapKnowledgeCompatibilityTest {
    private static final String BASE = "ebb27201577dbc2843ac9fb423390fb155751b63";

    /** JUnit loads fixed bytes and never invokes the offline writer. */
    @Test void legacyFixturesReproduceBaseline() throws Exception {
        Map<?, ?> expected;
        try (var stream = getClass().getResourceAsStream("/map-knowledge-v1/legacy-manager.json")) {
            expected = (Map<?, ?>) JsonParser.parse(new String(Objects.requireNonNull(stream).readAllBytes(), StandardCharsets.UTF_8));
        }
        assertEquals(BASE, expected.get("baselineCommit"));
        assertEquals(JsonWriter.write(expected), JsonWriter.write(capture()));
        var prepared = prepare();
        var prefix = MatchSession.replay(prepared.inputs(), (String) expected.get("prefixReplayJson"));
        prefix.advance(2000, true); assertTrue(prefix.atReplayPrefixEnd());
        assertEquals(expected.get("prefixEventHash"), prefix.engine().state().eventStream().contentHash());
        prefix.resumePrefix(); finish(prefix);
        assertEquals(expected.get("eventHash"), prefix.engine().state().eventStream().contentHash());
        var replay = MatchSession.replay(prepared.inputs(), (String) expected.get("replayJson")); finish(replay);
        assertEquals(expected.get("eventHash"), replay.engine().state().eventStream().contentHash());
        var i = prepared.inputs();
        assertEquals(expected.get("replayJson"), FullMatchReplay.write(replay.engine(), i.setup(), prepared.seed(), i.economy(), i.veto(), i.weapons(), i.roles(), i.weights()));
        var frozen = (List<?>) expected.get("frozenRoundJson");
        for (int index = 0; index < frozen.size(); index++) {
            var round = ReplayLoader.load((String) frozen.get(index), i.setup().mapPool().get(index).map(), i.weapons(), i.roles(), i.weights());
            assertEquals(RoundContent.hash(i.setup().mapPool().get(index)), RoundContent.hash(round.roundSetup()));
        }
    }

    /** Offline capture entry point; never overwrites a historical expected fixture.
     * @param args fresh output fixture path
     * @throws Exception if content, capture or output fails
     */
    public static void main(String[] args) throws Exception {
        if (args.length != 1) throw new IllegalArgumentException("Fresh fixture path required");
        var fixture = capture(); var target = Path.of(args[0]); Files.createDirectories(target.getParent());
        Files.writeString(target, JsonWriter.write(fixture) + "\n", StandardOpenOption.CREATE_NEW);
        System.out.println("Manager snapshot " + fixture.get("snapshotHash") + " events " + fixture.get("eventHash"));
    }

    /** The existing neutral adapter freezes a real generated career fixture before series play. */
    private static PreparedMatch prepare() throws Exception {
        var world = WorldGenerator.generate(42, PrototypeRulesJson.bundled());
        var fixture = TournamentPlanner.regular(1, world, 42).nextFixture().orElseThrow();
        var inputs = MatchInputs.load("", 3); var setup = inputs.setup();
        inputs = inputs.withSetup(new FullMatchSetup(setup.teamA(), setup.teamB(), setup.mapPool(), new MatchFormat(3, 1, 1, 120, 500000)));
        return ManagerMatchAdapter.prepare(world, fixture, Optional.of(fixture.clubB().orElseThrow()), inputs, 0);
    }

    /** Captures actual terminal output and its pre-round supported barrier prefix. */
    private static Map<String, Object> capture() throws Exception {
        var prepared = prepare(); var inputs = prepared.inputs();
        var session = new MatchSession(inputs, prepared.seed()); session.advance(0, false);
        while (!(session.pending().orElseThrow() instanceof BuyStart)) { session.acceptDefault(); session.advance(0, false); }
        String prefix = session.saveReplay(), prefixHash = session.engine().state().eventStream().contentHash();
        finish(session);
        var result = ManagerMatchAdapter.complete(prepared, session);
        String manifest = FullMatchManifest.write(inputs.setup());
        var frozen = new ArrayList<String>();
        for (var round : inputs.setup().mapPool()) frozen.add(ReplayWriter.write(round, prepared.seed(), List.of(), inputs.roles().revision(), inputs.weights().revision(), inputs.weapons().revision()));
        return object("schemaVersion", 1, "baselineCommit", BASE, "worldSeed", "42", "tournamentWeek", 1,
                "tournamentSeed", "42", "poolSelector", "data/match-pools/active-v1.json", "controlledClub", prepared.clubA().value(),
                "fixtureId", prepared.fixtureId().value(), "revision", prepared.revision(), "seed", Long.toString(prepared.seed()),
                "clubA", prepared.clubA().value(), "clubB", prepared.clubB().value(),
                "playerIds", prepared.playerIds().entrySet().stream().map(e -> e.getKey().value() + ":" + e.getValue().value()).toList(),
                "snapshotHash", prepared.snapshotHash(), "contentHashes", inputs.setup().mapPool().stream().map(RoundContent::hash).toList(),
                "frozenRoundJson", frozen, "manifestJson", manifest, "manifestHash", hash(manifest),
                "prefixReplayJson", prefix, "prefixReplayHash", hash(prefix), "prefixEventHash", prefixHash,
                "replayJson", result.replayJson(), "replayHash", hash(result.replayJson()), "eventHash", result.eventHash(),
                "economyHash", inputs.economy().contentHash(), "vetoHash", inputs.veto().contentHash(),
                "buyPolicyHash", inputs.buys().contentHash(), "ratingHash", inputs.rating().contentHash());
    }

    /** The safety bound detects unexpected unfinished or prefix playback without inventing outcomes. */
    private static void finish(MatchSession session) {
        int advances = 0;
        while (!session.engine().isFinished()) {
            session.advance(2000, true);
            if (session.atReplayPrefixEnd() || ++advances > 10000) throw new IllegalStateException("Incomplete manager baseline");
        }
        if (session.engine().isAborted()) throw new IllegalStateException("Manager baseline aborted");
    }

    /** Fixed evidence field order preserves exact serialization bytes. */
    private static Map<String, Object> object(Object... pairs) {
        var result = new LinkedHashMap<String, Object>();
        for (int i = 0; i < pairs.length; i += 2) result.put((String) pairs[i], pairs[i + 1]);
        return result;
    }

    /** Portable snapshot evidence hashes exact UTF-8 codec output. */
    private static String hash(String value) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
    }
}
