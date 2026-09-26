package io.github.unofficialret3.cssim.engine.tactics;

import java.util.List;
import java.util.Objects;

/**
 * The template counterpart of {@link CallPredicate} (roadmap gate 2, §3.1/§4): the
 * site-independent cases wrap a literal {@link CallPredicate} directly (used
 * as-is, unresolved); the site-dependent cases carry {@link TemplateZoneRef}s
 * instead of literal {@link io.github.unofficialret3.cssim.engine.map.ZoneId}s,
 * resolved against a specific site only at instantiation time (see {@code
 * TemplateInstantiator#resolvePredicate}).
 */
public sealed interface TemplatePredicate
        permits TemplatePredicate.Literal, TemplatePredicate.EnemyConfidenceAtLeast,
        TemplatePredicate.ResistanceAtMost, TemplatePredicate.BombPlantedAt,
        TemplatePredicate.AllOf, TemplatePredicate.AnyOf {

    /** Wraps a {@link CallPredicate} that needs no zone resolution (e.g. {@link
     *  OwnSurvivorCount}, {@link ElapsedRoundTicksAtLeast}, {@link BombStateIs},
     *  {@link TeammateReady}, {@link UtilityEffectReady}). */
    record Literal(CallPredicate predicate) implements TemplatePredicate {
        /** @throws NullPointerException if {@code predicate} is null */
        public Literal {
            Objects.requireNonNull(predicate, "predicate");
        }
    }

    /** Template counterpart of {@link EnemyConfidenceInZoneAtLeast}. */
    record EnemyConfidenceAtLeast(TemplateZoneRef zone, double threshold) implements TemplatePredicate {
        /** @throws NullPointerException if {@code zone} is null */
        public EnemyConfidenceAtLeast {
            Objects.requireNonNull(zone, "zone");
        }
    }

    /** Template counterpart of {@link EstimatedResistanceAtMost}. */
    record ResistanceAtMost(TemplateZoneRef zone, List<TemplateZoneRef> alternatives, ResistanceLevel level)
            implements TemplatePredicate {
        /** @throws NullPointerException if any argument, or any element of {@code
         *          alternatives}, is null */
        public ResistanceAtMost {
            Objects.requireNonNull(zone, "zone");
            alternatives = List.copyOf(Objects.requireNonNull(alternatives, "alternatives"));
            Objects.requireNonNull(level, "level");
        }
    }

    /** Template counterpart of {@link BombPlantedInZone}. */
    record BombPlantedAt(TemplateZoneRef zone) implements TemplatePredicate {
        /** @throws NullPointerException if {@code zone} is null */
        public BombPlantedAt {
            Objects.requireNonNull(zone, "zone");
        }
    }

    /** Template counterpart of {@link AllOf} — 2-4 children, same bound. */
    record AllOf(List<TemplatePredicate> children) implements TemplatePredicate {
        /** @throws IllegalArgumentException if {@code children} does not contain 2-4 entries */
        public AllOf {
            children = List.copyOf(Objects.requireNonNull(children, "children"));
            if (children.size() < 2 || children.size() > 4) {
                throw new IllegalArgumentException("AllOf needs 2-4 predicates, got " + children.size());
            }
        }
    }

    /** Template counterpart of {@link AnyOf} — 2-4 children, same bound. */
    record AnyOf(List<TemplatePredicate> children) implements TemplatePredicate {
        /** @throws IllegalArgumentException if {@code children} does not contain 2-4 entries */
        public AnyOf {
            children = List.copyOf(Objects.requireNonNull(children, "children"));
            if (children.size() < 2 || children.size() > 4) {
                throw new IllegalArgumentException("AnyOf needs 2-4 predicates, got " + children.size());
            }
        }
    }
}
