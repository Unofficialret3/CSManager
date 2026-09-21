package io.github.unofficialret3.cssim.engine.igl;

import io.github.unofficialret3.cssim.engine.ai.RoleCatalogLoader;
import io.github.unofficialret3.cssim.engine.core.PlayerId;
import io.github.unofficialret3.cssim.engine.core.Rng;
import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.GridMapLoader;
import io.github.unofficialret3.cssim.engine.map.MapId;
import io.github.unofficialret3.cssim.engine.tactics.GameplanDefinition;
import io.github.unofficialret3.cssim.engine.tactics.GameplanLoader;
import io.github.unofficialret3.cssim.engine.tactics.GameplanSlot;
import io.github.unofficialret3.cssim.engine.tactics.TacticArchetype;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.*;

class TeamPlanEvaluatorTest {

    private static GameplanDefinition plan(String id, Side side, TacticArchetype... tags) {
        List<GameplanSlot> slots = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            slots.add(new GameplanSlot("", new ZoneId("A_SITE"), Optional.empty()));
        }
        return new GameplanDefinition(id, "rev-1", new MapId("arena_01"), side, id, Set.of(tags), slots);
    }

    private static Path dataDir() {
        return Path.of(System.getProperty("cssim.dataDir"));
    }

    private static GridMap arena01() {
        return GridMapLoader.load(dataDir().resolve("maps/arena_01.json"));
    }

    private static Predicate<String> roleExists() {
        var catalog = RoleCatalogLoader.load(dataDir().resolve("roles.json"));
        return catalog::contains;
    }

    private static List<PlayerId> fivePlayers() {
        return List.of(new PlayerId(1), new PlayerId(2), new PlayerId(3), new PlayerId(4), new PlayerId(5));
    }

    /** Roadmap I, P10: closes the observability gap P9d's final review flagged - every
     *  P9c test up to this point scored only inline-constructed candidates. This test
     *  loads the two real, committed CT arena_01 fixtures and proves the tendency-
     *  driven score is a real function of real data, not just of test-only fixtures:
     *  ct-default-hold's balanced 2 A_SITE/2 B_SITE split stays exactly neutral no
     *  matter what's been learned, while ct-stack-a (added in this same slice
     *  specifically because no prior real fixture had a genuine site lean) scores
     *  clearly positive against a strong A_SITE-leaning tendency. */
    @Test
    void realCommittedCtFixturesScoreCorrectlyAgainstARealisticTendency() {
        GridMap map = arena01();
        GameplanDefinition ctDefaultHold = GameplanLoader.load(dataDir().resolve("tactics/ct-default-hold.json"), map, roleExists());
        GameplanDefinition ctStackA = GameplanLoader.load(dataDir().resolve("tactics/ct-stack-a.json"), map, roleExists());
        var tendency = new SiteCommitmentTendency(Side.T, map.mapId(), 20, 0.9, 5);

        var recommendation = TeamPlanEvaluator.recommend(IglProfile.NEUTRAL, 50,
                List.of(ctDefaultHold, ctStackA), fivePlayers(), Side.CT, new Rng(1L), Optional.of(tendency));

        double ctDefaultHoldValue = 0;
        double ctStackAValue = 0;
        for (var score : recommendation.candidateScores()) {
            if (score.plan().id().equals("ct-default-hold")) ctDefaultHoldValue = score.estimatedTacticalValue();
            if (score.plan().id().equals("ct-stack-a")) ctStackAValue = score.estimatedTacticalValue();
        }
        assertEquals(0.0, ctDefaultHoldValue,
                "ct-default-hold's balanced site split must stay exactly neutral regardless of the tendency");
        assertTrue(ctStackAValue > 0.5,
                "ct-stack-a's genuine A_SITE lean must produce a clearly positive score against a strong A_SITE-leaning tendency");
    }

    @Test
    void rejectsEmptyCandidates() {
        assertThrows(IllegalArgumentException.class, () -> TeamPlanEvaluator.recommend(
                IglProfile.NEUTRAL, 50, List.of(), fivePlayers(), Side.T, new Rng(1L), Optional.empty()));
    }

    @Test
    void rejectsASideMismatchedCandidate() {
        GameplanDefinition ctPlan = plan("ct-plan", Side.CT, TacticArchetype.DEFAULT);

        assertThrows(IllegalArgumentException.class, () -> TeamPlanEvaluator.recommend(
                IglProfile.NEUTRAL, 50, List.of(ctPlan), fivePlayers(), Side.T, new Rng(1L), Optional.empty()));
    }

    @Test
    void isDeterministicForTheSameSeed() {
        GameplanDefinition planA = plan("rush-plan", Side.T, TacticArchetype.RUSH);
        GameplanDefinition planB = plan("slow-plan", Side.T, TacticArchetype.SLOW_TEMPO);
        List<GameplanDefinition> candidates = List.of(planA, planB);
        IglProfile profile = new IglProfile(List.of(TacticArchetype.RUSH), 0.0, 0.0);

        var first = TeamPlanEvaluator.recommend(profile, 30, candidates, fivePlayers(), Side.T, new Rng(42L), Optional.empty());
        var second = TeamPlanEvaluator.recommend(profile, 30, candidates, fivePlayers(), Side.T, new Rng(42L), Optional.empty());

        assertEquals(first.selected(), second.selected());
        assertEquals(first.candidateScores(), second.candidateScores());
        assertEquals(first.reasons(), second.reasons());
    }

    @Test
    void higherLeadershipPicksTheDesignatedIglsOwnTruePreferenceMoreReliably() {
        GameplanDefinition planA = plan("rush-plan", Side.T, TacticArchetype.RUSH);
        GameplanDefinition planB = plan("slow-plan", Side.T, TacticArchetype.SLOW_TEMPO);
        List<GameplanDefinition> candidates = List.of(planA, planB);
        IglProfile profile = new IglProfile(List.of(TacticArchetype.RUSH), 0.0, 0.0);
        List<PlayerId> players = fivePlayers();

        int highLeadershipCorrect = 0;
        int lowLeadershipCorrect = 0;
        for (int seed = 0; seed < 500; seed++) {
            // java.util.Random's first nextDouble() draw is nearly seed-invariant for
            // small consecutive seeds (its 48-bit LCG doesn't fully diffuse low seed
            // bits in one step) -- empirically, raw seeds 0..499 collapse the first
            // draw to about [0.72, 0.77] instead of spanning [0, 1). Since planA is
            // scored first each iteration, that would make its noise draw nearly
            // constant and starve this test's low-leadership variance. Multiplying by
            // a large odd constant decorrelates the seed before construction; Rng's
            // own sequencing and TeamPlanEvaluator's RNG-consumption order are
            // untouched.
            long mixedSeed = seed * 2654435761L;
            if (TeamPlanEvaluator.recommend(profile, 100, candidates, players, Side.T, new Rng(mixedSeed), Optional.empty())
                    .selected().equals(planA)) {
                highLeadershipCorrect++;
            }
            if (TeamPlanEvaluator.recommend(profile, 10, candidates, players, Side.T, new Rng(mixedSeed), Optional.empty())
                    .selected().equals(planA)) {
                lowLeadershipCorrect++;
            }
        }

        assertEquals(500, highLeadershipCorrect, "leadership=100 must be perfectly noise-free (deterministic ceiling)");
        int finalLowLeadershipCorrect = lowLeadershipCorrect;
        assertTrue(lowLeadershipCorrect < 450,
                () -> "low-leadership picks (" + finalLowLeadershipCorrect
                        + "/500) should be measurably less reliable (expected well under 450/500)");
    }

    @Test
    void differentStylePreferencesSelectDifferentPlansAtFullLeadership() {
        GameplanDefinition planA = plan("rush-plan", Side.T, TacticArchetype.RUSH);
        GameplanDefinition planB = plan("slow-plan", Side.T, TacticArchetype.SLOW_TEMPO);
        List<GameplanDefinition> candidates = List.of(planA, planB);
        IglProfile prefersRush = new IglProfile(List.of(TacticArchetype.RUSH), 0.0, 0.0);
        IglProfile prefersSlow = new IglProfile(List.of(TacticArchetype.SLOW_TEMPO), 0.0, 0.0);
        List<PlayerId> players = fivePlayers();

        var rushPick = TeamPlanEvaluator.recommend(prefersRush, 100, candidates, players, Side.T, new Rng(1L), Optional.empty());
        var slowPick = TeamPlanEvaluator.recommend(prefersSlow, 100, candidates, players, Side.T, new Rng(1L), Optional.empty());

        assertEquals(planA, rushPick.selected());
        assertEquals(planB, slowPick.selected());
    }

    @Test
    void reasonsIncludePreferredStyleWhenSelectedHasMaxStyleAffinity() {
        GameplanDefinition planA = plan("rush-plan", Side.T, TacticArchetype.RUSH);
        GameplanDefinition planB = plan("slow-plan", Side.T, TacticArchetype.SLOW_TEMPO);
        IglProfile prefersRush = new IglProfile(List.of(TacticArchetype.RUSH), 0.0, 0.0);

        var recommendation = TeamPlanEvaluator.recommend(prefersRush, 100, List.of(planA, planB), fivePlayers(), Side.T, new Rng(1L), Optional.empty());

        assertTrue(recommendation.reasons().contains(ReasonCode.PREFERRED_STYLE));
    }

    @Test
    void reasonsIncludeLowLeadershipBelowFiftyOnly() {
        GameplanDefinition planA = plan("rush-plan", Side.T, TacticArchetype.RUSH);

        var low = TeamPlanEvaluator.recommend(IglProfile.NEUTRAL, 30, List.of(planA), fivePlayers(), Side.T, new Rng(1L), Optional.empty());
        var high = TeamPlanEvaluator.recommend(IglProfile.NEUTRAL, 70, List.of(planA), fivePlayers(), Side.T, new Rng(1L), Optional.empty());

        assertTrue(low.reasons().contains(ReasonCode.LOW_LEADERSHIP));
        assertFalse(high.reasons().contains(ReasonCode.LOW_LEADERSHIP));
    }

    @Test
    void candidateScoresAreSortedBestFirst() {
        GameplanDefinition planA = plan("rush-plan", Side.T, TacticArchetype.RUSH);
        GameplanDefinition planB = plan("slow-plan", Side.T, TacticArchetype.SLOW_TEMPO);
        IglProfile prefersRush = new IglProfile(List.of(TacticArchetype.RUSH), 0.0, 0.0);

        var recommendation = TeamPlanEvaluator.recommend(prefersRush, 100, List.of(planA, planB), fivePlayers(), Side.T, new Rng(1L), Optional.empty());

        assertEquals(2, recommendation.candidateScores().size());
        assertTrue(recommendation.candidateScores().get(0).totalScore()
                >= recommendation.candidateScores().get(1).totalScore());
    }

    @Test
    void assignmentBindsCandidatesPositionallyToOrderedPlayers() {
        GameplanDefinition planA = plan("rush-plan", Side.T, TacticArchetype.RUSH);
        List<PlayerId> players = fivePlayers();

        var recommendation = TeamPlanEvaluator.recommend(IglProfile.NEUTRAL, 50, List.of(planA), players, Side.T, new Rng(1L), Optional.empty());

        assertEquals(players, recommendation.assignment().playerBySlot());
        assertEquals(planA, recommendation.assignment().plan());
    }

    @Test
    void reasonsIncludeNoiseInfluencedSelectionWhenNoiseFlipsTheOutcome() {
        GameplanDefinition planA = plan("rush-plan", Side.T, TacticArchetype.RUSH);
        GameplanDefinition planB = plan("slow-plan", Side.T, TacticArchetype.SLOW_TEMPO);
        IglProfile profile = new IglProfile(List.of(TacticArchetype.RUSH), 0.0, 0.0);
        List<PlayerId> players = fivePlayers();

        boolean sawNoiseInfluenced = false;
        for (int seed = 0; seed < 500; seed++) {
            var recommendation = TeamPlanEvaluator.recommend(profile, 10, List.of(planA, planB), players, Side.T, new Rng(seed * 2654435761L), Optional.empty());
            if (recommendation.reasons().contains(ReasonCode.NOISE_INFLUENCED_SELECTION)) {
                sawNoiseInfluenced = true;
                break;
            }
        }
        assertTrue(sawNoiseInfluenced, "expected at least one seed where low-leadership noise flips the noise-free-best selection");
    }

    @Test
    void reasonsNeverIncludeNoiseInfluencedSelectionAtFullLeadership() {
        GameplanDefinition planA = plan("rush-plan", Side.T, TacticArchetype.RUSH);
        GameplanDefinition planB = plan("slow-plan", Side.T, TacticArchetype.SLOW_TEMPO);
        IglProfile profile = new IglProfile(List.of(TacticArchetype.RUSH), 0.0, 0.0);
        List<PlayerId> players = fivePlayers();

        for (int seed = 0; seed < 50; seed++) {
            var recommendation = TeamPlanEvaluator.recommend(profile, 100, List.of(planA, planB), players, Side.T, new Rng(seed), Optional.empty());
            assertFalse(recommendation.reasons().contains(ReasonCode.NOISE_INFLUENCED_SELECTION));
        }
    }

    @Test
    void reasonsIncludeRiskAlignedWhenSelectedHasMinimumRiskMismatch() {
        GameplanDefinition planA = plan("rush-plan", Side.T, TacticArchetype.RUSH);
        GameplanDefinition planB = plan("slow-plan", Side.T, TacticArchetype.SLOW_TEMPO);
        IglProfile riskSeekingNoStylePref = new IglProfile(List.of(), 1.0, 0.0);

        var recommendation = TeamPlanEvaluator.recommend(riskSeekingNoStylePref, 100, List.of(planA, planB), fivePlayers(), Side.T, new Rng(1L), Optional.empty());

        assertEquals(planA, recommendation.selected());
        assertTrue(recommendation.reasons().contains(ReasonCode.RISK_ALIGNED));
    }

    @Test
    void reasonsExcludeRiskAlignedWhenSelectedDoesNotHaveMinimumRiskMismatch() {
        GameplanDefinition planA = plan("rush-plan", Side.T, TacticArchetype.RUSH);
        GameplanDefinition planB = plan("slow-plan", Side.T, TacticArchetype.SLOW_TEMPO);
        IglProfile prefersRush = new IglProfile(List.of(TacticArchetype.RUSH), 0.0, 0.0);

        var recommendation = TeamPlanEvaluator.recommend(prefersRush, 100, List.of(planA, planB), fivePlayers(), Side.T, new Rng(1L), Optional.empty());

        assertEquals(planA, recommendation.selected());
        assertFalse(recommendation.reasons().contains(ReasonCode.RISK_ALIGNED));
    }

    @Test
    void recommendDoesNotMutateItsInputLists() {
        GameplanDefinition planA = plan("rush-plan", Side.T, TacticArchetype.RUSH);
        List<GameplanDefinition> candidates = new java.util.ArrayList<>(List.of(planA));
        List<PlayerId> players = new java.util.ArrayList<>(fivePlayers());
        List<GameplanDefinition> candidatesSnapshot = List.copyOf(candidates);
        List<PlayerId> playersSnapshot = List.copyOf(players);

        TeamPlanEvaluator.recommend(IglProfile.NEUTRAL, 50, candidates, players, Side.T, new Rng(1L), Optional.empty());

        assertEquals(candidatesSnapshot, candidates);
        assertEquals(playersSnapshot, players);
    }

    private static GameplanDefinition fiveSlotPlanForSide(String id, MapId map, Side side, String zone) {
        List<GameplanSlot> slots = new java.util.ArrayList<>();
        for (int i = 0; i < 5; i++) slots.add(new GameplanSlot("", new ZoneId(zone), java.util.Optional.empty()));
        return new GameplanDefinition(id, "rev-1", map, side, id, java.util.Set.of(TacticArchetype.DEFAULT), slots);
    }

    @Test
    void anEmptyOpponentTendencyLeavesEstimatedTacticalValueAtZero() {
        MapId map = new MapId("arena_01");
        GameplanDefinition candidate = fiveSlotPlanForSide("a-anchor", map, Side.CT, "A_SITE");
        var recommendation = TeamPlanEvaluator.recommend(IglProfile.NEUTRAL, 50,
                List.of(candidate), List.of(new PlayerId(1), new PlayerId(2), new PlayerId(3), new PlayerId(4), new PlayerId(5)),
                Side.CT, new Rng(1L), java.util.Optional.empty());

        assertEquals(0.0, recommendation.candidateScores().get(0).estimatedTacticalValue());
    }

    @Test
    void aStrongOpponentASiteLeanProducesAPositiveValueForAnASiteAnchoringCandidate() {
        MapId map = new MapId("arena_01");
        GameplanDefinition anchorsA = fiveSlotPlanForSide("a-anchor", map, Side.CT, "A_SITE");
        var tendency = new SiteCommitmentTendency(Side.T, map, 20, 0.9, 5);

        var recommendation = TeamPlanEvaluator.recommend(IglProfile.NEUTRAL, 50,
                List.of(anchorsA), List.of(new PlayerId(1), new PlayerId(2), new PlayerId(3), new PlayerId(4), new PlayerId(5)),
                Side.CT, new Rng(1L), java.util.Optional.of(tendency));

        assertTrue(recommendation.candidateScores().get(0).estimatedTacticalValue() > 0);
    }

    @Test
    void theSameOpponentLeanProducesANegativeValueForABSiteAnchoringCandidate() {
        MapId map = new MapId("arena_01");
        GameplanDefinition anchorsB = fiveSlotPlanForSide("b-anchor", map, Side.CT, "B_SITE");
        var tendency = new SiteCommitmentTendency(Side.T, map, 20, 0.9, 5);

        var recommendation = TeamPlanEvaluator.recommend(IglProfile.NEUTRAL, 50,
                List.of(anchorsB), List.of(new PlayerId(1), new PlayerId(2), new PlayerId(3), new PlayerId(4), new PlayerId(5)),
                Side.CT, new Rng(1L), java.util.Optional.of(tendency));

        assertTrue(recommendation.candidateScores().get(0).estimatedTacticalValue() < 0);
    }

    @Test
    void lowerSupportProducesASmallerMagnitudeThanHigherSupport() {
        MapId map = new MapId("arena_01");
        GameplanDefinition anchorsA = fiveSlotPlanForSide("a-anchor", map, Side.CT, "A_SITE");
        var lowSupport = new SiteCommitmentTendency(Side.T, map, 2, 0.9, 1);
        var highSupport = new SiteCommitmentTendency(Side.T, map, 18, 0.9, 17);

        var lowResult = TeamPlanEvaluator.recommend(IglProfile.NEUTRAL, 50,
                List.of(anchorsA), List.of(new PlayerId(1), new PlayerId(2), new PlayerId(3), new PlayerId(4), new PlayerId(5)),
                Side.CT, new Rng(1L), java.util.Optional.of(lowSupport));
        var highResult = TeamPlanEvaluator.recommend(IglProfile.NEUTRAL, 50,
                List.of(anchorsA), List.of(new PlayerId(1), new PlayerId(2), new PlayerId(3), new PlayerId(4), new PlayerId(5)),
                Side.CT, new Rng(1L), java.util.Optional.of(highSupport));

        assertTrue(lowResult.candidateScores().get(0).estimatedTacticalValue()
                < highResult.candidateScores().get(0).estimatedTacticalValue());
    }

    @Test
    void aCandidateWithNoSiteTargetingSlotsGetsZeroRegardlessOfTendency() {
        MapId map = new MapId("arena_01");
        GameplanDefinition midOnly = fiveSlotPlanForSide("mid-only", map, Side.CT, "MID");
        var tendency = new SiteCommitmentTendency(Side.T, map, 20, 0.9, 5);

        var recommendation = TeamPlanEvaluator.recommend(IglProfile.NEUTRAL, 50,
                List.of(midOnly), List.of(new PlayerId(1), new PlayerId(2), new PlayerId(3), new PlayerId(4), new PlayerId(5)),
                Side.CT, new Rng(1L), java.util.Optional.of(tendency));

        assertEquals(0.0, recommendation.candidateScores().get(0).estimatedTacticalValue());
    }

    @Test
    void rejectsATendencyThatObservesTheSideBeingScored() {
        MapId map = new MapId("arena_01");
        GameplanDefinition candidate = fiveSlotPlanForSide("a-anchor", map, Side.T, "A_SITE");
        var tendency = new SiteCommitmentTendency(Side.T, map, 20, 0.9, 5);

        assertThrows(IllegalArgumentException.class, () -> TeamPlanEvaluator.recommend(IglProfile.NEUTRAL, 50,
                List.of(candidate), List.of(new PlayerId(1), new PlayerId(2), new PlayerId(3), new PlayerId(4), new PlayerId(5)),
                Side.T, new Rng(1L), java.util.Optional.of(tendency)));
    }

    @Test
    void rejectsATendencyFromADifferentMap() {
        MapId map = new MapId("arena_01");
        GameplanDefinition candidate = fiveSlotPlanForSide("a-anchor", map, Side.CT, "A_SITE");
        var tendency = new SiteCommitmentTendency(Side.T, new MapId("control_01"), 20, 0.9, 5);

        assertThrows(IllegalArgumentException.class, () -> TeamPlanEvaluator.recommend(IglProfile.NEUTRAL, 50,
                List.of(candidate), List.of(new PlayerId(1), new PlayerId(2), new PlayerId(3), new PlayerId(4), new PlayerId(5)),
                Side.CT, new Rng(1L), java.util.Optional.of(tendency)));
    }
}
