package io.github.unofficialret3.cssim.engine.tactics;

import io.github.unofficialret3.cssim.engine.core.PlayerId;
import io.github.unofficialret3.cssim.engine.core.Side;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class CallTest {

    private static List<PlayerId> recipients() {
        return List.of(new PlayerId(1), new PlayerId(2));
    }

    @Test
    void acceptsAValidCall() {
        var call = new Call(Side.T, new PlayerId(1), 0, recipients(), 100, 105, 305, "next");

        assertEquals(0, call.revision());
        assertEquals("next", call.targetPhaseId());
    }

    @Test
    void rejectsEmptyRecipients() {
        assertThrows(IllegalArgumentException.class,
                () -> new Call(Side.T, new PlayerId(1), 0, List.of(), 100, 105, 305, "next"));
    }

    @Test
    void rejectsDuplicateRecipients() {
        assertThrows(IllegalArgumentException.class, () -> new Call(
                Side.T, new PlayerId(1), 0, List.of(new PlayerId(2), new PlayerId(2)), 100, 105, 305, "next"));
    }

    @Test
    void rejectsNegativeRevision() {
        assertThrows(IllegalArgumentException.class,
                () -> new Call(Side.T, new PlayerId(1), -1, recipients(), 100, 105, 305, "next"));
    }

    @Test
    void rejectsDeliveryTickNotAfterIssueTick() {
        assertThrows(IllegalArgumentException.class,
                () -> new Call(Side.T, new PlayerId(1), 0, recipients(), 100, 100, 305, "next"));
        assertThrows(IllegalArgumentException.class,
                () -> new Call(Side.T, new PlayerId(1), 0, recipients(), 100, 99, 305, "next"));
    }

    @Test
    void rejectsExpiryTickNotAfterDeliveryTick() {
        assertThrows(IllegalArgumentException.class,
                () -> new Call(Side.T, new PlayerId(1), 0, recipients(), 100, 105, 105, "next"));
    }

    @Test
    void rejectsBlankTargetPhaseId() {
        assertThrows(IllegalArgumentException.class,
                () -> new Call(Side.T, new PlayerId(1), 0, recipients(), 100, 105, 305, " "));
    }
}
