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
        TemplateZoneRef.Staging, TemplateZoneRef.CtApproach, TemplateZoneRef.ControlPoint, TemplateZoneRef.Spawn,
        TemplateZoneRef.ControlPointOrRotationMidpoint, TemplateZoneRef.LiteralZone, TemplateZoneRef.OpposingEntry {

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

    /** The control point if the map has one; otherwise the CT rotation path's
     *  midpoint cell if a rotation path exists; otherwise {@code CT_SPAWN}. Used
     *  where geometry the referencing template's own eligibility doesn't guarantee
     *  (e.g. a control point) needs a well-defined fallback instead of failing. */
    record ControlPointOrRotationMidpoint() implements TemplateZoneRef {
    }

    /** A literal, already-concrete zone id (e.g. {@code "A_SITE"}) — the escape hatch
     *  for a non-{@code perSite} template that still needs to name a specific site
     *  directly, since it has no {@code site} parameter to build {@link Site}/{@link
     *  OtherSite} from.
     *
     *  @param zoneId the literal zone id
     */
    record LiteralZone(String zoneId) implements TemplateZoneRef {
        /** @throws IllegalArgumentException if {@code zoneId} is blank */
        public LiteralZone {
            if (zoneId == null || zoneId.isBlank()) throw new IllegalArgumentException("zoneId must not be blank");
        }
    }

    /** The {@code index}-th entry into this template's own site, on the *opposite*
     *  side from the referencing template's own side — e.g. a CT template's group
     *  moving into a T-side contact point ("explore into T territory").
     *
     *  @param index the entry's position in {@code MapAnalysis.entriesFor(otherSide, site)}
     */
    record OpposingEntry(int index) implements TemplateZoneRef {
        /** @throws IllegalArgumentException if {@code index} is negative */
        public OpposingEntry {
            if (index < 0) throw new IllegalArgumentException("index must be nonnegative, was " + index);
        }
    }
}
