package io.github.unofficialret3.cssim.batch;

import io.github.unofficialret3.cssim.engine.core.Attributes;
import io.github.unofficialret3.cssim.engine.core.Disposition;
import io.github.unofficialret3.cssim.engine.core.PlayerId;
import io.github.unofficialret3.cssim.engine.core.Rng;
import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.igl.IglProfile;
import io.github.unofficialret3.cssim.engine.igl.SiteCommitmentTendency;
import io.github.unofficialret3.cssim.engine.igl.SiteCommitmentTracker;
import io.github.unofficialret3.cssim.engine.igl.TeamPlanEvaluator;
import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.MapId;
import io.github.unofficialret3.cssim.engine.tactics.GameplanDefinition;
import io.github.unofficialret3.cssim.engine.tactics.GameplanLoader;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class SequenceRunnerTest {

    private static Roster designatedIglRoster(String iglName, double adaptability) {
        var igl = new Roster.Member(iglName, new Attributes(50, 50, 50, 50, 50, 50, 50, 50, 50),
                Disposition.NEUTRAL, "", "", new IglProfile(List.of(), 0.0, adaptability));
        var members = new java.util.ArrayList<Roster.Member>();
        members.add(igl);
        for (int i = 2; i <= 5; i++) members.add(new Roster.Member("p" + i, Attributes.AVERAGE));
        return new Roster("Team B", members, iglName);
    }

    /** Only Side.T can ever produce a BombPlanted observation (RoundState.startPlant
     *  requires a T planter), so the designated IGL doing the tracking must be on
     *  Side.CT - team A stays the bundled default (no IGL, plays T), team B is the
     *  observing IGL's roster (plays CT). */
    private static Scenario scenarioWithCtObservingIgl() {
        GridMap map = Inputs.map("arena_01");
        Roster a = Inputs.roster("", true);
        Roster b = designatedIglRoster("igl", 0.6);
        return new Scenario(a, b, map, Inputs.weapons(""), "ak_47", Side.T);
    }

    @Test
    void runsTheRequestedNumberOfRoundsInOrder() {
        Scenario scenario = scenarioWithCtObservingIgl();
        var starting = SiteCommitmentTendency.initial(Side.T, scenario.map().mapId());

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
        Scenario scenario = scenarioWithCtObservingIgl();
        var starting = SiteCommitmentTendency.initial(Side.T, scenario.map().mapId());

        // Seed 31 (round index 1 of this call) is a known-reproducible hit against the
        // scenarioWithCtObservingIgl fixture exactly as written above (team A's bundled
        // default attributes and team B's all-50/AVERAGE attributes both included) - it
        // produces a real BombPlanted(A_SITE) observation, guaranteeing the "present"
        // branch below is actually exercised. Re-run the search if this fixture, or
        // engine combat/AI, changes. (Re-tuned for roadmap §2.1-C spatial destination
        // realization: a 1..200 search now hits 59/72/77/85/120/154/172/187/190; the
        // prior hit 31 became a miss. The pre-change baseline hit 6/200 seeds, so the
        // plant rate did not collapse. Re-tuned again for roadmap §2.1-D route policy: the
        // same search now hits 22/25/74/85/96/113/118/127/130/153/174/196, 59 a miss;
        // 12/200, so the plant rate did not collapse either. Re-tuned again for roadmap §2.1-E
        // route-aware facing: the same search now hits 6/11/24/31/38/67/72/85/92/99/113/117/
        // 136/160/174/176/179/185/193/198/200, 22 a miss; 21/200. Re-tuned again for the
        // §2.1-E strong-evidence interrupt fix (fix round 1): the same search now hits
        // 6/31/38/55/67/72/92/99/113/136/174/176/185/193, 24 and 85 misses; 14/200.)
        var report = SequenceRunner.run(scenario, starting, 2, 30L);
        assertTrue(report.rounds().get(1).observedSite().isPresent(), "seed 31 must exercise the observed branch");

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
        Scenario scenario = scenarioWithCtObservingIgl();
        var starting = SiteCommitmentTendency.initial(Side.T, scenario.map().mapId());

        // Seeds 122 and 178 are known-reproducible against the scenarioWithCtObservingIgl
        // fixture exactly as written above: round 0 of a fresh SequenceRunner.run call
        // using either seed produces a real BombPlanted(A_SITE) - found via a one-time
        // seed search, same convention as ViewerSmokeCheck's own "seed 374 is a known,
        // reproducible timeline" comment. (Re-tuned once already, for Task 24's dead-IGL
        // relay draw shifting the RNG-consumption order; the prior known-hit seeds were
        // 31 and 104; re-tuned again for roadmap §2.1-C spatial destination realization,
        // from 122/178 to 59/72, for roadmap §2.1-D route policy to 22/25, and for roadmap
        // §2.1-E route-aware facing to 24/31, and for its strong-evidence interrupt fix to
        // 31/38.) Re-run the search if this fixture, or engine combat/AI, changes.
        var first = SequenceRunner.run(scenario, starting, 1, 31L);
        assertTrue(first.rounds().get(0).observedSite().isPresent(), "seed 31 must produce a real observation");
        assertEquals(0, first.finalTendency().lastUpdatedRound());

        var second = SequenceRunner.run(scenario, first.finalTendency(), 1, 38L);
        assertTrue(second.rounds().get(0).observedSite().isPresent(), "seed 38 must produce a real observation");
        assertEquals(1, second.finalTendency().lastUpdatedRound(),
                "round index must continue from the prior run's lastUpdatedRound, not reset to this run's own loop-local index");
    }

    @Test
    void rejectsRoundCountBelowOne() {
        Scenario scenario = scenarioWithCtObservingIgl();
        var starting = SiteCommitmentTendency.initial(Side.T, scenario.map().mapId());

        assertThrows(IllegalArgumentException.class, () -> SequenceRunner.run(scenario, starting, 0, 1L));
    }

    @Test
    void rejectsAnObservingSideWithNoDesignatedIgl() {
        GridMap map = Inputs.map("arena_01");
        Scenario scenario = new Scenario(Inputs.roster("", true), Inputs.roster("", false), map,
                Inputs.weapons(""), "ak_47", Side.T);
        var starting = SiteCommitmentTendency.initial(Side.T, map.mapId());

        assertThrows(IllegalArgumentException.class, () -> SequenceRunner.run(scenario, starting, 1, 1L));
    }

    @Test
    void rejectsAMismatchedMap() {
        Scenario scenario = scenarioWithCtObservingIgl();
        var starting = SiteCommitmentTendency.initial(Side.T, new MapId("control_01"));

        assertThrows(IllegalArgumentException.class, () -> SequenceRunner.run(scenario, starting, 1, 1L));
    }

    /** Only Side.T can ever plant (RoundState.startPlant requires a T planter), so a
     *  tendency claiming to observe Side.CT can never be filled from real rounds. */
    @Test
    void rejectsAnObservedSideOtherThanT() {
        Scenario scenario = scenarioWithCtObservingIgl();
        var starting = SiteCommitmentTendency.initial(Side.CT, scenario.map().mapId());

        assertThrows(IllegalArgumentException.class, () -> SequenceRunner.run(scenario, starting, 1, 1L));
    }

    /** Roadmap I, P10 (adversarial): makes a documented hazard visible rather than
     *  leaving it an unverified claim. `run`'s own Javadoc says a resuming caller must
     *  advance {@code seed} by at least the prior call's {@code roundCount}; this test
     *  confirms what actually happens when a caller doesn't - the exact same round
     *  replays and folds in as a second, independent-looking observation. Flagged by
     *  P9b's final review as the one real seed-related hazard (distinct from the
     *  correlation concern that review measured and cleared).
     *  <p>Seed 72 is a known-reproducible A_SITE hit against the scenarioWithCtObservingIgl
     *  fixture exactly as written above - found via the same one-time seed search as this
     *  file's other tests. (Re-tuned for Task 24's dead-IGL relay draw shifting the
     *  RNG-consumption order, 31 -> 33, and again for roadmap §2.1-C spatial destination
     *  realization, 33 -> 77, for roadmap §2.1-D route policy, 77 -> 74, and for roadmap
     *  §2.1-E route-aware facing, 74 -> 72.) Re-run the search if this fixture, or engine combat/AI,
     *  changes. */
    @Test
    void overlappingSeedRangesReplayIdenticalRoundsAndDoubleCountTheSameObservation() {
        Scenario scenario = scenarioWithCtObservingIgl();
        var starting = SiteCommitmentTendency.initial(Side.T, scenario.map().mapId());

        var first = SequenceRunner.run(scenario, starting, 1, 72L);
        assertTrue(first.rounds().get(0).observedSite().isPresent(), "seed 72 must produce a real observation");
        var overlapping = SequenceRunner.run(scenario, first.finalTendency(), 1, 72L);

        assertEquals(first.rounds().get(0).observedSite(), overlapping.rounds().get(0).observedSite(),
                "replaying the identical seed against the identical scenario must reproduce the identical observation");
        assertEquals(2, overlapping.finalTendency().opportunities(),
                "the replayed round is folded in as a second observation - opportunities double-counts one underlying round");
    }

    /** Roadmap I, P10: the real end-to-end closing proof - accumulated learning from
     *  real simulated rounds (via known-hit seeds, same as this file's other tests),
     *  scored against the two real committed CT arena_01 fixtures (ct-default-hold,
     *  neutral; ct-stack-a, added in this same slice with a genuine A_SITE lean).
     *  Neither half alone was provable against real data before this slice. */
    @Test
    void realAccumulatedLearningProducesARealPositiveScoreForTheRealLeaningFixture() {
        Scenario scenario = scenarioWithCtObservingIgl();
        var starting = SiteCommitmentTendency.initial(Side.T, scenario.map().mapId());

        // Seeds 85, 120 and 154 are known-reproducible A_SITE hits against this exact
        // fixture (same seed search this file's other tests already document; re-tuned
        // for roadmap §2.1-C spatial destination realization from 31/104/150). After the
        // roadmap §2.1-D route policy only 85 of these is still a single-round hit; the
        // assertions below need at least one real observation, which it provides. After the
        // §2.1-E strong-evidence interrupt fix 85 is a miss too, so the first seed is now
        // 67, a hit in the same search (120 and 154 remain misses).
        var report = SequenceRunner.run(scenario, starting, 1, 67L);
        report = SequenceRunner.run(scenario, report.finalTendency(), 1, 120L);
        report = SequenceRunner.run(scenario, report.finalTendency(), 1, 154L);
        var learned = report.finalTendency();
        assertTrue(learned.opportunities() > 0, "real simulated rounds must have produced at least one observation");
        assertNotEquals(SiteCommitmentTendency.NEUTRAL_PRIOR, learned.aSiteEstimate(),
                "real observations must move the estimate away from the neutral prior");

        GridMap map = scenario.map();
        Path tacticsDir = Path.of(System.getProperty("cssim.dataDir")).resolve("tactics");
        GameplanDefinition ctDefaultHold = GameplanLoader.load(tacticsDir.resolve("ct-default-hold.json"), map, Inputs.roles()::contains);
        GameplanDefinition ctStackA = GameplanLoader.load(tacticsDir.resolve("ct-stack-a.json"), map, Inputs.roles()::contains);
        List<PlayerId> ctPlayers = List.of(new PlayerId(6), new PlayerId(7), new PlayerId(8), new PlayerId(9), new PlayerId(10));

        var recommendation = TeamPlanEvaluator.recommend(IglProfile.NEUTRAL, 50,
                List.of(ctDefaultHold, ctStackA), ctPlayers, Side.CT, new Rng(1L), Optional.of(learned));

        // Feed that learned state through the actual next-round barrier, not merely
        // the evaluator. Leadership 100 isolates the feedback from selection noise.
        var members = scenario.b().players().stream().map(p -> new Roster.Member(p.name(),
                new Attributes(50,50,50,50,50,50,50,50,100),p.disposition(),p.role(),p.zone(),p.iglProfile())).toList();
        var configured = new Scenario(scenario.a(),new Roster(scenario.b().name(),members,scenario.b().iglName()),
                map,scenario.weapons(),scenario.weaponId(),scenario.aSide(),scenario.aiWeights(),List.of(ctDefaultHold,ctStackA));
        var cold = SequenceRunner.run(configured,starting,1,2100100L);
        var warm = SequenceRunner.run(configured,learned,1,2100100L);
        assertEquals(Optional.of("ct-default-hold"),cold.rounds().getFirst().selectedCtPlan());
        assertEquals(Optional.of("ct-stack-a"),warm.rounds().getFirst().selectedCtPlan());

        double ctDefaultHoldValue = 0;
        double ctStackAValue = 0;
        for (var score : recommendation.candidateScores()) {
            if (score.plan().id().equals("ct-default-hold")) ctDefaultHoldValue = score.estimatedTacticalValue();
            if (score.plan().id().equals("ct-stack-a")) ctStackAValue = score.estimatedTacticalValue();
        }
        assertEquals(0.0, ctDefaultHoldValue, "the balanced real fixture must stay exactly neutral");
        assertTrue(ctStackAValue > 0.0,
                "real accumulated learning (all observed hits were A_SITE) must produce a real, positive score "
                        + "for the real fixture with a genuine A_SITE lean");
    }
}
