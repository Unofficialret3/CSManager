package io.github.unofficialret3.cssim.engine.core;

import io.github.unofficialret3.cssim.engine.ai.AiWeights;
import io.github.unofficialret3.cssim.engine.ai.Role;
import io.github.unofficialret3.cssim.engine.ai.RoleAssignment;
import io.github.unofficialret3.cssim.engine.ai.RoleCatalog;
import io.github.unofficialret3.cssim.engine.igl.IglProfile;
import io.github.unofficialret3.cssim.engine.combat.WeaponCategory;
import io.github.unofficialret3.cssim.engine.combat.WeaponDefinition;
import io.github.unofficialret3.cssim.engine.map.*;
import io.github.unofficialret3.cssim.engine.tactics.RoundTactics;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class MapKnowledgeTest {
    // Shared only with the lifecycle test so it exercises the same explicit identities.
    static RoundSetup setup(String mapId) {
        var map = GridMapLoader.load("""
                {"mapId":"%s","cellSize":32,"width":400,"height":1,
                "legend":{".":{"walkable":true,"blocksSight":false}},
                "cells":["%s"],
                "zoneLegend":{"T":"T_SPAWN","A":"A_SITE","B":"B_SITE","M":"MID","O":"CT_SPAWN"},
                "zones":["%s"]}
                """.formatted(mapId, ".".repeat(400), "T".repeat(10) + "A".repeat(10)
                        + "B".repeat(10) + "M".repeat(360) + "O".repeat(10)));
        var players = new ArrayList<RoundSetup.PlayerSetup>();
        for (int i = 0; i < 10; i++) players.add(new RoundSetup.PlayerSetup(new PlayerId(i),
                i < 5 ? Side.T : Side.CT, map.cellCenter(new GridPosition(i < 5 ? 2 : 395, 0)),
                Attributes.AVERAGE, Disposition.NEUTRAL));
        var weapon = new WeaponDefinition("test", "Test", WeaponCategory.RIFLE,
                List.of(Side.T, Side.CT), 0, 1e-9, 0.7, 0.97, 4, 600);
        return new RoundSetup(map, weapon, players, Map.of(), new AiWeights("knowledge-test", Map.of()));
    }

    // Hand-authored distinct fractional inputs shared by the lifecycle test, keyed by ID.
    static final List<Double> VALUES = List.of(0.0, 9.25, 18.5, 27.75, 36.125, 45.5, 54.75, 63.0, 73.125, 100.0);

    // Produces input only; assertions use VALUES independently of the production lookup.
    static MapKnowledge knowledge(RoundSetup setup, int variant) {
        var entries = new ArrayList<MapKnowledge.Entry>();
        for (int i = 0; i < 10; i++) entries.add(new MapKnowledge.Entry(new PlayerId(i),
                variant == 0 ? VALUES.get(i) : 100 - VALUES.get(i)));
        Collections.reverse(entries);
        return new MapKnowledge(setup.map().mapId(), entries);
    }

    @Test void neutralAndExplicitCoverage() {
        var original = setup("knowledge");
        assertTrue(original.mapKnowledge().isNeutral());
        for (var player : original.players()) assertEquals(50.0, original.mapKnowledge().value(player.id()));
        assertTrue(new RoundSetup(original.map(), original.weapon(), original.players(), Map.of(), original.aiWeights(), Map.of())
                .mapKnowledge().isNeutral());
        assertTrue(new RoundSetup(original.map(), original.weapon(), original.players(), Map.of(), original.aiWeights(),
                Map.of(), RoundTactics.NONE).mapKnowledge().isNeutral());

        var entries = new ArrayList<>(knowledge(original, 0).players());
        Collections.reverse(entries);
        var inputPlayers = new ArrayList<>(original.players());
        Collections.reverse(inputPlayers);
        var roles = Map.of(new PlayerId(8), RoleAssignment.pinnedTo(new Role("knowledge-role", List.of()), new ZoneId("MID")));
        var objectives = Map.of(new PlayerId(0), new ZoneId("MID"));
        var tactics = new RoundTactics(List.of(), Map.of(Side.CT, new IglProfile(List.of(), 0, 1)),
                Optional.empty(), new RoleCatalog("knowledge-roles", Map.of()));
        var explicit = new RoundSetup(original.map(), original.weapon(), inputPlayers, roles,
                original.aiWeights(), objectives, tactics,
                new MapKnowledge(original.map().mapId(), entries));
        entries.clear();
        inputPlayers.clear();
        assertFalse(explicit.mapKnowledge().isNeutral());
        assertEquals(73.125, explicit.mapKnowledge().value(new PlayerId(8)));
        assertEquals(new PlayerId(9), explicit.players().getFirst().id());
        for (int i = 0; i < 10; i++) {
            assertEquals(new PlayerId(i), explicit.mapKnowledge().players().get(i).playerId());
            assertEquals(VALUES.get(i), explicit.mapKnowledge().value(new PlayerId(i)));
        }
        assertThrows(UnsupportedOperationException.class, () -> explicit.mapKnowledge().players().clear());
        var replaced = explicit.withMapKnowledge(original.mapKnowledge());
        assertEquals(explicit.players(), replaced.players());
        assertSame(explicit.map(), replaced.map());
        assertEquals(explicit.weapon(), replaced.weapon());
        assertEquals(explicit.aiWeights(), replaced.aiWeights());
        assertEquals(explicit.roleAssignments(), replaced.roleAssignments());
        assertEquals(explicit.gameplanZoneObjectives(), replaced.gameplanZoneObjectives());
        assertEquals(explicit.tactics(), replaced.tactics());
        assertTrue(replaced.mapKnowledge().isNeutral());

        var engine = new Engine(explicit, 42);
        var assembly = StandardRound.assemble(explicit, engine);
        var legacy = new RoundSimulator(engine, assembly.round(), assembly.map(), List.of(), assembly.weapon(), assembly.look());
        for (var player : explicit.players()) assertEquals(50.0, legacy.mapKnowledgeOf(player.id()));
        var simulator = new RoundSimulator(engine, assembly.round(), assembly.map(), List.of(), assembly.weapon(),
                assembly.look(), explicit.mapKnowledge());
        assertEquals(73.125, simulator.mapKnowledgeOf(new PlayerId(8)));
        assertThrows(IllegalArgumentException.class, () -> simulator.mapKnowledgeOf(new PlayerId(99)));
        assertThrows(NullPointerException.class, () -> simulator.mapKnowledgeOf(null));
    }

    @Test void rejectsInvalidKnowledgeAndIdentity() {
        var setup = setup("knowledge");
        var mapId = setup.map().mapId();
        var id = new PlayerId(0);
        for (double invalid : List.of(-0.1, 100.1, Double.NaN, Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY))
            assertThrows(IllegalArgumentException.class, () -> new MapKnowledge.Entry(id, invalid));
        assertThrows(NullPointerException.class, () -> new MapKnowledge.Entry(null, 50));
        assertThrows(NullPointerException.class, () -> new MapKnowledge(null, List.of()));
        assertThrows(NullPointerException.class, () -> new MapKnowledge(mapId, null));
        var nullEntry = new ArrayList<MapKnowledge.Entry>(); nullEntry.add(null);
        assertThrows(NullPointerException.class, () -> new MapKnowledge(mapId, nullEntry));
        assertThrows(IllegalArgumentException.class, () -> new MapKnowledge(mapId,
                List.of(new MapKnowledge.Entry(id, 20), new MapKnowledge.Entry(id, 80))));
        assertThrows(IllegalArgumentException.class, () -> MapKnowledge.neutral(mapId, List.of(id, id)));
        assertThrows(NullPointerException.class, () -> MapKnowledge.neutral(mapId, null));
        assertThrows(NullPointerException.class, () -> MapKnowledge.neutral(null, List.of(id)));
        var nullId = new ArrayList<PlayerId>(); nullId.add(null);
        assertThrows(NullPointerException.class, () -> MapKnowledge.neutral(mapId, nullId));
        var explicit = knowledge(setup, 0);
        assertThrows(IllegalArgumentException.class, () -> explicit.value(new PlayerId(99)));
        assertThrows(NullPointerException.class, () -> explicit.value(null));
        assertThrows(NullPointerException.class, () -> setup.withMapKnowledge(null));
        var omitted = new MapKnowledge(mapId, explicit.players().subList(0, 9));
        var extraEntries = new ArrayList<>(explicit.players()); extraEntries.add(new MapKnowledge.Entry(new PlayerId(99), 50));
        var extra = new MapKnowledge(mapId, extraEntries);
        var wrongMap = new MapKnowledge(new MapId("other"), explicit.players());
        var wrongIds = new ArrayList<>(explicit.players()); wrongIds.set(0, new MapKnowledge.Entry(new PlayerId(99), 50));
        var substituted = new MapKnowledge(mapId, wrongIds);
        for (var invalid : List.of(omitted, extra, wrongMap, substituted)) assertThrows(IllegalArgumentException.class,
                () -> setup.withMapKnowledge(invalid));
        var duplicatePlayers = new ArrayList<>(setup.players()); duplicatePlayers.set(1, duplicatePlayers.get(0));
        assertThrows(IllegalArgumentException.class, () -> new RoundSetup(setup.map(), setup.weapon(), duplicatePlayers,
                Map.of(), setup.aiWeights(), Map.of(), setup.tactics(), explicit));
        var engine = new Engine(setup, 42);
        var assembly = StandardRound.assemble(setup, engine);
        for (var invalid : List.of(omitted, extra, wrongMap, substituted)) assertThrows(IllegalArgumentException.class,
                () -> new RoundSimulator(engine, assembly.round(), assembly.map(), List.of(), assembly.weapon(), assembly.look(), invalid));
        assertThrows(NullPointerException.class, () -> new RoundSimulator(engine, assembly.round(), assembly.map(),
                List.of(), assembly.weapon(), assembly.look(), null));
        var duplicateActors = new ArrayList<>(assembly.round().players()); duplicateActors.set(1, duplicateActors.get(0));
        var duplicateRound = new RoundState(assembly.round().rules(), assembly.map(), duplicateActors, id);
        assertThrows(IllegalArgumentException.class, () -> new RoundSimulator(engine, duplicateRound, assembly.map(),
                List.of(), assembly.weapon(), assembly.look(), explicit));
    }
}
