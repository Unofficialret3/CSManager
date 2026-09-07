package io.github.unofficialret3.cssim.engine.core;

import io.github.unofficialret3.cssim.engine.map.MapId;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class EngineTest {

    private static MatchSetup setup() {
        return new MatchSetup(new MapId("test_map"));
    }

    @Test
    void advanceOneTickIncrementsTickIndexByOneEachExternalCall() {
        Engine engine = new Engine(setup(), 1L);

        for (int expected = 1; expected <= 5; expected++) {
            engine.advanceOneTick();
            assertEquals(expected, engine.state().tickIndex());
        }
    }

    @Test
    void sameSeedProducesSameRngSequence() {
        Engine a = new Engine(setup(), 42L);
        Engine b = new Engine(setup(), 42L);

        for (int i = 0; i < 10; i++) {
            a.advanceOneTick();
            b.advanceOneTick();
            assertEquals(a.state().rng().nextDouble(), b.state().rng().nextDouble());
        }
    }

    @Test
    void advanceOneTickEmitsOneTickEventPerCallInOrder() {
        Engine engine = new Engine(setup(), 1L);

        engine.advanceOneTick();
        engine.advanceOneTick();
        engine.advanceOneTick();

        assertEquals(
                List.of(new Tick(1), new Tick(2), new Tick(3)),
                engine.state().eventStream().events());
    }
}
