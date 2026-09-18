package io.github.unofficialret3.cssim.engine.tactics;

import io.github.unofficialret3.cssim.engine.core.PlayerId;
import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.map.MapId;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TeammateReadyTest {

    private static GameplanDefinition onePhasePlan() {
        List<GameplanSlot> slots = List.of(
                new GameplanSlot("", new ZoneId("MID"), Optional.empty()),
                new GameplanSlot("", new ZoneId("A_SITE"), Optional.empty()),
                new GameplanSlot("", new ZoneId("A_SITE"), Optional.empty()),
                new GameplanSlot("", new ZoneId("B_SITE"), Optional.empty()),
                new GameplanSlot("", new ZoneId("B_SITE"), Optional.empty()));
        return new GameplanDefinition("p", "rev-1", new MapId("arena_01"), Side.T, "p", Set.of(TacticArchetype.DEFAULT), slots);
    }

    private static GameplanAssignment assignment() {
        return new GameplanAssignment(onePhasePlan(), List.of(
                new PlayerId(1), new PlayerId(2), new PlayerId(3), new PlayerId(4), new PlayerId(5)));
    }

    @Test
    void trueWhenBoundPlayerIsAliveAndInTheSlotsZone() {
        var view = new RestrictedRoundView(Side.T, 0, 50, BombStateSummary.NOT_PLANTED,
                List.of(new TeammateStatus(new PlayerId(1), true, Optional.of(new ZoneId("MID")))), List.of());

        assertEquals(TriState.TRUE, new TeammateReady(0).evaluate(view, assignment()));
    }

    @Test
    void falseWhenBoundPlayerIsAliveButElsewhere() {
        var view = new RestrictedRoundView(Side.T, 0, 50, BombStateSummary.NOT_PLANTED,
                List.of(new TeammateStatus(new PlayerId(1), true, Optional.of(new ZoneId("B_SITE")))), List.of());

        assertEquals(TriState.FALSE, new TeammateReady(0).evaluate(view, assignment()));
    }

    @Test
    void falseWhenBoundPlayerIsDead() {
        var view = new RestrictedRoundView(Side.T, 0, 50, BombStateSummary.NOT_PLANTED,
                List.of(new TeammateStatus(new PlayerId(1), false, Optional.empty())), List.of());

        assertEquals(TriState.FALSE, new TeammateReady(0).evaluate(view, assignment()));
    }

    @Test
    void rejectsOutOfRangeSlotIndex() {
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class, () -> new TeammateReady(5));
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class, () -> new TeammateReady(-1));
    }
}
