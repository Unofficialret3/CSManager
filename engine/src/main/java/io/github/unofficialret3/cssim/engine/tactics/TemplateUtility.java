package io.github.unofficialret3.cssim.engine.tactics;

import io.github.unofficialret3.cssim.engine.core.UtilityKind;

import java.util.Objects;

/**
 * A template slot group's requested utility (roadmap gate 2, §3.1) — the template
 * counterpart of {@link UtilityObjective}, with a {@link TemplateZoneRef} target
 * instead of a literal {@link io.github.unofficialret3.cssim.engine.map.ZoneId}.
 *
 * @param kind   the utility kind to throw
 * @param target where to throw it
 */
public record TemplateUtility(UtilityKind kind, TemplateZoneRef target) {

    /** @throws NullPointerException if either argument is null */
    public TemplateUtility {
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(target, "target");
    }
}
