package io.github.unofficialret3.cssim.engine.ai;

import java.util.Map;
import java.util.Objects;

/**
 * A versioned table of per-action, per-{@link Consideration} weights (roadmap F2),
 * loaded from {@code data/ai_weights.json} by {@link AiWeightsLoader} — the data half
 * of this project's Approach B choice (curve shape and applicability are
 * {@link ConsiderationRegistry}'s job in Java; only these numbers are external).
 *
 * @param revision       nonblank content revision, independent of the JSON schema
 *                        version — mirrors {@code WeaponCatalog}'s own field
 * @param weightsByAction weights keyed first by action name, then by consideration
 *                        name; a missing entry means weight {@code 0} (that
 *                        consideration doesn't count for that action)
 */
public record AiWeights(String revision, Map<String, Map<String, Double>> weightsByAction) {

    /**
     * Validates and copies a table.
     *
     * @throws NullPointerException     if an argument is null
     * @throws IllegalArgumentException if the revision is blank
     */
    public AiWeights {
        Objects.requireNonNull(revision, "revision");
        Objects.requireNonNull(weightsByAction, "weightsByAction");
        if (revision.isBlank()) {
            throw new IllegalArgumentException("revision must not be blank");
        }
        weightsByAction = weightsByAction.entrySet().stream()
                .collect(java.util.stream.Collectors.toUnmodifiableMap(Map.Entry::getKey, e -> Map.copyOf(e.getValue())));
    }

    /**
     * Returns the configured weight for one (action, consideration) pair.
     *
     * @param actionName        the action's name
     * @param considerationName the consideration's name
     * @return the configured weight, or {@code 0.0} if unconfigured
     */
    public double weight(String actionName, String considerationName) {
        return weightsByAction.getOrDefault(actionName, Map.of()).getOrDefault(considerationName, 0.0);
    }
}
