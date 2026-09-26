package io.github.unofficialret3.cssim.engine.tactics;

import io.github.unofficialret3.cssim.engine.core.Side;

import java.util.Objects;

/**
 * A small, closed vocabulary of analyzer concepts a template's slot/utility target
 * can reference (roadmap gate 2, §3.1) — deliberately not a general expression
 * language, so {@code TemplateInstantiator} stays a short, auditable switch.
 */
public sealed interface TemplateZoneRef
        permits TemplateZoneRef.Site, TemplateZoneRef.OtherSite, TemplateZoneRef.Entry,
        TemplateZoneRef.Staging, TemplateZoneRef.CtApproach, TemplateZoneRef.ControlPoint, TemplateZoneRef.Spawn {

    /** This template's own site parameter (only valid on a {@code perSite} template). */
    record Site() implements TemplateZoneRef {
    }

    /** The site that is not this template's own site parameter. */
    record OtherSite() implements TemplateZoneRef {
    }

    /** The {@code index}-th entry (0-based) into this template's own site, on this
     *  template's own side.
     *
     *  @param index the entry's position in {@code MapAnalysis.entriesFor(side, site)}
     */
    record Entry(int index) implements TemplateZoneRef {
        /** @throws IllegalArgumentException if {@code index} is negative */
        public Entry {
            if (index < 0) throw new IllegalArgumentException("index must be nonnegative, was " + index);
        }
    }

    /** The {@code entryIndex}-th entry's staging point, as a single-cell zone.
     *
     *  @param entryIndex the entry's position in {@code MapAnalysis.entriesFor(side, site)}
     */
    record Staging(int entryIndex) implements TemplateZoneRef {
        /** @throws IllegalArgumentException if {@code entryIndex} is negative */
        public Staging {
            if (entryIndex < 0) throw new IllegalArgumentException("entryIndex must be nonnegative, was " + entryIndex);
        }
    }

    /** This template's own site's primary (index-0) CT entry — used to target
     *  utility at the CT approach into the site, regardless of this template's
     *  own side. */
    record CtApproach() implements TemplateZoneRef {
    }

    /** The map's control point (only resolvable when {@code MapAnalysis.controlPoint()}
     *  is present — a template referencing this must be gated ineligible otherwise). */
    record ControlPoint() implements TemplateZoneRef {
    }

    /** A side's spawn zone.
     *
     *  @param side the spawning side
     */
    record Spawn(Side side) implements TemplateZoneRef {
        /** @throws NullPointerException if {@code side} is null */
        public Spawn {
            Objects.requireNonNull(side, "side");
        }
    }
}
