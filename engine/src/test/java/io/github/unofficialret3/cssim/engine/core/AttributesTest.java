package io.github.unofficialret3.cssim.engine.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Field order: {@code (aim, rifling, awping, reaction, gameSense, consistency, communication)}. */
class AttributesTest {

    @Test void acceptsFractionsAndRejectsNonFiniteValues() {
        assertEquals(0.01,new Attributes(0.01,99.9,50,50,50,50,50).aim());
        for (double invalid : new double[]{Double.NaN,Double.POSITIVE_INFINITY,Double.NEGATIVE_INFINITY}) {
            assertThrows(IllegalArgumentException.class,()->new Attributes(invalid,50,50,50,50,50,50));
            assertThrows(IllegalArgumentException.class,()->new Attributes(50,invalid,50,50,50,50,50));
            assertThrows(IllegalArgumentException.class,()->new Attributes(50,50,invalid,50,50,50,50));
            assertThrows(IllegalArgumentException.class,()->new Attributes(50,50,50,invalid,50,50,50));
            assertThrows(IllegalArgumentException.class,()->new Attributes(50,50,50,50,invalid,50,50));
            assertThrows(IllegalArgumentException.class,()->new Attributes(50,50,50,50,50,invalid,50));
            assertThrows(IllegalArgumentException.class,()->new Attributes(50,50,50,50,50,50,invalid));
        }
    }

    @Test
    void acceptsBoundaryValues() {
        Attributes attributes = new Attributes(0, 100, 0, 100, 0, 100, 0);

        assertEquals(0, attributes.aim());
        assertEquals(100, attributes.rifling());
        assertEquals(0, attributes.awping());
        assertEquals(100, attributes.reaction());
        assertEquals(0, attributes.gameSense());
        assertEquals(100, attributes.consistency());
        assertEquals(0, attributes.communication());
    }

    @Test
    void averageIsFiftyEverywhere() {
        assertEquals(new Attributes(50, 50, 50, 50, 50, 50, 50), Attributes.AVERAGE);
    }

    @Test
    void rejectsBelowRange() {
        assertThrows(IllegalArgumentException.class, () -> new Attributes(-1, 50, 50, 50, 50, 50, 50));
    }

    @Test
    void rejectsAboveRange() {
        assertThrows(IllegalArgumentException.class, () -> new Attributes(50, 50, 50, 50, 50, 101, 50));
    }

    @Test
    void rejectsCommunicationAboveRange() {
        assertThrows(IllegalArgumentException.class, () -> new Attributes(50, 50, 50, 50, 50, 50, 101));
    }

    @Test
    void theEightArgConstructorDefaultsLeadershipToFifty() {
        Attributes attributes = new Attributes(10, 20, 30, 40, 50, 60, 70, 80);

        assertEquals(50, attributes.leadership());
        assertEquals(80, attributes.discipline());
    }

    @Test
    void theSevenArgConstructorStillDefaultsDisciplineAndLeadershipToFifty() {
        Attributes attributes = new Attributes(10, 20, 30, 40, 50, 60, 70);

        assertEquals(50, attributes.discipline());
        assertEquals(50, attributes.leadership());
    }

    @Test
    void theNineArgConstructorSetsLeadershipExplicitly() {
        Attributes attributes = new Attributes(10, 20, 30, 40, 50, 60, 70, 80, 95);

        assertEquals(95, attributes.leadership());
    }

    @Test
    void averageIsFiftyOnEveryAxisIncludingLeadership() {
        assertEquals(50, Attributes.AVERAGE.leadership());
    }

    @Test
    void rejectsOutOfRangeLeadership() {
        assertThrows(IllegalArgumentException.class,
                () -> new Attributes(50, 50, 50, 50, 50, 50, 50, 50, 101));
        assertThrows(IllegalArgumentException.class,
                () -> new Attributes(50, 50, 50, 50, 50, 50, 50, 50, Double.NaN));
    }
}
