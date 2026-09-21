package io.github.unofficialret3.cssim.batch;

import io.github.unofficialret3.cssim.engine.core.Attributes;
import io.github.unofficialret3.cssim.engine.core.Disposition;
import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.igl.IglProfile;
import io.github.unofficialret3.cssim.engine.igl.SiteCommitmentTendency;
import io.github.unofficialret3.cssim.engine.igl.SiteCommitmentTracker;
import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.MapId;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SequenceRunnerTest {

    private static Roster designatedIglRoster(String iglName, double adaptability) {
        var igl = new Roster.Member(iglName, new Attributes(50, 50, 50, 50, 50, 50, 50, 50, 50),
                Disposition.NEUTRAL, "", "", new IglProfile(List.of(), 0.0, adaptability));
        var members = new java.util.ArrayList<Roster.Member>();
        members.add(igl);
        for (int i = 2; i <= 5; i++) members.add(new Roster.Member("p" + i, Attributes.AVERAGE));
        return new Roster("Team A", members, iglName);
    }

    private static Scenario scenarioWithObservingSideT() {
        GridMap map = Inputs.map("arena_01");
        Roster a = designatedIglRoster("igl", 0.6);
        Roster b = Inputs.roster("", false);
        return new Scenario(a, b, map, Inputs.weapons(""), "ak_47", Side.T);
    }

    @Test
    void runsTheRequestedNumberOfRoundsInOrder() {
        Scenario scenario = scenarioWithObservingSideT();
        var starting = SiteCommitmentTendency.initial(Side.CT, scenario.map().mapId());

        var report = SequenceRunner.run(scenario, starting, 3, 100L);

        assertEquals(3, report.rounds().size());
        for (int i = 0; i < 3; i++) {
            assertEquals(i, report.rounds().get(i).roundIndex());
            assertEquals(100L + i, report.rounds().get(i).seed());
        }
        assertEquals(report.rounds().get(2).tendencyAfter(), report.finalTendency());
    }

    @Test
    void tendencyOnlyChangesOnRoundsWithAnObservedSite() {
        Scenario scenario = scenarioWithObservingSideT();
        var starting = SiteCommitmentTendency.initial(Side.CT, scenario.map().mapId());

        var report = SequenceRunner.run(scenario, starting, 5, 200L);

        SiteCommitmentTendency previous = starting;
        for (var round : report.rounds()) {
            if (round.observedSite().isEmpty()) {
                assertEquals(previous, round.tendencyAfter(),
                        "a no-observation round must not change the tendency");
            } else {
                var expected = SiteCommitmentTracker.observe(previous, round.observedSite().get(),
                        0.6, previous.lastUpdatedRound() + 1);
                assertEquals(expected, round.tendencyAfter());
            }
            previous = round.tendencyAfter();
        }
    }

    @Test
    void resumingASequenceContinuesRoundIndexingWithoutThrowing() {
        Scenario scenario = scenarioWithObservingSideT();
        var starting = SiteCommitmentTendency.initial(Side.CT, scenario.map().mapId());

        var first = SequenceRunner.run(scenario, starting, 4, 300L);
        var second = SequenceRunner.run(scenario, first.finalTendency(), 4, 400L);

        assertEquals(4, second.rounds().size());
        assertTrue(second.finalTendency().lastUpdatedRound() >= first.finalTendency().lastUpdatedRound());
    }

    @Test
    void rejectsRoundCountBelowOne() {
        Scenario scenario = scenarioWithObservingSideT();
        var starting = SiteCommitmentTendency.initial(Side.CT, scenario.map().mapId());

        assertThrows(IllegalArgumentException.class, () -> SequenceRunner.run(scenario, starting, 0, 1L));
    }

    @Test
    void rejectsAnObservingSideWithNoDesignatedIgl() {
        GridMap map = Inputs.map("arena_01");
        Scenario scenario = new Scenario(Inputs.roster("", true), Inputs.roster("", false), map,
                Inputs.weapons(""), "ak_47", Side.T);
        var starting = SiteCommitmentTendency.initial(Side.CT, map.mapId());

        assertThrows(IllegalArgumentException.class, () -> SequenceRunner.run(scenario, starting, 1, 1L));
    }

    @Test
    void rejectsAMismatchedMap() {
        Scenario scenario = scenarioWithObservingSideT();
        var starting = SiteCommitmentTendency.initial(Side.CT, new MapId("control_01"));

        assertThrows(IllegalArgumentException.class, () -> SequenceRunner.run(scenario, starting, 1, 1L));
    }
}
