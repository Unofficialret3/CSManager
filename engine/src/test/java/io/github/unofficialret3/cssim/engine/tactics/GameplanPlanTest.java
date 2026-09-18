package io.github.unofficialret3.cssim.engine.tactics;

import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.map.MapId;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class GameplanPlanTest {

    private static GameplanDefinition definition(String id, Side side) {
        List<GameplanSlot> slots = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            slots.add(new GameplanSlot("", new ZoneId("A_SITE"), Optional.empty()));
        }
        return new GameplanDefinition(id, "rev-1", new MapId("arena_01"), side, id, Set.of(TacticArchetype.DEFAULT), slots);
    }

    private static GameplanPhase phase(String id, Side side, List<PhaseTransition> transitions) {
        return new GameplanPhase(id, definition(id, side), transitions);
    }

    @Test
    void acceptsAValidSinglePhasePlan() {
        var plan = new GameplanPlan("p", "rev-1", new MapId("arena_01"), Side.T, "Plan",
                List.of(phase("start", Side.T, List.of())), "start");

        assertEquals("start", plan.startPhaseId());
        assertEquals(1, plan.phases().size());
    }

    @Test
    void acceptsAValidMultiPhasePlanWithATransition() {
        var transition = new PhaseTransition("end", new ElapsedRoundTicksAtLeast(50), TransitionKind.PRE_AGREED);
        var plan = new GameplanPlan("p", "rev-1", new MapId("arena_01"), Side.T, "Plan",
                List.of(phase("start", Side.T, List.of(transition)), phase("end", Side.T, List.of())), "start");

        assertEquals(2, plan.phases().size());
    }

    @Test
    void rejectsMoreThanMaxPhases() {
        List<GameplanPhase> phases = new ArrayList<>();
        for (int i = 0; i < GameplanPlan.MAX_PHASES + 1; i++) {
            phases.add(phase("p" + i, Side.T, List.of()));
        }
        assertThrows(IllegalArgumentException.class, () -> new GameplanPlan(
                "p", "rev-1", new MapId("arena_01"), Side.T, "Plan", phases, "p0"));
    }

    @Test
    void rejectsDuplicatePhaseIds() {
        assertThrows(IllegalArgumentException.class, () -> new GameplanPlan(
                "p", "rev-1", new MapId("arena_01"), Side.T, "Plan",
                List.of(phase("dup", Side.T, List.of()), phase("dup", Side.T, List.of())), "dup"));
    }

    @Test
    void rejectsUnknownStartPhaseId() {
        assertThrows(IllegalArgumentException.class, () -> new GameplanPlan(
                "p", "rev-1", new MapId("arena_01"), Side.T, "Plan",
                List.of(phase("start", Side.T, List.of())), "nonexistent"));
    }

    @Test
    void rejectsATransitionToAnUnknownPhase() {
        var transition = new PhaseTransition("nonexistent", new ElapsedRoundTicksAtLeast(50), TransitionKind.PRE_AGREED);
        assertThrows(IllegalArgumentException.class, () -> new GameplanPlan(
                "p", "rev-1", new MapId("arena_01"), Side.T, "Plan",
                List.of(phase("start", Side.T, List.of(transition))), "start"));
    }

    @Test
    void rejectsAPhaseWhoseDefinitionSideDoesNotMatch() {
        assertThrows(IllegalArgumentException.class, () -> new GameplanPlan(
                "p", "rev-1", new MapId("arena_01"), Side.T, "Plan",
                List.of(phase("start", Side.CT, List.of())), "start"));
    }

    @Test
    void rejectsAPhaseWhoseDefinitionMapDoesNotMatch() {
        var wrongMapDefinition = new GameplanDefinition("start", "rev-1", new MapId("control_01"), Side.T, "start",
                Set.of(TacticArchetype.DEFAULT), definition("start", Side.T).slots());
        assertThrows(IllegalArgumentException.class, () -> new GameplanPlan(
                "p", "rev-1", new MapId("arena_01"), Side.T, "Plan",
                List.of(new GameplanPhase("start", wrongMapDefinition, List.of())), "start"));
    }

    @Test
    void phasesMayCycleBackToAnEarlierPhase() {
        var toEnd = new PhaseTransition("end", new ElapsedRoundTicksAtLeast(50), TransitionKind.PRE_AGREED);
        var backToStart = new PhaseTransition("start", new ElapsedRoundTicksAtLeast(50), TransitionKind.PRE_AGREED);
        var plan = new GameplanPlan("p", "rev-1", new MapId("arena_01"), Side.T, "Plan",
                List.of(phase("start", Side.T, List.of(toEnd)), phase("end", Side.T, List.of(backToStart))), "start");

        assertEquals(2, plan.phases().size());
    }
}
