package io.github.unofficialret3.cssim.engine.core;

import io.github.unofficialret3.cssim.engine.map.MapId;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

/**
 * A5: same seed run twice must produce byte-identical output (roadmap 1.1/1.3), checked
 * here as equal {@link EventStream#contentHash()} values over a full run — not just
 * eyeballing a few fields, and not relying on {@link EngineTest}'s narrower RNG-sequence
 * check, which doesn't exercise the event stream at all.
 */
class DeterminismTest {

    private static final int TICK_COUNT = 100;

    private static String runAndHash(long seed) {
        Engine engine = new Engine(new MatchSetup(new MapId("arena_01")), seed);
        for (int i = 0; i < TICK_COUNT; i++) {
            engine.advanceOneTick();
        }
        return engine.state().eventStream().contentHash();
    }

    @Test
    void sameSeedTwiceProducesSameEventHash() {
        assertEquals(runAndHash(42L), runAndHash(42L));
    }

    @Test
    void differentEventCountsProduceDifferentEventHash() {
        // Sanity check on contentHash() itself: catches a hash that's accidentally
        // constant (e.g. ignores its input) rather than a real determinism regression.
        // Not "different seed" - Tick is the only event today and doesn't depend on the
        // seed at all, so that comparison would be meaningless until Block C adds
        // RNG-driven events.
        Engine shortRun = new Engine(new MatchSetup(new MapId("arena_01")), 42L);
        shortRun.advanceOneTick();

        Engine longRun = new Engine(new MatchSetup(new MapId("arena_01")), 42L);
        longRun.advanceOneTick();
        longRun.advanceOneTick();

        assertNotEquals(
                shortRun.state().eventStream().contentHash(),
                longRun.state().eventStream().contentHash());
    }
}
