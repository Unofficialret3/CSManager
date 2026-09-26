package io.github.unofficialret3.cssim.engine.tactics;

import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.core.UtilityKind;
import io.github.unofficialret3.cssim.engine.map.GridPosition;
import io.github.unofficialret3.cssim.engine.map.MapId;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import io.github.unofficialret3.cssim.engine.map.analysis.*;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class TemplateInstantiatorDefaultTest {

    private static GameplanTemplate defaultTemplate() {
        return new GameplanTemplate("t-default", Side.T, false, Set.of(TacticArchetype.DEFAULT),
                List.of(new TemplatePhase("gather",
                        List.of(new TemplateSlotGroup(5, new TemplateZoneRef.Spawn(Side.T), Optional.empty())),
                        List.of(
                                new TemplateTransition("t-push-a-execute", TransitionKind.CALLER_ISSUED,
                                        new TemplatePredicate.Literal(new OwnSurvivorCount(OwnSurvivorCount.Comparison.AT_LEAST, 1))),
                                new TemplateTransition("t-push-b-execute", TransitionKind.CALLER_ISSUED,
                                        new TemplatePredicate.Literal(new OwnSurvivorCount(OwnSurvivorCount.Comparison.AT_LEAST, 1)))))),
                "gather");
    }

    private static GameplanTemplate pushTemplate() {
        return new GameplanTemplate("t-push", Side.T, true, Set.of(TacticArchetype.RUSH),
                List.of(new TemplatePhase("execute",
                        List.of(new TemplateSlotGroup(5, new TemplateZoneRef.Site(), Optional.empty())), List.of())),
                "execute");
    }

    private static GameplanTemplate splitTemplate() {
        return new GameplanTemplate("t-split", Side.T, true, Set.of(TacticArchetype.SPLIT),
                List.of(new TemplatePhase("stage",
                        List.of(new TemplateSlotGroup(5, new TemplateZoneRef.Staging(0), Optional.empty())),
                        List.of(new TemplateTransition("execute", TransitionKind.PRE_AGREED,
                                new TemplatePredicate.Literal(new ElapsedRoundTicksAtLeast(1))))),
                        new TemplatePhase("execute",
                                List.of(new TemplateSlotGroup(5, new TemplateZoneRef.Site(), Optional.empty())), List.of())),
                "stage");
    }

    private static MapAnalysis analysisWhereOnlyASiteHasTwoTEntries() {
        var tEntryA0 = new SiteEntry(new ZoneId("A_SITE"), Side.T, new ZoneId("__derived:A_SITE_T_0"),
                List.of(new GridPosition(0, 0)), new GridPosition(0, 0), new GridPosition(0, 0));
        var tEntryA1 = new SiteEntry(new ZoneId("A_SITE"), Side.T, new ZoneId("__derived:A_SITE_T_1"),
                List.of(new GridPosition(1, 0)), new GridPosition(1, 0), new GridPosition(1, 0));
        var tEntryB0 = new SiteEntry(new ZoneId("B_SITE"), Side.T, new ZoneId("__derived:B_SITE_T_0"),
                List.of(new GridPosition(2, 0)), new GridPosition(2, 0), new GridPosition(2, 0));
        var field = new TravelTimeField(3, 1, new double[][]{{0.0, 1.0, 2.0}});
        return new MapAnalysis(new MapId("default-test"), MapAnalyzer.ANALYZER_VERSION, field, field,
                List.of(tEntryA0, tEntryA1, tEntryB0), List.of(), Optional.empty(), List.of(), List.of(),
                List.of(
                        new TemplateEligibility("t-push", Optional.of("A_SITE"), true, "2 T entries"),
                        new TemplateEligibility("t-push", Optional.of("B_SITE"), true, "1 T entry"),
                        new TemplateEligibility("t-split", Optional.of("A_SITE"), true, "2 T entries"),
                        new TemplateEligibility("t-split", Optional.of("B_SITE"), false, "only 1 T entry"),
                        new TemplateEligibility("t-default", Optional.empty(), true, "at least one T entry")));
    }

    @Test
    void mergesEveryEligibleFollowUpAndPrefixesItsPhaseIds() {
        var analysis = analysisWhereOnlyASiteHasTwoTEntries();
        GameplanPlan plan = TemplateInstantiator.instantiateDefault(defaultTemplate(), pushTemplate(), splitTemplate(),
                analysis, new MapId("default-test"), "gate2-v1");

        List<String> phaseIds = plan.phases().stream().map(GameplanPhase::id).toList();
        assertTrue(phaseIds.contains("gather"));
        assertTrue(phaseIds.contains("t-push-a-execute"));
        assertTrue(phaseIds.contains("t-push-b-execute"));
        assertTrue(phaseIds.contains("t-split-a-stage"));
        assertTrue(phaseIds.contains("t-split-a-execute"));
        // t-split is ineligible on B_SITE - never merged in.
        assertFalse(phaseIds.contains("t-split-b-stage"));
    }

    @Test
    void dropsGathersDanglingTransitionsForIneligibleFollowUps() {
        // Rebuild a default template that ALSO references t-split-b-stage, which
        // this map's analysis marks ineligible - it must be dropped, not left
        // dangling (which GameplanPlan's own constructor would otherwise reject).
        var defaultWithSplitB = new GameplanTemplate("t-default", Side.T, false, Set.of(TacticArchetype.DEFAULT),
                List.of(new TemplatePhase("gather",
                        List.of(new TemplateSlotGroup(5, new TemplateZoneRef.Spawn(Side.T), Optional.empty())),
                        List.of(
                                new TemplateTransition("t-push-a-execute", TransitionKind.CALLER_ISSUED,
                                        new TemplatePredicate.Literal(new OwnSurvivorCount(OwnSurvivorCount.Comparison.AT_LEAST, 1))),
                                new TemplateTransition("t-split-b-stage", TransitionKind.CALLER_ISSUED,
                                        new TemplatePredicate.Literal(new OwnSurvivorCount(OwnSurvivorCount.Comparison.AT_LEAST, 1)))))),
                "gather");
        var analysis = analysisWhereOnlyASiteHasTwoTEntries();

        GameplanPlan plan = TemplateInstantiator.instantiateDefault(defaultWithSplitB, pushTemplate(), splitTemplate(),
                analysis, new MapId("default-test"), "gate2-v1");

        var gather = plan.phases().stream().filter(p -> p.id().equals("gather")).findFirst().orElseThrow();
        assertEquals(1, gather.transitions().size());
        assertEquals("t-push-a-execute", gather.transitions().get(0).targetPhaseId());
        // GameplanPlan's own constructor already proves there's no dangling reference,
        // since it would have thrown IllegalArgumentException otherwise.
    }
}
