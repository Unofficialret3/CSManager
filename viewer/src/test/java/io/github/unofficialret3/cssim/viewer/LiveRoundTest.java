package io.github.unofficialret3.cssim.viewer;

import io.github.unofficialret3.cssim.batch.*;
import io.github.unofficialret3.cssim.engine.core.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Headless integration coverage for live stepping and batch parity. */
class LiveRoundTest {
    /** Prevents UI cadence or duplicated completion events from changing a replay. */
    @Test
    void liveRoundsMatchBatchAndKeepCompleteRosters() throws Exception {
        for (String map : new String[]{"arena_01", "control_01"}) {
            var scenario = new Scenario(Inputs.roster("", true), Inputs.roster("", false),
                    Inputs.map(map), Inputs.weapons(""), "ak_47", Side.T);
            for (long seed = 40; seed < 44; seed++) {
                var live = new LiveRound(scenario, seed);
                assertEquals(0, live.tick());
                assertEquals(scenario.a().players().getFirst().name(), live.name(0));
                while (!live.round().isOver()) {
                    int before = live.tick();
                    live.step();
                    assertEquals(before + 1, live.tick());
                    assertTrue(live.tick() < 2000);
                }
                String hash = live.events().contentHash();
                live.step();
                live.finish();
                assertEquals(hash, live.events().contentHash());
                assertEquals(1, live.events().events().stream().filter(RoundEnded.class::isInstance).count());
                assertEquals(10, live.round().players().size());
                for (int id = 0; id < 10; id++) {
                    var p = live.player(id);
                    assertTrue(p.health() >= 0 && p.health() <= 100);
                    if (!p.alive()) {
                        assertEquals(0, p.health());
                        assertEquals("—", live.weapon(id));
                        assertFalse(live.visible(id, (id + 1) % 10));
                    }
                }
                BatchRunner.runWithEvents(scenario, 1, seed,
                        (index, actualSeed, events) -> assertEquals(hash, events.contentHash()));
            }
        }
    }
}
