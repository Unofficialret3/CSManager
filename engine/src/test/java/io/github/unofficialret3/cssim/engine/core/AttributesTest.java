package io.github.unofficialret3.cssim.engine.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Field order: {@code (aim, rifling, awping, reaction, gameSense, consistency)}. */
class AttributesTest {

    @Test
    void acceptsBoundaryValues() {
        Attributes attributes = new Attributes(0, 100, 0, 100, 0, 100);

        assertEquals(0, attributes.aim());
        assertEquals(100, attributes.rifling());
        assertEquals(0, attributes.awping());
        assertEquals(100, attributes.reaction());
        assertEquals(0, attributes.gameSense());
        assertEquals(100, attributes.consistency());
    }

    @Test
    void averageIsFiftyEverywhere() {
        assertEquals(new Attributes(50, 50, 50, 50, 50, 50), Attributes.AVERAGE);
    }

    @Test
    void rejectsBelowRange() {
        assertThrows(IllegalArgumentException.class, () -> new Attributes(-1, 50, 50, 50, 50, 50));
    }

    @Test
    void rejectsAboveRange() {
        assertThrows(IllegalArgumentException.class, () -> new Attributes(50, 50, 50, 50, 50, 101));
    }
}
