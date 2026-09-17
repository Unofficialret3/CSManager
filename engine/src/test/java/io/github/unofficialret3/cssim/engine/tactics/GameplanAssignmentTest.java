package io.github.unofficialret3.cssim.engine.tactics;

import io.github.unofficialret3.cssim.engine.core.PlayerId;
import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.core.UtilityKind;
import io.github.unofficialret3.cssim.engine.map.MapId;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class GameplanAssignmentTest {

    private static GameplanDefinition plan() {
        var slots = List.of(
                new GameplanSlot("Anchor", new ZoneId("A_SITE"), Optional.of(new UtilityObjective(UtilityKind.SMOKE, new ZoneId("A_SITE")))),
                new GameplanSlot("Support", new ZoneId("A_SITE"), Optional.empty()),
                new GameplanSlot("", new ZoneId("MID"), Optional.empty()),
                new GameplanSlot("Entry", new ZoneId("B_SITE"), Optional.empty()),
                new GameplanSlot("Lurker", new ZoneId("B_SITE"), Optional.empty()));
        return new GameplanDefinition("id", "rev", new MapId("arena_01"), Side.T, "Name", Set.of(), slots);
    }

    private static List<PlayerId> fivePlayers() {
        return List.of(new PlayerId(1), new PlayerId(2), new PlayerId(3), new PlayerId(4), new PlayerId(5));
    }

    @Test
    void resolvesZoneObjectivesByPlayer() {
        var assignment = new GameplanAssignment(plan(), fivePlayers());
        var byPlayer = assignment.zoneObjectivesByPlayer();
        assertEquals(new ZoneId("A_SITE"), byPlayer.get(new PlayerId(1)));
        assertEquals(new ZoneId("MID"), byPlayer.get(new PlayerId(3)));
        assertEquals(5, byPlayer.size());
    }

    @Test
    void resolvesUtilityObjectivesOnlyForSlotsThatHaveOne() {
        var assignment = new GameplanAssignment(plan(), fivePlayers());
        var byPlayer = assignment.utilityObjectivesByPlayer();
        assertEquals(1, byPlayer.size());
        assertEquals(new UtilityObjective(UtilityKind.SMOKE, new ZoneId("A_SITE")), byPlayer.get(new PlayerId(1)));
    }

    @Test
    void rejectsAPlayerCountThatDoesNotMatchSlotCount() {
        assertThrows(IllegalArgumentException.class, () -> new GameplanAssignment(plan(), fivePlayers().subList(0, 4)));

        var sixPlayers = new java.util.ArrayList<>(fivePlayers());
        sixPlayers.add(new PlayerId(6));
        assertThrows(IllegalArgumentException.class, () -> new GameplanAssignment(plan(), sixPlayers));
    }

    @Test
    void rejectsDuplicatePlayersAcrossSlots() {
        var withDuplicate = List.of(new PlayerId(1), new PlayerId(1), new PlayerId(3), new PlayerId(4), new PlayerId(5));
        assertThrows(IllegalArgumentException.class, () -> new GameplanAssignment(plan(), withDuplicate));
    }
}
