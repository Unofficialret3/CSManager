package io.github.unofficialret3.cssim.engine.tactics;

import io.github.unofficialret3.cssim.engine.igl.SiteCommitmentTracker;
import io.github.unofficialret3.cssim.engine.map.MapId;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import io.github.unofficialret3.cssim.engine.map.analysis.MapAnalysis;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Instantiates every eligible one of gate 2's fixed seven templates as a
 * round-start-selectable {@link GameplanPlan} for one map (roadmap gate 2, §7) —
 * the single place that knows the full template catalog, reused by {@code
 * batch.MatchInputs}' template-sourced pool entries and any future consumer.
 */
public final class TemplatePoolAssembler {

    /** One catalog entry: a template's id and whether it's per-site. */
    private record CatalogEntry(String templateId, boolean perSite) {
    }

    /** The fixed seven templates this plan's brainstorm decided on (roadmap gate 2, §1).
     *  {@code t-default} is handled separately ({@link TemplateInstantiator#instantiateDefault}),
     *  since it isn't a standalone instantiation. */
    private static final List<CatalogEntry> STANDALONE_CATALOG = List.of(
            new CatalogEntry("t-push", true), new CatalogEntry("t-split", true),
            new CatalogEntry("ct-heavy", true), new CatalogEntry("ct-heavy-mid", false),
            new CatalogEntry("ct-explore", true), new CatalogEntry("ct-retake", true));

    private TemplatePoolAssembler() {
    }

    /**
     * Instantiates every eligible template for one map.
     *
     * @param analysis    the map's analysis
     * @param mapId       the plans' map id
     * @param revision    the plans' content revision
     * @param templatesDir directory containing the seven bundled template JSON files
     * @return every eligible instantiated plan, T and CT together; always includes
     *         {@code t-default} if {@code t-default} itself is eligible
     * @throws NullPointerException  if any argument is null
     * @throws IllegalStateException if {@code t-default}, {@code t-push} or {@code
     *                                t-split} (needed to build Default) fails to load
     */
    public static List<GameplanPlan> instantiateAll(MapAnalysis analysis, MapId mapId, String revision, Path templatesDir) {
        Objects.requireNonNull(analysis, "analysis");
        Objects.requireNonNull(mapId, "mapId");
        Objects.requireNonNull(revision, "revision");
        Objects.requireNonNull(templatesDir, "templatesDir");

        List<GameplanPlan> result = new ArrayList<>();
        for (CatalogEntry entry : STANDALONE_CATALOG) {
            GameplanTemplate template = TemplateJson.load(templatesDir.resolve(entry.templateId() + ".json"));
            if (entry.perSite()) {
                for (ZoneId site : List.of(SiteCommitmentTracker.A_SITE, SiteCommitmentTracker.B_SITE)) {
                    if (isEligible(analysis, entry.templateId(), Optional.of(site.value()))) {
                        result.add(TemplateInstantiator.instantiateStandalone(template, analysis, Optional.of(site),
                                mapId, revision));
                    }
                }
            } else if (isEligible(analysis, entry.templateId(), Optional.empty())) {
                result.add(TemplateInstantiator.instantiateStandalone(template, analysis, Optional.empty(), mapId, revision));
            }
        }
        if (isEligible(analysis, "t-default", Optional.empty())) {
            GameplanTemplate defaultTemplate = TemplateJson.load(templatesDir.resolve("t-default.json"));
            GameplanTemplate pushTemplate = TemplateJson.load(templatesDir.resolve("t-push.json"));
            GameplanTemplate splitTemplate = TemplateJson.load(templatesDir.resolve("t-split.json"));
            result.add(TemplateInstantiator.instantiateDefault(defaultTemplate, pushTemplate, splitTemplate,
                    analysis, mapId, revision));
        }
        return result;
    }

    private static boolean isEligible(MapAnalysis analysis, String templateId, Optional<String> site) {
        return analysis.eligibility().stream()
                .anyMatch(e -> e.templateId().equals(templateId) && e.site().equals(site) && e.eligible());
    }
}
