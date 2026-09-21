package io.github.unofficialret3.cssim.engine.igl;

import io.github.unofficialret3.cssim.engine.core.BombPlanted;
import io.github.unofficialret3.cssim.engine.core.EventStream;
import io.github.unofficialret3.cssim.engine.core.PlayerId;
import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.core.Tick;
import io.github.unofficialret3.cssim.engine.map.MapId;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Proves the derive-then-fold pipeline (SiteCommitmentObserver -> SiteCommitmentTracker)
 *  composes correctly across a scripted sequence of rounds, without needing a real
 *  Engine or fighting AI nondeterminism - the convergence/recovery math itself was
 *  already proven directly against SiteCommitmentTracker in P9a. */
class SiteCommitmentObservationPipelineTest {

    private static final ZoneId A_SITE = new ZoneId("A_SITE");
    private static final ZoneId B_SITE = new ZoneId("B_SITE");
    private static final MapId MAP = new MapId("arena_01");

    private static EventStream plantedAt(ZoneId site) {
        var events = new EventStream();
        events.add(new Tick(0));
        events.add(new BombPlanted(80, new PlayerId(1), site));
        return events;
    }

    private static EventStream noPlant() {
        var events = new EventStream();
        events.add(new Tick(0));
        events.add(new Tick(1));
        return events;
    }

    @Test
    void aConsistentOpponentConvergesTheEstimateTowardTheCommittedSite() {
        List<EventStream> rounds = List.of(
                plantedAt(A_SITE), plantedAt(A_SITE), plantedAt(A_SITE),
                noPlant(),
                plantedAt(A_SITE), plantedAt(A_SITE));
        var tendency = SiteCommitmentTendency.initial(Side.CT, MAP);
        int roundIndex = 0;
        for (EventStream round : rounds) {
            var observed = SiteCommitmentObserver.deriveObservedSite(round);
            if (observed.isPresent()) {
                tendency = SiteCommitmentTracker.observe(tendency, observed.get(), 0.5, roundIndex);
            }
            roundIndex++;
        }

        assertTrue(tendency.aSiteEstimate() > 0.9, "five A_SITE observations at adaptability 0.5 should converge strongly");
        assertEquals(5, tendency.opportunities(), "the no-plant round must not count as an opportunity");
    }

    @Test
    void aMidSequenceChangeIsRecoveredFromWhenObservationsComeThroughTheRealDerivationStep() {
        var tendency = SiteCommitmentTendency.initial(Side.CT, MAP);
        int roundIndex = 0;
        for (int i = 0; i < 8; i++) {
            var observed = SiteCommitmentObserver.deriveObservedSite(plantedAt(A_SITE));
            tendency = SiteCommitmentTracker.observe(tendency, observed.orElseThrow(), 0.8, roundIndex++);
        }
        assertTrue(tendency.aSiteEstimate() > 0.5);

        for (int i = 0; i < 8; i++) {
            var observed = SiteCommitmentObserver.deriveObservedSite(plantedAt(B_SITE));
            tendency = SiteCommitmentTracker.observe(tendency, observed.orElseThrow(), 0.8, roundIndex++);
        }

        assertTrue(tendency.aSiteEstimate() < 0.5, "the estimate must recover to favor B_SITE after the opponent's real change");
    }
}
