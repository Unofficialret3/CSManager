package io.github.unofficialret3.cssim.tools.mapeditor;

import java.util.Objects;

/**
 * One legend entry in a B1 map file: a paintable cell "material" (floor, wall, cover, ...)
 * identified by a single character, matching {@code engine.map.GridMapLoader}'s legend
 * schema exactly. Rendering color is derived from the palette's position, not stored here
 * (the JSON format has no color field, and the engine never renders anything).
 *
 * @param symbol      the single legend character this type paints, e.g. {@code '#'}
 * @param name        a human-readable label shown in the editor's palette
 * @param walkable    whether a player can stand or move on this cell
 * @param blocksSight whether this cell blocks line of sight
 * @param cover       whether this cell is cover (walkable and sight-blocking, e.g. a crate)
 */
public record CellType(char symbol, String name, boolean walkable, boolean blocksSight, boolean cover) {

    /**
     * Validates this cell type.
     *
     * @throws NullPointerException     if {@code name} is null
     * @throws IllegalArgumentException if {@code name} is blank
     */
    public CellType {
        Objects.requireNonNull(name, "name");
        if (name.isBlank()) {
            throw new IllegalArgumentException("name must not be blank");
        }
    }

    /** The B1 convention for open, walkable floor — every new map starts filled with this. */
    public static final CellType DEFAULT_OPEN = new CellType('.', "Open", true, false, false);

    /** The B1 convention for a solid, sight-blocking wall. */
    public static final CellType DEFAULT_WALL = new CellType('#', "Wall", false, true, false);

    /** The B1 convention for cover: walkable, but still blocks sight (e.g. a crate). */
    public static final CellType DEFAULT_COVER = new CellType('o', "Cover", true, true, true);
}
