package io.github.unofficialret3.cssim.engine.ai;

import io.github.unofficialret3.cssim.engine.core.Disposition;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Direct tests for roadmap F5's weight-bias math, isolated from full-round timing. */
class DispositionBiasTest {

    /** Every considered pair at weight 1.0, including one deliberately non-biased cell
     *  (Push's healthConfidence) alongside its biased one (distanceConfidence). */
    private static final AiWeights BASE = new AiWeights("test-bias", Map.ofEntries(
            Map.entry("Push", Map.of("distanceConfidence", 1.0, "healthConfidence", 1.0)),
            Map.entry("Hold", Map.of("distanceConfidence", 1.0)),
            Map.entry("Fallback", Map.of("distanceConfidence", 1.0)),
            Map.entry("Peek", Map.of("informationUrgency", 1.0)),
            Map.entry("Reposition", Map.of("boredom", 1.0)),
            Map.entry("Trade", Map.of("beliefMatch", 1.0)),
            Map.entry("PickupBomb", Map.of("teamCommitment", 1.0)),
            Map.entry("Defuse", Map.of("teammatesCovering", 1.0)),
            Map.entry("ThrowSmoke", Map.of("teamCommitment", 1.0)),
            Map.entry("ThrowFlash", Map.of("teamCommitment", 1.0))));

    private static final AiWeights ZEROED = new AiWeights("test-bias-zero", Map.of());

    @Test
    void neutralDispositionReproducesTheBaseWeightExactly() {
        for (String[] cell : new String[][]{
                {"Push", "distanceConfidence"}, {"Hold", "distanceConfidence"}, {"Fallback", "distanceConfidence"},
                {"Peek", "informationUrgency"}, {"Reposition", "boredom"}, {"Trade", "beliefMatch"},
                {"PickupBomb", "teamCommitment"}, {"Defuse", "teammatesCovering"}}) {
            assertEquals(1.0, DispositionBias.effectiveWeight(BASE, cell[0], cell[1], Disposition.NEUTRAL), 1e-12,
                    () -> cell[0] + ":" + cell[1] + " should be untouched at NEUTRAL");
        }
    }

    @Test
    void aggressionBoostsPushAndDampensHoldAndFallback() {
        Disposition pushLeaning = new Disposition(1.0, 0, 0);
        Disposition holdLeaning = new Disposition(-1.0, 0, 0);
        double boost = Math.exp(DispositionBias.STRENGTH);
        double dampen = Math.exp(-DispositionBias.STRENGTH);

        assertEquals(boost, DispositionBias.effectiveWeight(BASE, "Push", "distanceConfidence", pushLeaning), 1e-9);
        assertEquals(dampen, DispositionBias.effectiveWeight(BASE, "Hold", "distanceConfidence", pushLeaning), 1e-9);
        assertEquals(dampen, DispositionBias.effectiveWeight(BASE, "Fallback", "distanceConfidence", pushLeaning), 1e-9);

        assertEquals(dampen, DispositionBias.effectiveWeight(BASE, "Push", "distanceConfidence", holdLeaning), 1e-9);
        assertEquals(boost, DispositionBias.effectiveWeight(BASE, "Hold", "distanceConfidence", holdLeaning), 1e-9);
        assertEquals(boost, DispositionBias.effectiveWeight(BASE, "Fallback", "distanceConfidence", holdLeaning), 1e-9);
    }

    @Test
    void independenceBoostsSoloActionsAndDampensTrade() {
        Disposition soloLeaning = new Disposition(0, 1.0, 0);
        double boost = Math.exp(DispositionBias.STRENGTH);
        double dampen = Math.exp(-DispositionBias.STRENGTH);

        assertEquals(boost, DispositionBias.effectiveWeight(BASE, "Peek", "informationUrgency", soloLeaning), 1e-9);
        assertEquals(boost, DispositionBias.effectiveWeight(BASE, "Reposition", "boredom", soloLeaning), 1e-9);
        assertEquals(dampen, DispositionBias.effectiveWeight(BASE, "Trade", "beliefMatch", soloLeaning), 1e-9);
    }

    @Test
    void utilityFocusDampensSupportActionsTowardTheOwnFragsPole() {
        Disposition ownFragsLeaning = new Disposition(0, 0, 1.0);
        double dampen = Math.exp(-DispositionBias.STRENGTH);

        assertEquals(dampen, DispositionBias.effectiveWeight(BASE, "PickupBomb", "teamCommitment", ownFragsLeaning), 1e-9);
        assertEquals(dampen, DispositionBias.effectiveWeight(BASE, "Defuse", "teammatesCovering", ownFragsLeaning), 1e-9);
    }

    @Test
    void utilityFocusBoostsThrowingUtilityTowardTheTeamSetupPole() {
        // Roadmap H4: the one axis DispositionBias's own class doc predicted would find
        // its "much more natural, stronger future home" here once utility actions existed.
        Disposition teamSetupLeaning = new Disposition(0, 0, -1.0);
        Disposition ownFragsLeaning = new Disposition(0, 0, 1.0);
        double boost = Math.exp(DispositionBias.STRENGTH);
        double dampen = Math.exp(-DispositionBias.STRENGTH);

        assertEquals(boost, DispositionBias.effectiveWeight(BASE, "ThrowSmoke", "teamCommitment", teamSetupLeaning), 1e-9);
        assertEquals(boost, DispositionBias.effectiveWeight(BASE, "ThrowFlash", "teamCommitment", teamSetupLeaning), 1e-9);
        assertEquals(dampen, DispositionBias.effectiveWeight(BASE, "ThrowSmoke", "teamCommitment", ownFragsLeaning), 1e-9);
        assertEquals(dampen, DispositionBias.effectiveWeight(BASE, "ThrowFlash", "teamCommitment", ownFragsLeaning), 1e-9);
    }

    @Test
    void cellsOutsideTheCuratedSetAreNeverBiased() {
        Disposition extreme = new Disposition(1.0, 1.0, 1.0);
        // healthConfidence is a real, nonzero weight for Push, but not one of the eight
        // curated bias cells - it must stay exactly at its base value regardless.
        assertEquals(1.0, DispositionBias.effectiveWeight(BASE, "Push", "healthConfidence", extreme), 1e-12);
    }

    @Test
    void aNonPositiveBaseWeightIsNeverTurnedOnByBias() {
        Disposition extreme = new Disposition(1.0, 1.0, 1.0);
        assertEquals(0.0, DispositionBias.effectiveWeight(ZEROED, "Push", "distanceConfidence", extreme), 1e-12);
        assertEquals(0.0, DispositionBias.effectiveWeight(ZEROED, "Trade", "beliefMatch", extreme), 1e-12);
    }
}
