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
                var dead = new boolean[10];
                var deathPositions = new io.github.unofficialret3.cssim.engine.map.Position[10];
                int cursor = 0;
                while (!live.round().isOver()) {
                    int before = live.tick();
                    live.step();
                    assertEquals(before + 1, live.tick());
                    assertTrue(live.tick() < 2000);
                    var events = live.events().events();
                    while (cursor < events.size()) {
                        var event = events.get(cursor++);
                        if (event instanceof Damage d) {
                            int attacker = d.attacker().value() - 1;
                            int victim = d.victim().value() - 1;
                            assertFalse(dead[attacker], "a dead player cannot shoot");
                            assertFalse(dead[victim], "a corpse cannot take combat damage");
                            assertTrue(live.cone(attacker).isVisible(live.map(), live.position(attacker), live.position(victim),
                                    java.util.List.of(new io.github.unofficialret3.cssim.engine.map.StaticSightBlocker(live.map()))),
                                    "every damaging shooter must see its target");
                        }
                        if (event instanceof Kill k) {
                            int victim = k.victim().value() - 1;
                            assertFalse(dead[victim], "one death per player");
                            assertFalse(dead[k.killer().value() - 1], "killer is still alive");
                            dead[victim] = true;
                            deathPositions[victim] = live.position(victim);
                        }
                    }
                    for (int id = 0; id < 10; id++) if (dead[id]) {
                        assertEquals(deathPositions[id], live.position(id), "death marker remains at death position");
                        for (int target = 0; target < 10; target++) assertFalse(live.visible(id, target));
                    }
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
