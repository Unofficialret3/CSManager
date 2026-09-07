package io.github.unofficialret3.cssim.engine.map;

/**
 * A {@link SightBlocker} backed by a map's static geometry — walls and cover cells with
 * {@link Cell#blocksSight()} set. Every {@link LineOfSight} query for a live match should
 * include one of these for the map being played on; dynamic occluders (smokes, Block H)
 * are added alongside it as additional list entries, not as a special case.
 *
 * @param map the map whose {@link Cell#blocksSight()} flags this blocker reports
 */
public record StaticSightBlocker(GridMap map) implements SightBlocker {

    @Override
    public boolean isBlocked(GridPosition cell) {
        return map.cellAt(cell.x(), cell.y()).blocksSight();
    }
}
