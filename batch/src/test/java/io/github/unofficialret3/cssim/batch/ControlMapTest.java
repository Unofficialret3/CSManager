package io.github.unofficialret3.cssim.batch;

import io.github.unofficialret3.cssim.engine.core.Side;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * End-to-end smoke coverage for the bundled {@code control_01} map (roadmap J6):
 * {@link io.github.unofficialret3.cssim.engine.map.ControlMapTest} already re-verifies
 * its geometry is exactly point-symmetric against the real loaded {@code GridMap} — this
 * class only checks that the full pipeline (bundled-resource loading, {@link Scenario}'s
 * spawn/site validation, and a real multi-round {@link BatchRunner} run) accepts the map
 * and completes cleanly on it, the same way {@link BatchRunnerTest} does for
 * {@code arena_01}. Deliberately does not assert anything about the resulting T/CT
 * winrate: a handful of rounds carries far too much sampling noise for that (D6's own
 * standard-error note), and this map's fairness claim is about geometry, not a
 * statistically underpowered spot check.
 */
class ControlMapTest {

    private static Scenario scenario() {
        return new Scenario(
                Inputs.roster("", true), Inputs.roster("", false),
                Inputs.map("control_01"), Inputs.weapons(""), "ak_47", Side.T);
    }

    @Test
    void bundledControlMapIsAcceptedByScenarioValidation() {
        // Scenario's constructor already throws if T_SPAWN/CT_SPAWN have fewer than
        // five walkable cells, or A_SITE/B_SITE are empty (see its own validation) -
        // reaching this line at all is the assertion.
        scenario();
    }

    @Test
    void tenRoundsCompleteCleanlyOnTheControlMap() {
        var report = BatchRunner.run(scenario(), 10, 42, false);

        assertEquals(10, report.rounds().size());
        assertEquals(10, report.teams().get(0).wins() + report.teams().get(1).wins());
    }
}
