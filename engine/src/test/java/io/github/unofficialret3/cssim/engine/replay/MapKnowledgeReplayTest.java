package io.github.unofficialret3.cssim.engine.replay;

import io.github.unofficialret3.cssim.engine.ai.*;
import io.github.unofficialret3.cssim.engine.combat.*;
import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.data.*;
import io.github.unofficialret3.cssim.engine.map.*;
import org.junit.jupiter.api.Test;
import java.nio.file.Path;
import java.nio.file.Files;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.*;
import java.util.stream.IntStream;
import static org.junit.jupiter.api.Assertions.*;

/** Package-private transport tests exercise the public codecs, not serializer internals. */
@SuppressWarnings("unchecked") // JsonParser returns mutable string-keyed JSON objects/lists for corruption fixtures.
class MapKnowledgeReplayTest {
    private final Path data = Path.of(System.getProperty("cssim.dataDir"));
    private final WeaponCatalog weapons = WeaponCatalogLoader.load(data.resolve("weapons.json"));
    private final RoleCatalog roles = RoleCatalogLoader.load(data.resolve("roles.json"));
    private final AiWeights weights = AiWeightsLoader.load(data.resolve("ai_weights.json"));

    @Test void neutralWritesOldBytes() {
        var round = round(1);
        var explicit = round.withMapKnowledge(knowledge(round, 50));
        assertEquals(RoundContent.hash(round), RoundContent.hash(explicit));
        assertEquals(write(round), write(explicit));
        assertTrue(write(round).startsWith("{\"schemaVersion\":3,\"contentHash\":"));
        assertFalse(write(round).contains("mapKnowledge"));
        assertEquals(FullMatchManifest.write(setup(List.of(round))), FullMatchManifest.write(setup(List.of(explicit))));
        assertTrue(FullMatchManifest.write(setup(List.of(round))).startsWith("{\"schemaVersion\":2,"));
    }

    @Test void legacyReadsIgnoreSuppliedKnowledge() {
        var round = round(1);
        var loaded = FullMatchManifest.read(FullMatchManifest.write(setup(List.of(round))),
                Map.of(round.map().mapId(), round.withMapKnowledge(knowledge(round, 100))));
        assertEquals(round.mapKnowledge(), loaded.mapPool().getFirst().mapKnowledge());
        assertTrue(load(write(round), round).roundSetup().mapKnowledge().isNeutral());
    }

    @Test void nonneutralAllMapRoundTrip() {
        var pool = new ArrayList<RoundSetup>();
        var lookup = new LinkedHashMap<MapId, RoundSetup>();
        for (int i = 1; i <= 7; i++) {
            var legacy = round(i);
            var values = legacy.players().stream().map(p -> new MapKnowledge.Entry(p.id(),
                    iValue(legacy.map().mapId(), p.id()))).toList();
            var round = legacy.withMapKnowledge(new MapKnowledge(legacy.map().mapId(), values));
            pool.add(round); lookup.put(legacy.map().mapId(), legacy.withMapKnowledge(knowledge(legacy, 100)));
            var live = play(round, List.of());
            var json = ReplayWriter.write(round, 731, live.journal(), roles.revision(), weights.revision(), weapons.revision());
            var loaded = load(json, round);
            assertEquals(round.mapKnowledge(), loaded.roundSetup().mapKnowledge());
            assertEquals(json, ReplayWriter.write(loaded.roundSetup(), 731, loaded.journal(), roles.revision(), weights.revision(), weapons.revision()));
            assertEquals(live.state().eventStream().contentHash(), play(loaded.roundSetup(), loaded.journal()).state().eventStream().contentHash());
            assertEquals(round.mapKnowledge().isNeutral() ? 3.0 : 4.0, object(json).get("schemaVersion"));
        }
        var manifest = FullMatchManifest.write(setup(pool));
        assertEquals(3.0, object(manifest).get("schemaVersion"));
        assertEquals(pool.stream().map(RoundSetup::mapKnowledge).toList(),
                FullMatchManifest.read(manifest, lookup).mapPool().stream().map(RoundSetup::mapKnowledge).toList());
        for (Object item : (List<?>) object(manifest).get("mapPool")) assertTrue(((Map<?, ?>) item).containsKey("mapKnowledge"));
        var changed = new ArrayList<>(pool); changed.set(0, pool.getFirst().withMapKnowledge(knowledge(pool.getFirst(), 73.125)));
        assertNotEquals(RoundContent.hash(pool.getFirst()), RoundContent.hash(changed.getFirst()));
        assertNotEquals(manifest, FullMatchManifest.write(setup(changed)));
        var reversed = new ArrayList<>(pool.getFirst().mapKnowledge().players()); Collections.reverse(reversed);
        assertTrue(JsonWriter.write(MapKnowledgeJson.encode(new MapKnowledge(new MapId("Map1"), reversed)))
                .startsWith("{\"policy\":\"map-knowledge-v1\",\"mapId\":\"Map1\",\"players\":[{\"playerId\":0,\"value\":0}"));
    }

    @Test void unknownMapAndPolicyReject() {
        var round = round(1).withMapKnowledge(knowledge(round(1), 73.125));
        var json = write(round);
        assertThrows(IllegalArgumentException.class, () -> load(json.replace("map-knowledge-v1", "future"), round));
        assertThrows(IllegalArgumentException.class, () -> load(json.replace("\"mapId\":\"Map1\"", "\"mapId\":\"unknown\""), round));
        var badMap = object(json); ((Map<String, Object>) badMap.get("mapKnowledge")).put("mapId", "Map2");
        assertThrows(IllegalArgumentException.class, () -> load(JsonWriter.write(badMap), round));
        var manifest = FullMatchManifest.write(setup(List.of(round)));
        assertThrows(IllegalArgumentException.class, () -> FullMatchManifest.read(manifest.replace("Map1", "unknown"), Map.of(round.map().mapId(), round)));
    }

    @Test void missingDuplicatePlayerReject() {
        var round = round(1).withMapKnowledge(knowledge(round(1), 73.125));
        for (int mode = 0; mode < 3; mode++) {
            var root = object(write(round));
            var values = (List<Object>) ((Map<?, ?>) root.get("mapKnowledge")).get("players");
            if (mode == 0) values.removeLast();
            if (mode == 1) values.set(1, values.getFirst());
            if (mode == 2) ((Map<String, Object>) values.getFirst()).put("playerId", 99);
            assertThrows(IllegalArgumentException.class, () -> load(JsonWriter.write(root), round));
        }
        var encoded = MapKnowledgeJson.encode(round.mapKnowledge());
        var extra = new LinkedHashMap<>(encoded); extra.put("unknown", 1);
        assertThrows(IllegalArgumentException.class, () -> MapKnowledgeJson.decode(extra));
        var missing = new LinkedHashMap<>(encoded); missing.remove("policy");
        assertThrows(IllegalArgumentException.class, () -> MapKnowledgeJson.decode(missing));
        for (Object bad : List.of(-.1, 100.1, Double.NaN, Double.POSITIVE_INFINITY, "50")) {
            var root = object(JsonWriter.write(encoded));
            ((Map<String, Object>) ((List<?>) root.get("players")).getFirst()).put("value", bad);
            assertThrows(IllegalArgumentException.class, () -> MapKnowledgeJson.decode(root));
        }
        for (double badId : new double[]{.5, 2147483648.0, Double.NaN}) {
            var root = object(JsonWriter.write(encoded));
            ((Map<String, Object>) ((List<?>) root.get("players")).getFirst()).put("playerId", badId);
            assertThrows(IllegalArgumentException.class, () -> MapKnowledgeJson.decode(root));
        }
    }

    @Test void mixedSchemaReject() {
        var legacy = round(1); var current = legacy.withMapKnowledge(knowledge(legacy, 73.125));
        for (String json : List.of(write(current).replace("\"schemaVersion\":4", "\"schemaVersion\":3"),
                write(legacy).replace("\"schemaVersion\":3", "\"schemaVersion\":4"),
                write(legacy).replace("\"schemaVersion\":3", "\"schemaVersion\":2"),
                write(legacy).replace("\"schemaVersion\":3", "\"schemaVersion\":1")))
            assertThrows(IllegalArgumentException.class, () -> load(json, legacy));
        var root = object(write(current)); root.put("unexpected", 1);
        assertThrows(IllegalArgumentException.class, () -> load(JsonWriter.write(root), legacy));
        var lookup = Map.of(legacy.map().mapId(), legacy);
        for (String json : List.of(FullMatchManifest.write(setup(List.of(current))).replace("\"schemaVersion\":3", "\"schemaVersion\":2"),
                FullMatchManifest.write(setup(List.of(legacy))).replace("\"schemaVersion\":2", "\"schemaVersion\":3"),
                FullMatchManifest.write(setup(List.of(legacy))).replace("\"schemaVersion\":2", "\"schemaVersion\":1")))
            assertThrows(IllegalArgumentException.class, () -> FullMatchManifest.read(json, lookup));
    }

    @Test void currentAttributesCannotReplaceFrozenContent() {
        var legacy = round(1); var round = legacy.withMapKnowledge(knowledge(legacy, 73.125));
        var players = new ArrayList<>(legacy.players()); var p = players.getFirst();
        players.set(0, new RoundSetup.PlayerSetup(p.id(), p.side(), p.spawn(), new Attributes(60,50,50,50,50,50,50,50,50), p.disposition()));
        var changed = new RoundSetup(legacy.map(), legacy.weapon(), players, legacy.roleAssignments(), legacy.aiWeights());
        for (var recorded : List.of(legacy, round)) assertThrows(IllegalArgumentException.class,
                () -> FullMatchManifest.read(FullMatchManifest.write(setup(List.of(recorded))), Map.of(legacy.map().mapId(), changed)));
        assertThrows(IllegalArgumentException.class, () -> load(write(round).replace("\"aim\":50", "\"aim\":60"), round));
        assertThrows(IllegalArgumentException.class, () -> load(write(round).replace("\"value\":73.125", "\"value\":73.25"), round));
    }

    /** Every other map is neutral; fractional values and endpoints remain exact elsewhere. */
    private static double iValue(MapId map, PlayerId player) { return Integer.parseInt(map.value().substring(3)) % 2 == 0 ? 50 : player.value() == 0 ? 0 : player.value() == 9 ? 100 : player.value() + .125; }
    /** Real maps/catalogs preserve the production identity and roster validation path. */
    private RoundSetup round(int index) {
        GridMap map;
        try {
            var encoded = object(Files.readString(data.resolve("maps/Map" + index + ".json")));
            encoded.put("mapId", "Map" + index);
            map = GridMapLoader.load(JsonWriter.write(encoded));
        } catch (IOException error) { throw new UncheckedIOException(error); }
        var players = new ArrayList<RoundSetup.PlayerSetup>();
        for (int id = 0; id < 10; id++) {
            Side side = id < 5 ? Side.T : Side.CT;
            var cells = map.walkableCellsInZone(new ZoneId(side == Side.T ? "T_SPAWN" : "CT_SPAWN"));
            players.add(new RoundSetup.PlayerSetup(new PlayerId(id), side, map.cellCenter(cells.get(id % cells.size())), Attributes.AVERAGE, Disposition.NEUTRAL));
        }
        return new RoundSetup(map, weapons.require("ak_47"), players, Map.of(), weights);
    }
    /** Constant payloads make template replacement distinguishable from recorded values. */
    private static MapKnowledge knowledge(RoundSetup round, double value) { return new MapKnowledge(round.map().mapId(), round.players().stream().map(p -> new MapKnowledge.Entry(p.id(), value)).toList()); }
    /** Persistent roster order is identical on all maps. */
    private static FullMatchSetup setup(List<RoundSetup> pool) { return new FullMatchSetup(new TeamRoster(new TeamId("alpha"), IntStream.range(0,5).mapToObj(PlayerId::new).toList()), new TeamRoster(new TeamId("bravo"), IntStream.range(5,10).mapToObj(PlayerId::new).toList()), pool, new MatchFormat(1,12,3,120,500000)); }
    /** Uses the exact supported standalone replay API. */
    private String write(RoundSetup round) { return ReplayWriter.write(round, 731, List.of(), roles.revision(), weights.revision(), weapons.revision()); }
    /** Caller map/catalogs remain external frozen content. */
    private ReplayLoader.LoadedReplay load(String json, RoundSetup round) { return ReplayLoader.load(json, round.map(), weapons, roles, weights); }
    /** Mutable parsed values are used only to model corrupt transport. */
    private static Map<String, Object> object(String json) { return (Map<String, Object>) JsonParser.parse(json); }
    /** A completed standalone round drives its saved inputs rather than fabricating frames. */
    private static Engine play(RoundSetup round, List<AcceptedInput> journal) {
        var engine = new Engine(round, 731); engine.advanceToNextDecisionPoint(); engine.submit(new Acknowledge()); engine.advanceToNextDecisionPoint();
        if (journal.isEmpty()) { engine.submit(Side.T, new Acknowledge()); engine.submit(Side.CT, new Acknowledge()); }
        else for (var input : journal) engine.submit(input.side(), input.decision());
        while (!engine.isFinished()) engine.advanceOneTick();
        return engine;
    }
}
