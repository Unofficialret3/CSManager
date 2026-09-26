package io.github.unofficialret3.cssim.engine.tactics;

import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.igl.SiteCommitmentTracker;
import io.github.unofficialret3.cssim.engine.map.GridPosition;
import io.github.unofficialret3.cssim.engine.map.MapId;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import io.github.unofficialret3.cssim.engine.map.analysis.MapAnalysis;
import io.github.unofficialret3.cssim.engine.map.analysis.SiteEntry;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Turns a map-agnostic {@link GameplanTemplate} into a real {@link GameplanPlan}
 * against one map's {@link MapAnalysis} (roadmap gate 2, §3.2) — a pure function:
 * the same template and analysis always produce byte-identical output.
 */
public final class TemplateInstantiator {

    private TemplateInstantiator() {
    }

    /**
     * Builds every derived zone a template on this map could reference: each
     * entry's own zone (already named by the analyzer) plus a new single-cell
     * staging zone per entry.
     *
     * @param analysis the analysis to derive zones from
     * @return zone id to walkable-cell-list map, ready for {@link
     *         io.github.unofficialret3.cssim.engine.map.GridMap#withDerivedZones}
     * @throws NullPointerException if {@code analysis} is null
     */
    public static Map<ZoneId, List<GridPosition>> buildDerivedZoneMap(MapAnalysis analysis) {
        Objects.requireNonNull(analysis, "analysis");
        Map<ZoneId, List<GridPosition>> result = new LinkedHashMap<>();
        for (SiteEntry entry : analysis.tEntries()) registerEntry(result, entry);
        for (SiteEntry entry : analysis.ctEntries()) registerEntry(result, entry);
        return result;
    }

    private static void registerEntry(Map<ZoneId, List<GridPosition>> result, SiteEntry entry) {
        result.put(entry.derivedZoneId(), entry.cells());
        result.put(stagingZoneId(entry), List.of(entry.stagingPoint()));
    }

    private static ZoneId stagingZoneId(SiteEntry entry) {
        return new ZoneId(entry.derivedZoneId().value() + "_STAGING");
    }

    /**
     * Resolves a template zone reference to a concrete zone id.
     *
     * @param ref          the reference to resolve
     * @param templateSide the referencing template's own side (used for {@code
     *                     Entry}/{@code Staging}; irrelevant for the rest)
     * @param site         the site being instantiated for, if any
     * @param analysis     the analysis to resolve against
     * @return the resolved zone id
     * @throws NullPointerException  if {@code ref} or {@code analysis} is null
     * @throws IllegalStateException if {@code site} is required but absent, an
     *                               {@code Entry}/{@code Staging} index is out of
     *                               range, {@code CtApproach} has no CT entry for
     *                               this site, or {@code ControlPoint} has no
     *                               control point on this map
     */
    public static ZoneId resolve(TemplateZoneRef ref, Side templateSide, Optional<ZoneId> site, MapAnalysis analysis) {
        Objects.requireNonNull(ref, "ref");
        Objects.requireNonNull(analysis, "analysis");
        return switch (ref) {
            case TemplateZoneRef.Site ignored -> requireSite(site);
            case TemplateZoneRef.OtherSite ignored -> otherSite(requireSite(site));
            case TemplateZoneRef.Entry e -> entryAt(analysis, templateSide, requireSite(site), e.index()).derivedZoneId();
            case TemplateZoneRef.Staging s -> stagingZoneId(entryAt(analysis, templateSide, requireSite(site), s.entryIndex()));
            case TemplateZoneRef.CtApproach ignored -> stagingZoneId(entryAt(analysis, Side.CT, requireSite(site), 0));
            case TemplateZoneRef.ControlPoint ignored -> analysis.controlPoint()
                    .orElseThrow(() -> new IllegalStateException("No control point on this map"));
            case TemplateZoneRef.Spawn s -> new ZoneId(s.side() + "_SPAWN");
        };
    }

    private static ZoneId requireSite(Optional<ZoneId> site) {
        return site.orElseThrow(() -> new IllegalStateException("This reference needs a site, but none was given"));
    }

    private static ZoneId otherSite(ZoneId site) {
        return site.equals(SiteCommitmentTracker.A_SITE) ? SiteCommitmentTracker.B_SITE : SiteCommitmentTracker.A_SITE;
    }

    private static SiteEntry entryAt(MapAnalysis analysis, Side side, ZoneId site, int index) {
        List<SiteEntry> entries = analysis.entriesFor(side, site);
        if (index >= entries.size()) {
            throw new IllegalStateException("Entry index " + index + " out of range for " + site + "/" + side
                    + " (" + entries.size() + " entries)");
        }
        return entries.get(index);
    }

    /**
     * Resolves a template predicate to a concrete {@link CallPredicate} against one
     * site (roadmap gate 2, §3.1/§4) — site-independent cases pass their wrapped
     * {@link CallPredicate} through unchanged; site-dependent cases resolve their
     * {@link TemplateZoneRef}(s) via {@link #resolve} first.
     *
     * @param predicate    the template predicate to resolve
     * @param templateSide the referencing template's own side
     * @param site         the site being instantiated for, if any
     * @param analysis     the analysis to resolve zone references against
     * @return the resolved, concrete predicate
     * @throws NullPointerException      if {@code predicate} or {@code analysis} is null
     * @throws IllegalStateException     if a contained zone reference fails to resolve
     *                                   (see {@link #resolve})
     * @throws UnsupportedOperationException if {@code predicate} is a {@link
     *                                   TemplatePredicate.BombPlantedAt} — resolving this
     *                                   case requires {@code BombPlantedInZone}, which
     *                                   does not exist yet at this point in the plan
     *                                   (it is added in a later task); wiring this case
     *                                   in is explicitly deferred, not a bug to work around
     */
    private static CallPredicate resolvePredicate(TemplatePredicate predicate, Side templateSide,
            Optional<ZoneId> site, MapAnalysis analysis) {
        Objects.requireNonNull(predicate, "predicate");
        return switch (predicate) {
            case TemplatePredicate.Literal l -> l.predicate();
            case TemplatePredicate.EnemyConfidenceAtLeast e -> new EnemyConfidenceInZoneAtLeast(
                    resolve(e.zone(), templateSide, site, analysis), e.threshold());
            case TemplatePredicate.ResistanceAtMost r -> new EstimatedResistanceAtMost(
                    resolve(r.zone(), templateSide, site, analysis),
                    r.alternatives().stream().map(a -> resolve(a, templateSide, site, analysis)).toList(),
                    r.level());
            case TemplatePredicate.BombPlantedAt ignored -> throw new UnsupportedOperationException(
                    "BombPlantedAt predicate resolution requires BombPlantedInZone, "
                            + "not yet available at this point in the plan - deferred to a later task");
            case TemplatePredicate.AllOf a -> new AllOf(a.children().stream()
                    .map(c -> resolvePredicate(c, templateSide, site, analysis)).toList());
            case TemplatePredicate.AnyOf a -> new AnyOf(a.children().stream()
                    .map(c -> resolvePredicate(c, templateSide, site, analysis)).toList());
        };
    }

    /**
     * Instantiates a self-contained template (every template except {@code
     * t-default}) into a real plan.
     *
     * @param template the template to instantiate
     * @param analysis the map's analysis
     * @param site     the site to instantiate for; must be present iff {@code
     *                 template.perSite()}
     * @param mapId    the plan's map id
     * @param revision the plan's content revision
     * @return the instantiated plan
     * @throws NullPointerException     if any argument except {@code site} is null
     * @throws IllegalArgumentException if {@code site.isPresent() != template.perSite()}
     * @throws IllegalStateException    if {@code analysis.eligibility()} marks this
     *                                  (template, site) combination ineligible, or a
     *                                  reference inside the template fails to
     *                                  resolve (see {@link #resolve})
     */
    public static GameplanPlan instantiateStandalone(GameplanTemplate template, MapAnalysis analysis,
            Optional<ZoneId> site, MapId mapId, String revision) {
        Objects.requireNonNull(template, "template");
        Objects.requireNonNull(analysis, "analysis");
        Objects.requireNonNull(site, "site");
        Objects.requireNonNull(mapId, "mapId");
        Objects.requireNonNull(revision, "revision");
        if (site.isPresent() != template.perSite()) {
            throw new IllegalArgumentException("site presence " + site.isPresent()
                    + " does not match template.perSite() " + template.perSite());
        }
        checkEligible(template, analysis, site);

        List<GameplanPhase> phases = new ArrayList<>();
        for (TemplatePhase templatePhase : template.phases()) {
            List<GameplanSlot> slots = new ArrayList<>();
            for (TemplateSlotGroup group : templatePhase.slotGroups()) {
                ZoneId target = resolve(group.target(), template.side(), site, analysis);
                Optional<UtilityObjective> utility = group.utility()
                        .map(u -> new UtilityObjective(u.kind(), resolve(u.target(), template.side(), site, analysis)));
                for (int i = 0; i < group.size(); i++) {
                    slots.add(new GameplanSlot("", target, utility));
                }
            }
            List<PhaseTransition> transitions = new ArrayList<>();
            for (TemplateTransition t : templatePhase.transitions()) {
                transitions.add(new PhaseTransition(t.targetPhaseId(), resolvePredicate(t.predicate(), template.side(), site, analysis), t.kind()));
            }
            String definitionId = template.id() + "-" + templatePhase.id();
            GameplanDefinition definition = new GameplanDefinition(definitionId, revision, mapId, template.side(),
                    definitionId, template.tags(), slots);
            phases.add(new GameplanPhase(templatePhase.id(), definition, transitions));
        }
        String planId = site.map(s -> template.id() + "-" + s.value()).orElse(template.id());
        return new GameplanPlan(planId, revision, mapId, template.side(), planId, phases, template.startPhaseId());
    }

    private static void checkEligible(GameplanTemplate template, MapAnalysis analysis, Optional<ZoneId> site) {
        Optional<String> siteValue = site.map(ZoneId::value);
        boolean eligible = analysis.eligibility().stream()
                .filter(e -> e.templateId().equals(template.id()) && e.site().equals(siteValue))
                .findFirst()
                .map(io.github.unofficialret3.cssim.engine.map.analysis.TemplateEligibility::eligible)
                .orElse(false);
        if (!eligible) {
            throw new IllegalStateException("Template " + template.id() + (site.isPresent() ? "/" + site.get() : "")
                    + " is not eligible on this map - check MapAnalysis.eligibility() before instantiating");
        }
    }
}
