package io.github.unofficialret3.cssim.engine.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertThrows;

class RoundDecisionViewTest {

    @Test
    void rejectsNullSide() {
        assertThrows(NullPointerException.class, () -> new RoundDecisionView(null, 0));
    }
}
