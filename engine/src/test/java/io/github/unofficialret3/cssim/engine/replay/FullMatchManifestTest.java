package io.github.unofficialret3.cssim.engine.replay;

import io.github.unofficialret3.cssim.engine.ai.AiWeights;
import io.github.unofficialret3.cssim.engine.combat.WeaponCategory;
import io.github.unofficialret3.cssim.engine.combat.WeaponDefinition;
import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.map.*;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class FullMatchManifestTest {
    private static final MatchFormat FORMAT = new MatchFormat(1, 12, 3, 300, 2_000_000);

    private static TeamRoster team(String id, int offset) {
        List<PlayerId> players = new ArrayList<>();
        for (int i = 0; i < 5; i++) players.add(new PlayerId(i + offset));
        return new TeamRoster(new TeamId(id), players);
    }

    private static RoundSetup round(String mapId, boolean swapped) {
        var map = GridMapLoader.load(Path.of(System.getProperty("cssim.dataDir"), "maps", mapId + ".json"));
        List<RoundSetup.PlayerSetup> players = new ArrayList<>();
        for (int id = 0; id < 10; id++) {
            Side side = (id < 5) != swapped ? Side.T : Side.CT;
            players.add(new RoundSetup.PlayerSetup(new PlayerId(id), side, new Position(100, 100),
                    Attributes.AVERAGE, Disposition.NEUTRAL));
        }
        var weapon = new WeaponDefinition("test", "Test", WeaponCategory.RIFLE,
                List.of(Side.T, Side.CT), 3000, 30, .7, .98, 4, 600);
        return new RoundSetup(map, weapon, players, Map.of(), new AiWeights("test", Map.of()));
    }

    private static FullMatchSetup setup(List<RoundSetup> maps) {
        return new FullMatchSetup(team("alpha", 0), team("bravo", 5), maps, FORMAT);
    }

    @Test void manifestRoundTripsAndIgnoresLookupInsertionOrder() {
        var arena = round("arena_01", false);
        var control = round("control_01", true);
        var original = setup(List.of(arena, control));
        String json = FullMatchManifest.write(original);
        var forward = new LinkedHashMap<MapId, RoundSetup>();
        forward.put(arena.map().mapId(), arena); forward.put(control.map().mapId(), control);
        var reverse = new LinkedHashMap<MapId, RoundSetup>();
        reverse.put(control.map().mapId(), control); reverse.put(arena.map().mapId(), arena);
        assertEquals(original, FullMatchManifest.read(json, forward));
        assertEquals(json, FullMatchManifest.write(FullMatchManifest.read(json, reverse)));
        assertNotEquals(json, FullMatchManifest.write(setup(List.of(control, arena))));
    }

    @Test void sideSwapPreservesRosterAndRejectsUnknownTeam() {
        var original = setup(List.of(round("arena_01", false), round("control_01", true)));
        var sides = original.initialSides(0);
        assertEquals(Side.T, sides.sideOf(original.teamA().id()));
        assertEquals(original.teamB().id(), sides.teamOn(Side.CT));
        assertEquals(original.initialSides(1), sides.swapped());
        assertEquals(sides, sides.swapped().swapped());
        assertThrows(IllegalArgumentException.class, () -> sides.sideOf(new TeamId("outsider")));
        assertThrows(IllegalArgumentException.class, () -> new SideAssignment(sides.terrorists(), sides.terrorists()));
        assertEquals(new PlayerId(0), original.teamA().players().get(0));
    }

    @Test void rejectsOverlappingDuplicateAndMisorderedRosters() {
        var arena = round("arena_01", false);
        assertThrows(IllegalArgumentException.class,
                () -> new FullMatchSetup(team("a", 0), team("b", 4), List.of(arena), FORMAT));
        assertThrows(IllegalArgumentException.class,
                () -> new TeamRoster(new TeamId("a"), List.of(new PlayerId(0), new PlayerId(1),
                        new PlayerId(2), new PlayerId(3), new PlayerId(0))));
        var players = new ArrayList<>(arena.players());
        var first = players.get(0); players.set(0, players.get(1)); players.set(1, first);
        var changed = new RoundSetup(arena.map(), arena.weapon(), players, Map.of(), arena.aiWeights());
        assertThrows(IllegalArgumentException.class, () -> setup(List.of(changed)));
    }

    @Test void rejectsSplitTeamsAndChangingPlayerSkills() {
        var arena = round("arena_01", false);
        var control = round("control_01", false);
        var players = new ArrayList<>(control.players());
        var a = players.get(0); var b = players.get(5);
        players.set(0, new RoundSetup.PlayerSetup(a.id(), Side.CT, a.spawn(), a.attributes(), a.disposition()));
        players.set(5, new RoundSetup.PlayerSetup(b.id(), Side.T, b.spawn(), b.attributes(), b.disposition()));
        var split = new RoundSetup(control.map(), control.weapon(), players, Map.of(), control.aiWeights());
        assertThrows(IllegalArgumentException.class, () -> setup(List.of(arena, split)));
        players = new ArrayList<>(control.players());
        players.set(0, new RoundSetup.PlayerSetup(a.id(), a.side(), a.spawn(),
                new Attributes(60, 50, 50, 50, 50, 50, 50, 50, 50), a.disposition()));
        var changed = new RoundSetup(control.map(), control.weapon(), players, Map.of(), control.aiWeights());
        assertThrows(IllegalArgumentException.class, () -> setup(List.of(arena, changed)));
    }

    @Test void rejectsDuplicateMapsAndInsufficientPool() {
        var arena = round("arena_01", false);
        assertThrows(IllegalArgumentException.class, () -> setup(List.of(arena, arena)));
        assertThrows(IllegalArgumentException.class, () -> new FullMatchSetup(team("a", 0), team("b", 5),
                List.of(arena), new MatchFormat(3, 12, 3, 300, 2_000_000)));
    }

    @Test void rejectsSameRevisionContentChangesAndMissingContent() {
        var arena = round("arena_01", false);
        String json = FullMatchManifest.write(setup(List.of(arena)));
        var changed = new RoundSetup(arena.map(), arena.weapon(), arena.players(), Map.of(),
                new AiWeights("test", Map.of("Hold", Map.of("test", .5))));
        assertThrows(IllegalArgumentException.class,
                () -> FullMatchManifest.read(json, Map.of(arena.map().mapId(), changed)));
        assertThrows(IllegalArgumentException.class, () -> FullMatchManifest.read(json, Map.of()));
    }

    @Test void rejectsMalformedManifestRatherThanDefaulting() {
        var arena = round("arena_01", false);
        String json = FullMatchManifest.write(setup(List.of(arena)));
        var lookup = Map.of(arena.map().mapId(), arena);
        // Match serialized values without assuming whitespace formatting.
        for (String invalid : List.of(
                json.replaceFirst("\\{", "{\"unknown\":0,"),
                json.replace("\"schemaVersion\":2", "\"schemaVersion\":99"),
                json.replace("\"bestOf\":1", "\"bestOf\":1.5"),
                json.replace("2000000", "2147483648"))) {
            assertNotEquals(json, invalid);
            assertThrows(IllegalArgumentException.class, () -> FullMatchManifest.read(invalid, lookup));
        }
    }

    @Test void defensivelyCopiesCallerListsAndChecksOverflow() {
        var maps = new ArrayList<>(List.of(round("arena_01", false)));
        var original = setup(maps); maps.clear();
        assertEquals(1, original.mapPool().size());
        assertThrows(UnsupportedOperationException.class, () -> original.mapPool().clear());
        assertThrows(IllegalArgumentException.class,
                () -> new MatchFormat(1, Integer.MAX_VALUE, 3, Integer.MAX_VALUE, 1));
        assertThrows(IllegalArgumentException.class, () -> new MatchFormat(2, 12, 3, 300, 10));
        assertEquals(3, new MatchFormat(5, 12, 3, 300, 10).mapsToWin());
    }
}
