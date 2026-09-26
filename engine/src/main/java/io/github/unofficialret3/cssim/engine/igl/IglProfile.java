package io.github.unofficialret3.cssim.engine.igl;

import io.github.unofficialret3.cssim.engine.tactics.TacticArchetype;

import java.util.List;
import java.util.Objects;

/**
 * One player's IGL leadership style (roadmap I, P5's I3/I5): canonical ordered tag
 * preferences, risk tolerance, adaptability, and patience. Every player gets a valid profile,
 * even when not currently designated (roadmap I §5) — a designation change never
 * needs new data, only a different lookup.
 *
 * @param tagPreferenceOrder this player's {@link TacticArchetype} tags, ranked most-
 *                           to-least preferred; may be empty or a partial ranking —
 *                           not every archetype need be ranked
 * @param riskTolerance      a bipolar lean in {@code [-1, 1]}, matching {@code
 *                           Disposition}'s own convention: {@code -1} risk-averse,
 *                           {@code +1} risk-seeking
 * @param adaptability       a unipolar rate in {@code [0, 1]}: how quickly
 *                           accumulated evidence changes this player's preference for
 *                           repeating or abandoning a style. Validated and stored now;
 *                           not read until Block I's P9 tendency memory exists.
 * @param patience           how long this IGL is willing to keep defaulting before
 *                           forcing a call — separate from {@code riskTolerance},
 *                           which governs how much evidence is needed to commit, not
 *                           how long they're willing to wait for it (roadmap gate 2,
 *                           §4.3/§4.5).
 */
public record IglProfile(List<TacticArchetype> tagPreferenceOrder, double riskTolerance, double adaptability,
        double patience) {

    /** No ranked preferences, no risk lean, no adaptability, neutral patience — the default for
     *  legacy roster JSON and fixtures that don't care about IGL personality. */
    public static final IglProfile NEUTRAL = new IglProfile(List.of(), 0.0, 0.0, 0.5);

    /**
     * Backward-compatible overload defaulting {@code patience} to neutral (0.5) —
     * every call site written before gate 2 keeps compiling unchanged.
     *
     * @param tagPreferenceOrder tie-breaking taste among viable options
     * @param riskTolerance      {@code [-1, 1]}
     * @param adaptability       {@code [0, 1]}
     */
    public IglProfile(List<TacticArchetype> tagPreferenceOrder, double riskTolerance, double adaptability) {
        this(tagPreferenceOrder, riskTolerance, adaptability, 0.5);
    }

    /**
     * Validates and defensively copies a profile.
     *
     * @throws NullPointerException     if {@code tagPreferenceOrder} or any of its
     *                                  elements is null
     * @throws IllegalArgumentException if {@code tagPreferenceOrder} contains a
     *                                  duplicate tag, or any numeric field is out of range
     */
    public IglProfile {
        tagPreferenceOrder = List.copyOf(Objects.requireNonNull(tagPreferenceOrder, "tagPreferenceOrder"));
        for (int i = 0; i < tagPreferenceOrder.size(); i++) {
            for (int j = 0; j < i; j++) {
                if (tagPreferenceOrder.get(i) == tagPreferenceOrder.get(j)) {
                    throw new IllegalArgumentException("Duplicate tag in tagPreferenceOrder: " + tagPreferenceOrder.get(i));
                }
            }
        }
        requireRange("riskTolerance", riskTolerance, -1, 1);
        requireRange("adaptability", adaptability, 0, 1);
        requireRange("patience", patience, 0, 1);
    }

    private static void requireRange(String name, double value, double min, double max) {
        if (!Double.isFinite(value) || value < min || value > max) {
            throw new IllegalArgumentException(name + " must be in [" + min + ", " + max + "], was " + value);
        }
    }
}
