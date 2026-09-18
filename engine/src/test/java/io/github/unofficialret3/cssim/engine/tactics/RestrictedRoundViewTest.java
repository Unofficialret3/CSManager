package io.github.unofficialret3.cssim.engine.tactics;

import io.github.unofficialret3.cssim.engine.core.PlayerId;
import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import io.github.unofficialret3.cssim.engine.perception.EnemyBelief;
import io.github.unofficialret3.cssim.engine.perception.InfoSource;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class RestrictedRoundViewTest {

    private static TeammateStatus alive(int id, String zone) {
        return new TeammateStatus(new PlayerId(id), true, Optional.of(new ZoneId(zone)));
    }

    @Test
    void constructsWithValidInputs() {
        var view = new RestrictedRoundView(Side.T, 10, 50, BombStateSummary.NOT_PLANTED,
                List.of(alive(1, "MID")), List.of());

        assertEquals(Side.T, view.side());
        assertEquals(10, view.roundTick());
        assertEquals(1, view.teammateStatuses().size());
    }

    @Test
    void rejectsNegativeRoundTick() {
        assertThrows(IllegalArgumentException.class, () -> new RestrictedRoundView(
                Side.T, -1, 50, BombStateSummary.NOT_PLANTED, List.of(), List.of()));
    }

    @Test
    void rejectsOutOfRangeGameSense() {
        assertThrows(IllegalArgumentException.class, () -> new RestrictedRoundView(
                Side.T, 0, 101, BombStateSummary.NOT_PLANTED, List.of(), List.of()));
        assertThrows(IllegalArgumentException.class, () -> new RestrictedRoundView(
                Side.T, 0, Double.NaN, BombStateSummary.NOT_PLANTED, List.of(), List.of()));
    }

    @Test
    void deadTeammateHasNoZone() {
        TeammateStatus dead = new TeammateStatus(new PlayerId(2), false, Optional.empty());

        assertFalse(dead.alive());
        assertTrue(dead.zone().isEmpty());
    }

    @Test
    void defensivelyCopiesEnemyBeliefs() {
        var mutable = new java.util.ArrayList<EnemyBelief>();
        mutable.add(new EnemyBelief(new PlayerId(6), new ZoneId("A_SITE"), 5, 0.8, InfoSource.SIGHT));
        var view = new RestrictedRoundView(Side.T, 10, 50, BombStateSummary.NOT_PLANTED, List.of(), mutable);

        mutable.clear();

        assertEquals(1, view.enemyBeliefs().size());
    }
}
