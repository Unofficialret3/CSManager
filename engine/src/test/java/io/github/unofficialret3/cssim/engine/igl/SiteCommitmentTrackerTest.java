package io.github.unofficialret3.cssim.engine.igl;

import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.map.MapId;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SiteCommitmentTrackerTest {

    private static final MapId MAP = new MapId("arena_01");
    private static final ZoneId A_SITE = new ZoneId("A_SITE");
    private static final ZoneId B_SITE = new ZoneId("B_SITE");

    @Test
    void initialTendencyStartsAtNeutralPriorWithNoHistory() {
        var tendency = SiteCommitmentTendency.initial(Side.T, MAP);

        assertEquals(Side.T, tendency.observedSide());
        assertEquals(MAP, tendency.map());
        assertEquals(0, tendency.opportunities());
        assertEquals(SiteCommitmentTendency.NEUTRAL_PRIOR, tendency.aSiteEstimate());
        assertEquals(-1, tendency.lastUpdatedRound());
    }

    @Test
    void zeroAdaptabilityNeverMovesTheEstimateButStillAdvancesHistory() {
        var tendency = SiteCommitmentTendency.initial(Side.T, MAP);

        var afterA = SiteCommitmentTracker.observe(tendency, A_SITE, 0.0, 0);
        assertEquals(SiteCommitmentTendency.NEUTRAL_PRIOR, afterA.aSiteEstimate());
        assertEquals(1, afterA.opportunities());
        assertEquals(0, afterA.lastUpdatedRound());

        var afterB = SiteCommitmentTracker.observe(afterA, B_SITE, 0.0, 1);
        assertEquals(SiteCommitmentTendency.NEUTRAL_PRIOR, afterB.aSiteEstimate());
        assertEquals(2, afterB.opportunities());
        assertEquals(1, afterB.lastUpdatedRound());
    }

    @Test
    void fullAdaptabilityJumpsStraightToTheLatestObservation() {
        var tendency = SiteCommitmentTendency.initial(Side.T, MAP);

        var afterB = SiteCommitmentTracker.observe(tendency, B_SITE, 1.0, 0);
        assertEquals(0.0, afterB.aSiteEstimate());

        var afterA = SiteCommitmentTracker.observe(afterB, A_SITE, 1.0, 1);
        assertEquals(1.0, afterA.aSiteEstimate());
    }

    @Test
    void higherAdaptabilityRecoversFasterAfterARealChange() {
        var low = SiteCommitmentTendency.initial(Side.T, MAP);
        var high = SiteCommitmentTendency.initial(Side.T, MAP);
        int round = 0;
        // Converge both fully onto A_SITE first.
        for (int i = 0; i < 10; i++) {
            low = SiteCommitmentTracker.observe(low, A_SITE, 0.3, round);
            high = SiteCommitmentTracker.observe(high, A_SITE, 0.9, round);
            round++;
        }
        assertTrue(low.aSiteEstimate() > 0.5);
        assertTrue(high.aSiteEstimate() > 0.5);

        // Now the opponent genuinely switches to B_SITE every round.
        int lowFlipRound = -1;
        int highFlipRound = -1;
        for (int i = 0; i < 20; i++) {
            low = SiteCommitmentTracker.observe(low, B_SITE, 0.3, round);
            high = SiteCommitmentTracker.observe(high, B_SITE, 0.9, round);
            if (lowFlipRound < 0 && low.aSiteEstimate() < 0.5) lowFlipRound = i;
            if (highFlipRound < 0 && high.aSiteEstimate() < 0.5) highFlipRound = i;
            round++;
        }

        assertTrue(highFlipRound >= 0, "high-adaptability tendency must recover within the window");
        assertTrue(lowFlipRound < 0 || highFlipRound < lowFlipRound,
                "higher adaptability must flip its lean no slower than lower adaptability");
    }

    @Test
    void gapsBetweenObservedRoundsCarryNoInformation() {
        var tendency = SiteCommitmentTendency.initial(Side.T, MAP);

        var noGap = SiteCommitmentTracker.observe(
                SiteCommitmentTracker.observe(tendency, A_SITE, 0.4, 0), B_SITE, 0.4, 1);
        var withGap = SiteCommitmentTracker.observe(
                SiteCommitmentTracker.observe(tendency, A_SITE, 0.4, 0), B_SITE, 0.4, 50);

        assertEquals(noGap.aSiteEstimate(), withGap.aSiteEstimate(), 1e-12);
        assertEquals(noGap.opportunities(), withGap.opportunities());
    }

    @Test
    void opportunitiesCapsAtTheEvidenceWindow() {
        var tendency = SiteCommitmentTendency.initial(Side.T, MAP);
        for (int round = 0; round < SiteCommitmentTendency.EVIDENCE_WINDOW + 10; round++) {
            tendency = SiteCommitmentTracker.observe(tendency, A_SITE, 0.5, round);
        }

        assertEquals(SiteCommitmentTendency.EVIDENCE_WINDOW, tendency.opportunities());
    }

    @Test
    void rejectsANonSiteZone() {
        var tendency = SiteCommitmentTendency.initial(Side.T, MAP);
        assertThrows(IllegalArgumentException.class,
                () -> SiteCommitmentTracker.observe(tendency, new ZoneId("MID"), 0.5, 0));
    }

    @Test
    void rejectsOutOfRangeAdaptability() {
        var tendency = SiteCommitmentTendency.initial(Side.T, MAP);
        assertThrows(IllegalArgumentException.class,
                () -> SiteCommitmentTracker.observe(tendency, A_SITE, -0.1, 0));
        assertThrows(IllegalArgumentException.class,
                () -> SiteCommitmentTracker.observe(tendency, A_SITE, 1.1, 0));
    }

    @Test
    void rejectsARoundIndexThatDoesNotStrictlyIncrease() {
        var tendency = SiteCommitmentTracker.observe(SiteCommitmentTendency.initial(Side.T, MAP), A_SITE, 0.5, 5);

        assertThrows(IllegalArgumentException.class,
                () -> SiteCommitmentTracker.observe(tendency, A_SITE, 0.5, 5), "equal to lastUpdatedRound");
        assertThrows(IllegalArgumentException.class,
                () -> SiteCommitmentTracker.observe(tendency, A_SITE, 0.5, 3), "less than lastUpdatedRound");
    }

    @Test
    void rejectsInvalidTendencyConstruction() {
        assertThrows(IllegalArgumentException.class, () -> new SiteCommitmentTendency(Side.T, MAP, -1, 0.5, -1));
        assertThrows(IllegalArgumentException.class,
                () -> new SiteCommitmentTendency(Side.T, MAP, SiteCommitmentTendency.EVIDENCE_WINDOW + 1, 0.5, -1));
        assertThrows(IllegalArgumentException.class, () -> new SiteCommitmentTendency(Side.T, MAP, 0, -0.1, -1));
        assertThrows(IllegalArgumentException.class, () -> new SiteCommitmentTendency(Side.T, MAP, 0, 1.1, -1));
        assertThrows(IllegalArgumentException.class, () -> new SiteCommitmentTendency(Side.T, MAP, 0, 0.5, -2));
    }
}
