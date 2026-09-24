package io.github.unofficialret3.cssim.engine.core;

import io.github.unofficialret3.cssim.engine.map.MapId;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** J-07 deterministic baseline veto controller (roadmap J4 &#167;9): pure, no RNG, no
 * invented team training history — just declared preference order and stable ties. */
class VetoPlannerTest {
    private static MapId m(String id) { return new MapId(id); }

    @Test void banRemovesTheLeastPreferredRemainingMap() {
        var preference = List.of(m("mirage"), m("inferno"), m("dust2"));
        var remaining = List.of(m("dust2"), m("inferno"), m("mirage"));
        var recommendation = VetoPlanner.recommend(VetoAction.A_BAN, remaining, preference);
        assertEquals(m("dust2"), recommendation.map());
    }

    @Test void pickChoosesTheMostPreferredRemainingMap() {
        var preference = List.of(m("mirage"), m("inferno"), m("dust2"));
        var remaining = List.of(m("dust2"), m("inferno"), m("mirage"));
        var recommendation = VetoPlanner.recommend(VetoAction.B_PICK, remaining, preference);
        assertEquals(m("mirage"), recommendation.map());
    }

    @Test void unrankedMapsSortLastByStableMapIdOrder() {
        // "mirage" is ranked; "dust2"/"inferno" are unranked and must tie-break alphabetically.
        var preference = List.of(m("mirage"));
        var remaining = List.of(m("inferno"), m("dust2"), m("mirage"));
        var ban = VetoPlanner.recommend(VetoAction.A_BAN, remaining, preference);
        assertEquals(m("inferno"), ban.map()); // last alphabetically among the two unranked maps
        var pick = VetoPlanner.recommend(VetoAction.A_PICK, remaining, preference);
        assertEquals(m("mirage"), pick.map()); // the only ranked map wins the pick regardless
    }

    @Test void emptyPreferenceFallsBackToStableMapIdOrderEntirely() {
        var remaining = List.of(m("zulu"), m("alpha"), m("mike"));
        assertEquals(m("alpha"), VetoPlanner.recommend(VetoAction.A_PICK, remaining, List.of()).map());
        assertEquals(m("zulu"), VetoPlanner.recommend(VetoAction.A_BAN, remaining, List.of()).map());
    }

    @Test void remainingActionIsNotAPlannedRecommendation() {
        assertThrows(IllegalArgumentException.class,
                () -> VetoPlanner.recommend(VetoAction.REMAINING, List.of(m("dust2")), List.of()));
    }

    @Test void emptyRemainingPoolIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> VetoPlanner.recommend(VetoAction.A_BAN, List.of(), List.of()));
    }
}
