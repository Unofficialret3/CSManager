package io.github.unofficialret3.cssim.tools.mapeditor;

/**
 * One zoneLegend entry in a B1 map file: a paintable named area (a bomb site, a callout,
 * ...) identified by a single character, matching {@code engine.map.GridMapLoader}'s
 * zoneLegend schema exactly. Rendering color is derived from the palette's position, not
 * stored here, same reasoning as {@link CellType}.
 *
 * @param symbol   the single zoneLegend character this type paints, e.g. {@code 'A'}
 * @param zoneName the zone's name as it will appear in {@code engine.map.ZoneId}, or
 *                 {@code null} for "not part of any zone" — every map needs exactly one
 *                 such entry, {@link #NONE}, since {@code zoneLegend} must cover every
 *                 character used in the {@code zones} grid
 */
public record ZoneType(char symbol, String zoneName) {

    /**
     * Validates this zone type.
     *
     * @throws IllegalArgumentException if {@code zoneName} is present but blank
     */
    public ZoneType {
        if (zoneName != null && zoneName.isBlank()) {
            throw new IllegalArgumentException("zoneName must be null or non-blank, not blank");
        }
    }

    /** Every new map starts entirely outside any zone, painted with this symbol. */
    public static final ZoneType NONE = new ZoneType('.', null);
}
