package io.github.unofficialret3.cssim.engine.tactics;

import io.github.unofficialret3.cssim.engine.igl.SiteCommitmentTracker;
import io.github.unofficialret3.cssim.engine.map.MapId;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import io.github.unofficialret3.cssim.engine.map.analysis.MapAnalysis;

import io.github.unofficialret3.cssim.engine.data.JsonParser;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;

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
     * Instantiates every eligible template for one map, reading templates from a
     * real filesystem directory. Delegates to the {@link #instantiateAll(MapAnalysis,
     * MapId, String, Function)} overload with a reader that resolves {@code
     * templatesDir.resolve(id + ".json")}, so there is exactly one real
     * implementation.
     *
     * @param analysis    the map's analysis
     * @param mapId       the plans' map id
     * @param revision    the plans' content revision
     * @param templatesDir directory containing the seven bundled template JSON files
     * @return every eligible instantiated plan, T and CT together; always includes
     *         {@code t-default} if {@code t-default} itself is eligible
     * @throws NullPointerException  if any argument is null
     * @throws UncheckedIOException  if a required template file cannot be read
     * @throws IllegalStateException if {@code t-default}, {@code t-push} or {@code
     *                                t-split} (needed to build Default) fails to load
     */
    public static List<GameplanPlan> instantiateAll(MapAnalysis analysis, MapId mapId, String revision, Path templatesDir) {
        Objects.requireNonNull(templatesDir, "templatesDir");
        return instantiateAll(analysis, mapId, revision, id -> {
            try {
                return Files.readString(templatesDir.resolve(id + ".json"));
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        });
    }

    /**
     * Instantiates every eligible template for one map, reading each template's
     * JSON through a caller-supplied function instead of a filesystem directory —
     * the entry point for bundled callers (e.g. {@code batch.MatchInputs}'
     * template-sourced pool entries) where template content is a classpath
     * resource, not a real {@link Path}.
     *
     * @param analysis           the map's analysis
     * @param mapId              the plans' map id
     * @param revision           the plans' content revision
     * @param templateJsonReader maps a bare template id (e.g. {@code "t-push"}, no
     *                           {@code .json} suffix) to that template's JSON
     *                           content; acquiring the content (bundled or
     *                           filesystem, with whatever path/extension
     *                           convention applies) is the caller's job
     * @return every eligible instantiated plan, T and CT together; always includes
     *         {@code t-default} if {@code t-default} itself is eligible
     * @throws NullPointerException  if any argument is null
     * @throws IllegalStateException if {@code t-default}, {@code t-push} or {@code
     *                                t-split} (needed to build Default) fails to load
     */
    public static List<GameplanPlan> instantiateAll(MapAnalysis analysis, MapId mapId, String revision,
            Function<String, String> templateJsonReader) {
        Objects.requireNonNull(analysis, "analysis");
        Objects.requireNonNull(mapId, "mapId");
        Objects.requireNonNull(revision, "revision");
        Objects.requireNonNull(templateJsonReader, "templateJsonReader");

        List<GameplanPlan> result = new ArrayList<>();
        for (CatalogEntry entry : STANDALONE_CATALOG) {
            GameplanTemplate template = TemplateJson.decode(JsonParser.parse(templateJsonReader.apply(entry.templateId())));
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
            GameplanTemplate defaultTemplate = TemplateJson.decode(JsonParser.parse(templateJsonReader.apply("t-default")));
            GameplanTemplate pushTemplate = TemplateJson.decode(JsonParser.parse(templateJsonReader.apply("t-push")));
            GameplanTemplate splitTemplate = TemplateJson.decode(JsonParser.parse(templateJsonReader.apply("t-split")));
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
