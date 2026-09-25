package io.github.unofficialret3.cssim.engine.map.analysis;

import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.map.GridPosition;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class TemplateEligibilityComputerTest {

    private static SiteEntry entry(ZoneId site, Side side, int index) {
        GridPosition cell = new GridPosition(index, 0);
        return new SiteEntry(site, side, new ZoneId("__derived:" + site.value() + "_" + side + "_" + index),
                List.of(cell), cell, cell);
    }

    @Test
    void splitNeedsTwoEntriesHeavyNeedsBothSitesCovered() {
        ZoneId a = new ZoneId("A_SITE");
        ZoneId b = new ZoneId("B_SITE");
        List<SiteEntry> tEntries = List.of(entry(a, Side.T, 0), entry(a, Side.T, 1), entry(b, Side.T, 0));
        List<SiteEntry> ctEntries = List.of(entry(a, Side.CT, 0), entry(b, Side.CT, 0));

        List<TemplateEligibility> results = TemplateEligibilityComputer.compute(tEntries, ctEntries, Optional.empty());

        assertTrue(eligible(results, "t-split", "A_SITE"));
        assertFalse(eligible(results, "t-split", "B_SITE")); // only one T entry
        assertTrue(eligible(results, "ct-heavy", "A_SITE")); // both sites have >=1 CT entry
        assertTrue(eligible(results, "ct-heavy", "B_SITE"));
        assertFalse(eligible(results, "ct-heavy-mid", null)); // no control point
        assertFalse(eligible(results, "ct-retake", "A_SITE")); // only one CT entry on A
    }

    @Test
    void heavyMidNeedsAControlPoint() {
        List<TemplateEligibility> withControlPoint = TemplateEligibilityComputer.compute(
                List.of(), List.of(), Optional.of(new ZoneId("MID")));
        assertTrue(eligible(withControlPoint, "ct-heavy-mid", null));
    }

    @Test
    void everyResultCarriesANonBlankReason() {
        List<TemplateEligibility> results = TemplateEligibilityComputer.compute(List.of(), List.of(), Optional.empty());
        assertFalse(results.isEmpty());
        assertTrue(results.stream().allMatch(r -> !r.reason().isBlank()));
    }

    private static boolean eligible(List<TemplateEligibility> results, String templateId, String site) {
        return results.stream()
                .filter(r -> r.templateId().equals(templateId))
                .filter(r -> site == null ? r.site().isEmpty() : r.site().equals(Optional.of(site)))
                .findFirst().orElseThrow(() -> new AssertionError("no result for " + templateId + "/" + site))
                .eligible();
    }
}
