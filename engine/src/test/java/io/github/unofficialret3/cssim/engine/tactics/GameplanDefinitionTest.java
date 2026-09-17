package io.github.unofficialret3.cssim.engine.tactics;

import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.core.UtilityKind;
import io.github.unofficialret3.cssim.engine.map.MapId;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class GameplanDefinitionTest {

    private static GameplanSlot slot(String role, String zone) {
        return new GameplanSlot(role, new ZoneId(zone), Optional.empty());
    }

    private static List<GameplanSlot> fiveSlots() {
        return List.of(slot("Anchor", "A_SITE"), slot("Support", "A_SITE"),
                slot("", "MID"), slot("Entry", "B_SITE"), slot("Lurker", "B_SITE"));
    }

    @Test
    void acceptsExactlyFiveSlots() {
        var plan = new GameplanDefinition("default", "p3-v1", new MapId("arena_01"), Side.T,
                "Measured Default", Set.of(TacticArchetype.DEFAULT), fiveSlots());
        assertEquals(5, plan.slots().size());
    }

    @Test
    void rejectsAnythingOtherThanFiveSlots() {
        List<GameplanSlot> four = fiveSlots().subList(0, 4);
        assertThrows(IllegalArgumentException.class, () -> new GameplanDefinition(
                "default", "p3-v1", new MapId("arena_01"), Side.T, "Bad", Set.of(TacticArchetype.DEFAULT), four));

        List<GameplanSlot> six = new java.util.ArrayList<>(fiveSlots());
        six.add(slot("Support", "A_SITE"));
        assertThrows(IllegalArgumentException.class, () -> new GameplanDefinition(
                "default", "p3-v1", new MapId("arena_01"), Side.T, "Bad", Set.of(TacticArchetype.DEFAULT), six));
    }

    @Test
    void rejectsBlankIdRevisionOrDisplayName() {
        assertThrows(IllegalArgumentException.class, () -> new GameplanDefinition(
                "", "p3-v1", new MapId("arena_01"), Side.T, "Name", Set.of(), fiveSlots()));
        assertThrows(IllegalArgumentException.class, () -> new GameplanDefinition(
                "id", "", new MapId("arena_01"), Side.T, "Name", Set.of(), fiveSlots()));
        assertThrows(IllegalArgumentException.class, () -> new GameplanDefinition(
                "id", "rev", new MapId("arena_01"), Side.T, "", Set.of(), fiveSlots()));
    }

    @Test
    void rejectsContradictoryTempoTags() {
        assertThrows(IllegalArgumentException.class, () -> new GameplanDefinition(
                "id", "rev", new MapId("arena_01"), Side.T, "Name",
                Set.of(TacticArchetype.SLOW_TEMPO, TacticArchetype.FAST_TEMPO), fiveSlots()));
    }

    @Test
    void copiesTagsAndSlotsDefensivelyAndImmutably() {
        var tags = new java.util.HashSet<>(Set.of(TacticArchetype.DEFAULT));
        var slots = new java.util.ArrayList<>(fiveSlots());
        var plan = new GameplanDefinition("id", "rev", new MapId("arena_01"), Side.T, "Name", tags, slots);
        tags.clear();
        slots.clear();
        assertEquals(1, plan.tags().size());
        assertEquals(5, plan.slots().size());
        assertThrows(UnsupportedOperationException.class, () -> plan.slots().add(slot("", "MID")));
    }

    @Test
    void slotRejectsNullFields() {
        assertThrows(NullPointerException.class, () -> new GameplanSlot(null, new ZoneId("MID"), Optional.empty()));
        assertThrows(NullPointerException.class, () -> new GameplanSlot("", null, Optional.empty()));
        assertThrows(NullPointerException.class, () -> new GameplanSlot("", new ZoneId("MID"), null));
    }

    @Test
    void utilityObjectiveRejectsNullFields() {
        assertThrows(NullPointerException.class, () -> new UtilityObjective(null, new ZoneId("MID")));
        assertThrows(NullPointerException.class, () -> new UtilityObjective(UtilityKind.SMOKE, null));
    }
}
