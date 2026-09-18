package io.github.unofficialret3.cssim.engine.tactics;

import org.junit.jupiter.api.Test;

import static io.github.unofficialret3.cssim.engine.tactics.TriState.*;
import static org.junit.jupiter.api.Assertions.assertEquals;

class TriStateTest {

    @Test
    void andIsFalseIfEitherOperandIsFalse() {
        assertEquals(FALSE, TriState.and(FALSE, TRUE));
        assertEquals(FALSE, TriState.and(TRUE, FALSE));
        assertEquals(FALSE, TriState.and(FALSE, UNKNOWN));
        assertEquals(FALSE, TriState.and(FALSE, FALSE));
    }

    @Test
    void andIsUnknownIfEitherOperandIsUnknownAndNeitherIsFalse() {
        assertEquals(UNKNOWN, TriState.and(UNKNOWN, TRUE));
        assertEquals(UNKNOWN, TriState.and(TRUE, UNKNOWN));
        assertEquals(UNKNOWN, TriState.and(UNKNOWN, UNKNOWN));
    }

    @Test
    void andIsTrueOnlyIfBothOperandsAreTrue() {
        assertEquals(TRUE, TriState.and(TRUE, TRUE));
    }

    @Test
    void orIsTrueIfEitherOperandIsTrue() {
        assertEquals(TRUE, TriState.or(TRUE, FALSE));
        assertEquals(TRUE, TriState.or(FALSE, TRUE));
        assertEquals(TRUE, TriState.or(TRUE, UNKNOWN));
        assertEquals(TRUE, TriState.or(TRUE, TRUE));
    }

    @Test
    void orIsUnknownIfEitherOperandIsUnknownAndNeitherIsTrue() {
        assertEquals(UNKNOWN, TriState.or(UNKNOWN, FALSE));
        assertEquals(UNKNOWN, TriState.or(FALSE, UNKNOWN));
        assertEquals(UNKNOWN, TriState.or(UNKNOWN, UNKNOWN));
    }

    @Test
    void orIsFalseOnlyIfBothOperandsAreFalse() {
        assertEquals(FALSE, TriState.or(FALSE, FALSE));
    }
}
