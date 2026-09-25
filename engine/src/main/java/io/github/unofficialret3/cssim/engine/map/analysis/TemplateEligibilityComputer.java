package io.github.unofficialret3.cssim.engine.map.analysis;

import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.map.ZoneId;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Applies gate 2's seven fixed tactic templates' eligibility rules to one map's
 * already-computed entries/control point (roadmap gate 2, §1/§2.7) — a hard gate:
 * an ineligible template/site produces {@code eligible=false} with a stated reason,
 * never a silently degraded instance.
 */
public final class TemplateEligibilityComputer {

    /** T-side template ids that generate one instance per site with at least one
     *  T entry for that site. */
    private static final List<String> T_SINGLE_ENTRY_TEMPLATES = List.of("t-push");
    /** T-side template ids that need at least two disjoint T entries for that site. */
    private static final List<String> T_SPLIT_TEMPLATES = List.of("t-split");

    private TemplateEligibilityComputer() {
    }

    /**
     * Computes every fixed template's eligibility on one map.
     *
     * @param tEntries    every T-side site entry on the map (both sites)
     * @param ctEntries   every CT-side site entry on the map (both sites)
     * @param controlPoint the map's control point, if it has one
     * @return one result per (template, site) combination the template applies to;
     *         a non-per-site template (t-default, ct-heavy-mid) has a result with
     *         an empty site
     * @throws NullPointerException if any argument, or any list element, is null
     */
    public static List<TemplateEligibility> compute(List<SiteEntry> tEntries, List<SiteEntry> ctEntries,
            Optional<ZoneId> controlPoint) {
        Objects.requireNonNull(tEntries, "tEntries");
        Objects.requireNonNull(ctEntries, "ctEntries");
        Objects.requireNonNull(controlPoint, "controlPoint");

        List<ZoneId> sites = distinctSites(tEntries, ctEntries);
        List<TemplateEligibility> result = new ArrayList<>();

        for (ZoneId site : sites) {
            int tCount = countFor(tEntries, site);
            int ctCount = countFor(ctEntries, site);
            int otherCtCount = sites.stream().filter(s -> !s.equals(site)).mapToInt(s -> countFor(ctEntries, s)).sum();

            result.add(perSite("t-push", site, tCount >= 1, tCount >= 1
                    ? tCount + " T entr" + (tCount == 1 ? "y" : "ies")
                    : "no T entry into " + site.value()));
            result.add(perSite("t-split", site, tCount >= 2, tCount >= 2
                    ? tCount + " disjoint T entries" : "only " + tCount + " T entry into " + site.value()));
            result.add(perSite("ct-heavy", site, ctCount >= 1 && otherCtCount >= 1,
                    ctCount >= 1 && otherCtCount >= 1 ? "CT entry here and on the other site"
                            : ctCount < 1 ? "no CT entry into " + site.value() : "no CT entry to anchor the other site"));
            result.add(perSite("ct-explore", site, tCount >= 1, tCount >= 1
                    ? "reachable T-side contact point toward " + site.value()
                    : "no T-side contact point toward " + site.value()));
            result.add(perSite("ct-retake", site, ctCount >= 2, ctCount >= 2
                    ? ctCount + " disjoint CT entries" : "only " + ctCount + " CT entry into " + site.value()));
        }

        result.add(global("t-default", !tEntries.isEmpty(),
                !tEntries.isEmpty() ? "at least one T entry exists" : "no T entry into either site"));
        result.add(global("ct-heavy-mid", controlPoint.isPresent(),
                controlPoint.map(zone -> "control point: " + zone.value()).orElse("no control point")));

        return result;
    }

    private static List<ZoneId> distinctSites(List<SiteEntry> tEntries, List<SiteEntry> ctEntries) {
        java.util.LinkedHashSet<ZoneId> sites = new java.util.LinkedHashSet<>();
        tEntries.forEach(e -> sites.add(e.site()));
        ctEntries.forEach(e -> sites.add(e.site()));
        sites.add(new ZoneId("A_SITE"));
        sites.add(new ZoneId("B_SITE"));
        return List.copyOf(sites);
    }

    private static int countFor(List<SiteEntry> entries, ZoneId site) {
        return (int) entries.stream().filter(e -> e.site().equals(site)).count();
    }

    private static TemplateEligibility perSite(String templateId, ZoneId site, boolean eligible, String reason) {
        return new TemplateEligibility(templateId, Optional.of(site.value()), eligible, reason);
    }

    private static TemplateEligibility global(String templateId, boolean eligible, String reason) {
        return new TemplateEligibility(templateId, Optional.empty(), eligible, reason);
    }
}
