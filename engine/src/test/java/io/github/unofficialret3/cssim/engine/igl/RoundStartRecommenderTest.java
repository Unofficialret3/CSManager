package io.github.unofficialret3.cssim.engine.igl;

import io.github.unofficialret3.cssim.engine.core.PlayerId;
import io.github.unofficialret3.cssim.engine.core.Rng;
import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.map.MapId;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import io.github.unofficialret3.cssim.engine.tactics.GameplanDefinition;
import io.github.unofficialret3.cssim.engine.tactics.GameplanSlot;
import io.github.unofficialret3.cssim.engine.tactics.TacticArchetype;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RoundStartRecommenderTest {

    private static GameplanDefinition plan(String id, Side side, TacticArchetype... tags) {
        List<GameplanSlot> slots = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            slots.add(new GameplanSlot("", new ZoneId("MID"), Optional.empty()));
        }
        return new GameplanDefinition(id, "rev-1", new MapId("arena_01"), side, id, Set.of(tags), slots);
    }

    private static List<PlayerId> fivePlayers(int startId) {
        List<PlayerId> players = new ArrayList<>();
        for (int i = 0; i < 5; i++) players.add(new PlayerId(startId + i));
        return players;
    }

    @Test
    void bothSidesPresentReturnBothRecommendationsDeterministically() {
        var tInput = new RoundStartRecommender.SideInput(IglProfile.NEUTRAL, 50.0,
                List.of(plan("t-a", Side.T), plan("t-b", Side.T)), fivePlayers(1), Optional.empty());
        var ctInput = new RoundStartRecommender.SideInput(IglProfile.NEUTRAL, 50.0,
                List.of(plan("ct-a", Side.CT), plan("ct-b", Side.CT)), fivePlayers(6), Optional.empty());
        Map<Side, RoundStartRecommender.SideInput> perSide = Map.of(Side.T, tInput, Side.CT, ctInput);

        Map<Side, Recommendation> first = RoundStartRecommender.recommend(perSide, new Rng(42L));
        Map<Side, Recommendation> second = RoundStartRecommender.recommend(perSide, new Rng(42L));

        assertEquals(2, first.size());
        assertTrue(first.containsKey(Side.T));
        assertTrue(first.containsKey(Side.CT));
        assertEquals(first.get(Side.T).selected().id(), second.get(Side.T).selected().id());
        assertEquals(first.get(Side.CT).selected().id(), second.get(Side.CT).selected().id());
    }

    @Test
    void onlyOneSidePresentReturnsOnlyThatSidesRecommendation() {
        var tInput = new RoundStartRecommender.SideInput(IglProfile.NEUTRAL, 50.0,
                List.of(plan("t-a", Side.T)), fivePlayers(1), Optional.empty());
        Map<Side, RoundStartRecommender.SideInput> perSide = Map.of(Side.T, tInput);

        Map<Side, Recommendation> result = RoundStartRecommender.recommend(perSide, new Rng(1L));

        assertEquals(1, result.size());
        assertTrue(result.containsKey(Side.T));
        assertFalse(result.containsKey(Side.CT));
    }

    @Test
    void anAbsentSideConsumesNoRngDraws() {
        // T gets exactly 2 candidates, so TeamPlanEvaluator.recommend consumes exactly
        // 2 draws for it. If CT's absence silently consumed a phantom draw anywhere in
        // recommend(), the shared Rng's cursor would land one draw further ahead than
        // a hand-ordered "T alone" call against an identically-seeded Rng - so the
        // very next draw taken from each afterward would diverge. Drawing one more
        // value from each and asserting they match proves zero draws were consumed
        // for the absent side, not just same-seed determinism.
        var tInput = new RoundStartRecommender.SideInput(IglProfile.NEUTRAL, 50.0,
                List.of(plan("t-a", Side.T), plan("t-b", Side.T)), fivePlayers(1), Optional.empty());
        Map<Side, RoundStartRecommender.SideInput> tOnly = Map.of(Side.T, tInput);

        Rng viaRecommenderRng = new Rng(7L);
        RoundStartRecommender.recommend(tOnly, viaRecommenderRng);
        double nextDrawViaRecommender = viaRecommenderRng.nextDouble();

        Rng directRng = new Rng(7L);
        TeamPlanEvaluator.recommend(IglProfile.NEUTRAL, 50.0, tInput.candidates(), tInput.orderedPlayers(),
                Side.T, directRng, Optional.empty());
        double nextDrawDirect = directRng.nextDouble();

        assertEquals(nextDrawDirect, nextDrawViaRecommender);
    }

    @Test
    void neitherSidePresentReturnsAnEmptyMap() {
        Map<Side, Recommendation> result = RoundStartRecommender.recommend(Map.of(), new Rng(1L));

        assertTrue(result.isEmpty());
    }

    @Test
    void tIsRecommendedBeforeCtGivenTheSameSharedRng() {
        // Two candidates for T, one for CT: if recommend() drew CT's single candidate
        // before T's two, the two-candidate side's second draw would instead land on
        // what should have been CT's only draw, and the results would not match a
        // hand-derived T-then-CT expectation. Compare against calling
        // TeamPlanEvaluator.recommend directly in the T-then-CT order by hand, using an
        // identically-seeded Rng, and confirm the results match exactly.
        var tInput = new RoundStartRecommender.SideInput(IglProfile.NEUTRAL, 50.0,
                List.of(plan("t-a", Side.T), plan("t-b", Side.T)), fivePlayers(1), Optional.empty());
        var ctInput = new RoundStartRecommender.SideInput(IglProfile.NEUTRAL, 50.0,
                List.of(plan("ct-a", Side.CT)), fivePlayers(6), Optional.empty());
        Map<Side, RoundStartRecommender.SideInput> perSide = Map.of(Side.T, tInput, Side.CT, ctInput);

        Map<Side, Recommendation> viaRecommender = RoundStartRecommender.recommend(perSide, new Rng(99L));

        Rng handOrdered = new Rng(99L);
        Recommendation expectedT = TeamPlanEvaluator.recommend(IglProfile.NEUTRAL, 50.0,
                tInput.candidates(), tInput.orderedPlayers(), Side.T, handOrdered, Optional.empty());
        Recommendation expectedCt = TeamPlanEvaluator.recommend(IglProfile.NEUTRAL, 50.0,
                ctInput.candidates(), ctInput.orderedPlayers(), Side.CT, handOrdered, Optional.empty());

        assertEquals(expectedT.selected().id(), viaRecommender.get(Side.T).selected().id());
        assertEquals(expectedCt.selected().id(), viaRecommender.get(Side.CT).selected().id());
    }

    @Test
    void anOpponentTendencyPassedThroughSideInputReachesTheRecommendation() {
        MapId map = new MapId("arena_01");
        var midPush = new GameplanDefinition("mid-push", "rev-1", map, Side.CT,
                "Mid Push", java.util.Set.of(TacticArchetype.DEFAULT),
                java.util.List.of(
                        new GameplanSlot("", new ZoneId("A_SITE"), java.util.Optional.empty()),
                        new GameplanSlot("", new ZoneId("A_SITE"), java.util.Optional.empty()),
                        new GameplanSlot("", new ZoneId("A_SITE"), java.util.Optional.empty()),
                        new GameplanSlot("", new ZoneId("A_SITE"), java.util.Optional.empty()),
                        new GameplanSlot("", new ZoneId("A_SITE"), java.util.Optional.empty())));
        var tendency = new SiteCommitmentTendency(Side.T, map, 20, 0.95, 5);
        var input = new RoundStartRecommender.SideInput(IglProfile.NEUTRAL, 50,
                List.of(midPush), List.of(new PlayerId(6), new PlayerId(7), new PlayerId(8), new PlayerId(9), new PlayerId(10)),
                java.util.Optional.of(tendency));

        var result = RoundStartRecommender.recommend(java.util.Map.of(Side.CT, input), new Rng(1L));

        assertTrue(result.get(Side.CT).candidateScores().get(0).estimatedTacticalValue() > 0,
                "the tendency passed through SideInput must reach TeamPlanEvaluator.recommend and produce a real (nonzero) contribution");
    }
}
