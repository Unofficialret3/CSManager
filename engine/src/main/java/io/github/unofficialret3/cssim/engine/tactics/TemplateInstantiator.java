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
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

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
        if (!analysis.ctRotationPathCells().isEmpty()) {
            GridPosition midpoint = analysis.ctRotationPathCells().get(analysis.ctRotationPathCells().size() / 2);
            result.put(new ZoneId("__derived:ROTATION_MIDPOINT"), List.of(midpoint));
        }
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
            case TemplateZoneRef.ControlPointOrRotationMidpoint ignored -> analysis.controlPoint()
                    .orElseGet(() -> analysis.ctRotationPathCells().isEmpty()
                            ? new ZoneId("CT_SPAWN")
                            : new ZoneId("__derived:ROTATION_MIDPOINT"));
            case TemplateZoneRef.LiteralZone z -> new ZoneId(z.zoneId());
            case TemplateZoneRef.OpposingEntry e -> entryAt(analysis, opposite(templateSide), requireSite(site), e.index()).derivedZoneId();
        };
    }

    /**
     * Returns the side opposite {@code side} — used by {@link
     * TemplateZoneRef.OpposingEntry} to resolve against the referencing template's
     * non-own side.
     *
     * @param side the side to invert
     * @return {@link Side#CT} if {@code side} is {@link Side#T}, otherwise {@link Side#T}
     * @throws NullPointerException if {@code side} is null
     */
    private static Side opposite(Side side) {
        Objects.requireNonNull(side, "side");
        return side == Side.T ? Side.CT : Side.T;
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
     * Resolves a {@link TemplatePredicate} into a concrete {@link CallPredicate} — the
     * predicate counterpart of {@link #resolve(TemplateZoneRef, Side, Optional,
     * MapAnalysis)}, needed for exactly the same reason: a predicate referencing "the
     * other site" isn't concrete until instantiated for a specific site.
     *
     * @param predicate    the template predicate to resolve
     * @param templateSide the referencing template's own side
     * @param site         the site being instantiated for, if any
     * @param analysis     the analysis to resolve zone references against
     * @return the resolved, concrete predicate
     * @throws NullPointerException  if {@code predicate} or {@code analysis} is null
     * @throws IllegalStateException if a contained {@link TemplateZoneRef} fails to
     *                                resolve (see {@link #resolve})
     */
    static CallPredicate resolvePredicate(TemplatePredicate predicate, Side templateSide, Optional<ZoneId> site,
            MapAnalysis analysis) {
        Objects.requireNonNull(predicate, "predicate");
        Objects.requireNonNull(analysis, "analysis");
        return switch (predicate) {
            case TemplatePredicate.Literal l -> l.predicate();
            case TemplatePredicate.EnemyConfidenceAtLeast e ->
                    new EnemyConfidenceInZoneAtLeast(resolve(e.zone(), templateSide, site, analysis), e.threshold());
            case TemplatePredicate.ResistanceAtMost r -> new EstimatedResistanceAtMost(
                    resolve(r.zone(), templateSide, site, analysis),
                    r.alternatives().stream().map(z -> resolve(z, templateSide, site, analysis)).toList(), r.level());
            case TemplatePredicate.BombPlantedAt b -> new BombPlantedInZone(resolve(b.zone(), templateSide, site, analysis));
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

        List<GameplanPhase> phases = instantiatePhases(template, analysis, site, "", revision, mapId);
        String planId = site.map(s -> template.id() + "-" + s.value()).orElse(template.id());
        return new GameplanPlan(planId, revision, mapId, template.side(), planId, phases, template.startPhaseId());
    }

    /**
     * Builds one template's phases into concrete {@link GameplanPhase}s, resolving
     * every zone reference, predicate, and outgoing transition target against a
     * specific site — the shared core behind {@link #instantiateStandalone} (empty
     * prefix) and {@link #instantiateDefault} (a per-follow-up prefix, so a merged
     * template's phases don't collide with another follow-up's or Default's own).
     *
     * @param template      the template whose phases to build
     * @param analysis      the map's analysis
     * @param site          the site being instantiated for, if any
     * @param phaseIdPrefix prepended to every phase id this template produces, and
     *                      to every one of its own transitions' target phase id
     *                      (empty string for no prefix)
     * @param revision      the plan's content revision
     * @param mapId         the plan's map id
     * @return this template's phases, in template order
     * @throws NullPointerException  if any argument except {@code site} is null
     * @throws IllegalStateException if a reference inside the template fails to
     *                                resolve (see {@link #resolve})
     */
    private static List<GameplanPhase> instantiatePhases(GameplanTemplate template, MapAnalysis analysis,
            Optional<ZoneId> site, String phaseIdPrefix, String revision, MapId mapId) {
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
                String prefixedTarget = phaseIdPrefix.isEmpty() ? t.targetPhaseId() : phaseIdPrefix + t.targetPhaseId();
                CallPredicate resolvedPredicate = resolvePredicate(t.predicate(), template.side(), site, analysis);
                transitions.add(new PhaseTransition(prefixedTarget, resolvedPredicate, t.kind()));
            }
            String phaseId = phaseIdPrefix + templatePhase.id();
            String definitionId = template.id() + "-" + templatePhase.id() + site.map(s -> "-" + s.value()).orElse("");
            GameplanDefinition definition = new GameplanDefinition(definitionId, revision, mapId, template.side(),
                    definitionId, template.tags(), slots);
            phases.add(new GameplanPhase(phaseId, definition, transitions));
        }
        return phases;
    }

    /**
     * Reports whether one template/site combination is eligible on this map, per
     * {@link MapAnalysis#eligibility()} — a template/site pair with no matching
     * {@link io.github.unofficialret3.cssim.engine.map.analysis.TemplateEligibility}
     * entry is treated as ineligible, never assumed eligible by default.
     *
     * @param template the template to check
     * @param analysis the map's analysis
     * @param site     the site being checked, if any
     * @return {@code true} iff a matching eligibility entry exists and is eligible
     * @throws NullPointerException if any argument except {@code site} is null
     */
    private static boolean isEligible(GameplanTemplate template, MapAnalysis analysis, Optional<ZoneId> site) {
        Optional<String> siteValue = site.map(ZoneId::value);
        return analysis.eligibility().stream()
                .filter(e -> e.templateId().equals(template.id()) && e.site().equals(siteValue))
                .findFirst()
                .map(io.github.unofficialret3.cssim.engine.map.analysis.TemplateEligibility::eligible)
                .orElse(false);
    }

    /**
     * Guards instantiation of an ineligible template/site combination.
     *
     * @param template the template to check
     * @param analysis the map's analysis
     * @param site     the site being checked, if any
     * @throws NullPointerException  if any argument except {@code site} is null
     * @throws IllegalStateException if {@link #isEligible} reports {@code false}
     */
    private static void checkEligible(GameplanTemplate template, MapAnalysis analysis, Optional<ZoneId> site) {
        if (!isEligible(template, analysis, site)) {
            throw new IllegalStateException("Template " + template.id() + (site.isPresent() ? "/" + site.get() : "")
                    + " is not eligible on this map - check MapAnalysis.eligibility() before instantiating");
        }
    }

    /**
     * Instantiates T's Default plan: its own {@code gather} phase merged with every
     * eligible push/split follow-up's phases, linked by {@code CALLER_ISSUED}
     * transitions the new {@code MidRoundCaller} (Phase 4) will score among (roadmap
     * gate 2, §3/§9's refinement note — see this plan's Phase 3 introduction).
     *
     * @param defaultTemplate the {@code t-default} template (must not be {@code perSite})
     * @param pushTemplate    the {@code t-push} template (must be {@code perSite})
     * @param splitTemplate   the {@code t-split} template (must be {@code perSite})
     * @param analysis        the map's analysis
     * @param mapId           the plan's map id
     * @param revision        the plan's content revision
     * @return the merged plan; a push/split instance ineligible on this map (per
     *         {@code analysis.eligibility()}) is neither instantiated nor left as a
     *         dangling transition target in {@code gather}
     * @throws NullPointerException     if any argument is null
     * @throws IllegalArgumentException if {@code defaultTemplate.perSite()} is true
     * @throws IllegalStateException    if {@code t-default} itself is ineligible on
     *                                   this map
     */
    public static GameplanPlan instantiateDefault(GameplanTemplate defaultTemplate, GameplanTemplate pushTemplate,
            GameplanTemplate splitTemplate, MapAnalysis analysis, MapId mapId, String revision) {
        Objects.requireNonNull(defaultTemplate, "defaultTemplate");
        Objects.requireNonNull(pushTemplate, "pushTemplate");
        Objects.requireNonNull(splitTemplate, "splitTemplate");
        Objects.requireNonNull(analysis, "analysis");
        Objects.requireNonNull(mapId, "mapId");
        Objects.requireNonNull(revision, "revision");
        if (defaultTemplate.perSite()) {
            throw new IllegalArgumentException("defaultTemplate must not be perSite");
        }
        checkEligible(defaultTemplate, analysis, Optional.empty());

        List<GameplanPhase> mergedPhases = new ArrayList<>();
        Set<String> mergedPhaseIds = new LinkedHashSet<>();
        for (ZoneId site : List.of(SiteCommitmentTracker.A_SITE, SiteCommitmentTracker.B_SITE)) {
            String letter = site.equals(SiteCommitmentTracker.A_SITE) ? "a" : "b";
            for (GameplanTemplate followUp : List.of(pushTemplate, splitTemplate)) {
                if (isEligible(followUp, analysis, Optional.of(site))) {
                    var phases = instantiatePhases(followUp, analysis, Optional.of(site),
                            followUp.id() + "-" + letter + "-", revision, mapId);
                    mergedPhases.addAll(phases);
                    phases.forEach(p -> mergedPhaseIds.add(p.id()));
                }
            }
        }

        List<GameplanPhase> gatherPhases = instantiatePhases(defaultTemplate, analysis, Optional.empty(), "", revision, mapId);
        Set<String> gatherPhaseIds = gatherPhases.stream().map(GameplanPhase::id)
                .collect(java.util.stream.Collectors.toCollection(LinkedHashSet::new));
        List<GameplanPhase> filteredGatherPhases = gatherPhases.stream()
                .map(phase -> new GameplanPhase(phase.id(), phase.definition(),
                        phase.transitions().stream()
                                .filter(t -> mergedPhaseIds.contains(t.targetPhaseId())
                                        || gatherPhaseIds.contains(t.targetPhaseId()))
                                .toList()))
                .toList();

        List<GameplanPhase> allPhases = new ArrayList<>(filteredGatherPhases);
        allPhases.addAll(mergedPhases);
        return new GameplanPlan(defaultTemplate.id(), revision, mapId, defaultTemplate.side(), defaultTemplate.id(),
                allPhases, defaultTemplate.startPhaseId());
    }
}
