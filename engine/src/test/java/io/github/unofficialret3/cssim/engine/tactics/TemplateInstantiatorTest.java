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

class TemplateInstantiatorTest {

    private static MapAnalysis analysisWithOneEntryPerSite() {
        var tEntryA = new SiteEntry(new ZoneId("A_SITE"), Side.T, new ZoneId("__derived:A_SITE_T_0"),
                List.of(new GridPosition(0, 0)), new GridPosition(0, 0), new GridPosition(0, 0));
        var ctEntryA = new SiteEntry(new ZoneId("A_SITE"), Side.CT, new ZoneId("__derived:A_SITE_CT_0"),
                List.of(new GridPosition(1, 0)), new GridPosition(1, 0), new GridPosition(1, 0));
        var field = new TravelTimeField(2, 1, new double[][]{{0.0, 1.0}});
        return new MapAnalysis(new MapId("instantiator-test"), MapAnalyzer.ANALYZER_VERSION, field, field,
                List.of(tEntryA), List.of(ctEntryA), Optional.empty(), List.of(), List.of(),
                List.of(new TemplateEligibility("t-push", Optional.of("A_SITE"), true, "1 T entry")));
    }

    @Test
    void buildDerivedZoneMapRegistersEveryEntryAndItsStagingPoint() {
        var analysis = analysisWithOneEntryPerSite();
        var derived = TemplateInstantiator.buildDerivedZoneMap(analysis);

        assertEquals(List.of(new GridPosition(0, 0)), derived.get(new ZoneId("__derived:A_SITE_T_0")));
        assertEquals(List.of(new GridPosition(0, 0)), derived.get(new ZoneId("__derived:A_SITE_T_0_STAGING")));
        assertEquals(List.of(new GridPosition(1, 0)), derived.get(new ZoneId("__derived:A_SITE_CT_0")));
    }

    @Test
    void resolveHandlesEveryRefKind() {
        var analysis = analysisWithOneEntryPerSite();
        ZoneId aSite = new ZoneId("A_SITE");

        assertEquals(aSite, TemplateInstantiator.resolve(new TemplateZoneRef.Site(), Side.T, Optional.of(aSite), analysis));
        assertEquals(new ZoneId("B_SITE"), TemplateInstantiator.resolve(new TemplateZoneRef.OtherSite(), Side.T, Optional.of(aSite), analysis));
        assertEquals(new ZoneId("__derived:A_SITE_T_0"),
                TemplateInstantiator.resolve(new TemplateZoneRef.Entry(0), Side.T, Optional.of(aSite), analysis));
        assertEquals(new ZoneId("__derived:A_SITE_T_0_STAGING"),
                TemplateInstantiator.resolve(new TemplateZoneRef.Staging(0), Side.T, Optional.of(aSite), analysis));
        assertEquals(new ZoneId("__derived:A_SITE_CT_0_STAGING"),
                TemplateInstantiator.resolve(new TemplateZoneRef.CtApproach(), Side.T, Optional.of(aSite), analysis));
        assertEquals(new ZoneId("T_SPAWN"),
                TemplateInstantiator.resolve(new TemplateZoneRef.Spawn(Side.T), Side.T, Optional.empty(), analysis));
    }

    @Test
    void resolveControlPointThrowsWhenAbsent() {
        var analysis = analysisWithOneEntryPerSite();
        assertThrows(IllegalStateException.class, () ->
                TemplateInstantiator.resolve(new TemplateZoneRef.ControlPoint(), Side.CT, Optional.empty(), analysis));
    }

    @Test
    void instantiateStandaloneBuildsAValidPlan() {
        var analysis = analysisWithOneEntryPerSite();
        var template = new GameplanTemplate("t-push", Side.T, true, Set.of(TacticArchetype.RUSH),
                List.of(new TemplatePhase("execute",
                        List.of(new TemplateSlotGroup(5, new TemplateZoneRef.Site(), Optional.empty())), List.of())),
                "execute");

        GameplanPlan plan = TemplateInstantiator.instantiateStandalone(template, analysis, Optional.of(new ZoneId("A_SITE")),
                new MapId("instantiator-test"), "gate2-v1");

        assertEquals(Side.T, plan.side());
        assertEquals(new MapId("instantiator-test"), plan.mapId());
        assertEquals(5, plan.phases().get(0).definition().slots().size());
        assertTrue(plan.phases().get(0).definition().slots().stream()
                .allMatch(s -> s.zoneObjective().equals(new ZoneId("A_SITE"))));
    }

    @Test
    void instantiatingAnIneligibleTemplateThrows() {
        var analysis = analysisWithOneEntryPerSite(); // no eligibility entry for t-split/B_SITE
        var template = new GameplanTemplate("t-split", Side.T, true, Set.of(TacticArchetype.SPLIT),
                List.of(new TemplatePhase("execute",
                        List.of(new TemplateSlotGroup(5, new TemplateZoneRef.Site(), Optional.empty())), List.of())),
                "execute");

        assertThrows(IllegalStateException.class, () -> TemplateInstantiator.instantiateStandalone(
                template, analysis, Optional.of(new ZoneId("B_SITE")), new MapId("instantiator-test"), "gate2-v1"));
    }
}
