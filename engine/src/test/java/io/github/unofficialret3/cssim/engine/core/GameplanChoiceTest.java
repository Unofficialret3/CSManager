package io.github.unofficialret3.cssim.engine.core;

import io.github.unofficialret3.cssim.engine.map.ZoneId;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class GameplanChoiceTest {

    @Test
    void rejectsNullZoneObjectives() {
        assertThrows(NullPointerException.class, () -> new GameplanChoice(null));
    }

    @Test
    void rejectsNullKeyOrValueInZoneObjectives() {
        Map<PlayerId, ZoneId> withNullValue = new HashMap<>();
        withNullValue.put(new PlayerId(1), null);
        assertThrows(NullPointerException.class, () -> new GameplanChoice(withNullValue));

        Map<PlayerId, ZoneId> withNullKey = new HashMap<>();
        withNullKey.put(null, new ZoneId("MID"));
        assertThrows(NullPointerException.class, () -> new GameplanChoice(withNullKey));
    }

    @Test
    void copiesZoneObjectivesDefensively() {
        Map<PlayerId, ZoneId> mutable = new HashMap<>();
        mutable.put(new PlayerId(1), new ZoneId("MID"));

        GameplanChoice choice = new GameplanChoice(mutable);
        mutable.put(new PlayerId(2), new ZoneId("A_SITE"));

        assertEquals(1, choice.zoneObjectives().size());
        assertEquals(new ZoneId("MID"), choice.zoneObjectives().get(new PlayerId(1)));
    }

    @Test
    void acceptsAnEmptyMap() {
        GameplanChoice choice = new GameplanChoice(Map.of());

        assertEquals(0, choice.zoneObjectives().size());
    }
}
