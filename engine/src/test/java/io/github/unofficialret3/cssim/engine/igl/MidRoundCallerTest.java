package io.github.unofficialret3.cssim.engine.igl;

import io.github.unofficialret3.cssim.engine.core.PlayerId;
import io.github.unofficialret3.cssim.engine.core.Rng;
import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.core.UtilityKind;
import io.github.unofficialret3.cssim.engine.map.MapId;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import io.github.unofficialret3.cssim.engine.perception.EnemyBelief;
import io.github.unofficialret3.cssim.engine.perception.InfoSource;
import io.github.unofficialret3.cssim.engine.tactics.*;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class MidRoundCallerTest {

    private static final MidRoundWeights WEIGHTS = MidRoundWeights.DEFAULT;

    private static GameplanDefinition definitionTargeting(String id, ZoneId zone, TacticArchetype... tags) {
        List<GameplanSlot> slots = List.of(
                new GameplanSlot("", zone, Optional.empty()), new GameplanSlot("", zone, Optional.empty()),
                new GameplanSlot("", zone, Optional.empty()), new GameplanSlot("", zone, Optional.empty()),
                new GameplanSlot("", zone, Optional.empty()));
        return new GameplanDefinition(id, "gate2-v1", new MapId("caller-test"), Side.T, id, Set.of(tags), slots);
    }

    private static MidRoundCaller.CandidateOption candidate(String targetPhaseId, ZoneId zone) {
        var transition = new PhaseTransition(targetPhaseId, new OwnSurvivorCount(OwnSurvivorCount.Comparison.AT_LEAST, 1),
                TransitionKind.CALLER_ISSUED);
        return new MidRoundCaller.CandidateOption(transition, definitionTargeting(targetPhaseId, zone));
    }

    private static RestrictedRoundView viewWithBeliefAt(ZoneId zone, double confidence, int tick) {
        var belief = new EnemyBelief(new PlayerId(99), zone, tick, confidence, InfoSource.SIGHT);
        return new RestrictedRoundView(Side.T, tick, 50.0, BombStateSummary.NOT_PLANTED, List.of(), List.of(belief));
    }

    @Test
    void strongEvidenceAtOneSiteBeatsNoEvidenceAtTheOther() {
        var frag = candidate("t-split-a-stage", new ZoneId("A_SITE")); // no evidence here
        var known = candidate("t-push-b-execute", new ZoneId("B_SITE"));
        var view = viewWithBeliefAt(new ZoneId("B_SITE"), 0.05, 200); // B looks weak/cleared

        var decision = MidRoundCaller.choose(view, List.of(frag, known), IglProfile.NEUTRAL, 200,
                Optional.empty(), new Rng(1), WEIGHTS);

        assertTrue(decision.chosen().isPresent());
        assertEquals("t-push-b-execute", decision.chosen().get().targetPhaseId());
    }

    @Test
    void nothingBeatsKeepCurrentEarlyInThePhaseWithLowEvidenceEitherWay() {
        var a = candidate("t-push-a-execute", new ZoneId("A_SITE"));
        var b = candidate("t-push-b-execute", new ZoneId("B_SITE"));
        var view = new RestrictedRoundView(Side.T, 0, 50.0, BombStateSummary.NOT_PLANTED, List.of(), List.of());

        var decision = MidRoundCaller.choose(view, List.of(a, b), IglProfile.NEUTRAL, 5,
                Optional.empty(), new Rng(1), WEIGHTS);

        assertTrue(decision.chosen().isEmpty());
    }

    @Test
    void aCallEventuallyBecomesForcedAsTicksInPhaseGrowsEvenWithNoEvidence() {
        var a = candidate("t-push-a-execute", new ZoneId("A_SITE"));
        var b = candidate("t-push-b-execute", new ZoneId("B_SITE"));
        var view = new RestrictedRoundView(Side.T, 2000, 50.0, BombStateSummary.NOT_PLANTED, List.of(), List.of());

        var decision = MidRoundCaller.choose(view, List.of(a, b), IglProfile.NEUTRAL, 2000,
                Optional.empty(), new Rng(1), WEIGHTS);

        assertTrue(decision.chosen().isPresent());
    }

    @Test
    void lowAdaptabilityFavorsThePreviouslyLeadingOption() {
        var a = candidate("t-push-a-execute", new ZoneId("A_SITE"));
        var b = candidate("t-push-b-execute", new ZoneId("B_SITE"));
        var view = new RestrictedRoundView(Side.T, 500, 50.0, BombStateSummary.NOT_PLANTED, List.of(), List.of());
        var stubborn = new IglProfile(List.of(), 0.0, 0.0, 0.5); // adaptability 0.0 - maximally sticky

        var decision = MidRoundCaller.choose(view, List.of(a, b), stubborn, 500,
                Optional.of("t-push-a-execute"), new Rng(7), WEIGHTS);

        assertEquals(Optional.of("t-push-a-execute"), decision.newLeadingOptionId());
    }

    @Test
    void emptyCandidatesReturnsNoDecision() {
        var view = new RestrictedRoundView(Side.T, 0, 50.0, BombStateSummary.NOT_PLANTED, List.of(), List.of());
        var decision = MidRoundCaller.choose(view, List.of(), IglProfile.NEUTRAL, 0, Optional.empty(), new Rng(1), WEIGHTS);
        assertTrue(decision.chosen().isEmpty());
        assertTrue(decision.newLeadingOptionId().isEmpty());
    }
}
