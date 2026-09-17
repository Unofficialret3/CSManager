package io.github.unofficialret3.cssim.engine.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertThrows;

class AcceptedInputTest {

    @Test
    void rejectsNullSideOrDecision() {
        assertThrows(NullPointerException.class, () -> new AcceptedInput(0, null, new Acknowledge()));
        assertThrows(NullPointerException.class, () -> new AcceptedInput(0, Side.T, null));
    }
}
