package io.github.unofficialret3.cssim.engine.map.analysis;

import java.util.Objects;
import java.util.Optional;

/**
 * Whether one tactic template is eligible on one map/site, and why not when it
 * isn't (roadmap gate 2, §1/§2.7) — a hard gate, never silently defaulted; the map
 * editor's eligibility layer and the template instantiator both read this directly
 * rather than re-deriving eligibility themselves.
 *
 * @param templateId the template this eligibility result is for
 * @param site       the site this result is for, empty for a template that isn't
 *                   per-site (e.g. Default, heavy mid)
 * @param eligible   whether the template can be instantiated here
 * @param reason     a short human-readable reason, always present — the positive
 *                   reason when eligible (e.g. "2 disjoint CT entries"), the
 *                   blocking reason when not (e.g. "single CT entry via B_LONG")
 */
public record TemplateEligibility(String templateId, Optional<String> site, boolean eligible, String reason) {

    /**
     * Validates this result.
     *
     * @throws NullPointerException     if any argument is null
     * @throws IllegalArgumentException if {@code templateId} or {@code reason} is
     *                                  blank
     */
    public TemplateEligibility {
        Objects.requireNonNull(templateId, "templateId");
        Objects.requireNonNull(site, "site");
        Objects.requireNonNull(reason, "reason");
        if (templateId.isBlank()) {
            throw new IllegalArgumentException("templateId must not be blank");
        }
        if (reason.isBlank()) {
            throw new IllegalArgumentException("reason must not be blank");
        }
    }
}
