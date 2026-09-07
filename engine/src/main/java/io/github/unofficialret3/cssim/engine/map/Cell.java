package io.github.unofficialret3.cssim.engine.map;

/**
 * A single grid cell (roadmap 1.5): ~32 units square, the engine's unit of space.
 *
 * @param walkable    whether a player can stand or move on this cell
 * @param blocksSight whether line of sight is blocked at this cell (raycast LOS, B5)
 * @param zoneId      the named zone this cell belongs to, or {@code null} if it isn't
 *                    part of any zone (e.g. an outer wall)
 * @param cover       whether this cell is cover — walkable and sight-blocking, e.g. a
 *                    crate — as opposed to a plain wall (not walkable) or open floor
 *                    (not sight-blocking)
 */
public record Cell(boolean walkable, boolean blocksSight, ZoneId zoneId, boolean cover) {
}
