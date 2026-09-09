package io.github.unofficialret3.cssim.viewer;

import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.map.*;

/** Scripted movement only; actual damage, perception and timing use the real scheduler. */
final class CombatLab implements RoundDriver {
    private final GridMap map;
    private final boolean support;
    private int tick;
    private boolean retreating;

    /** Internal viewer fixture; never used by standard batch rounds. */
    CombatLab(GridMap map, boolean support) { this.map = map; this.support = support; }

    /** Internal initial placement keeps unused teammates in separate enclosed rooms. */
    static GridPosition spawn(int index, boolean support) {
        if (index == 0) return new GridPosition(7, 8);
        if (index == 5) return new GridPosition(13, 8);
        if (index == 1 && support) return new GridPosition(7, 10);
        return new GridPosition(index < 5 ? index + 1 : index + 9, 1);
    }

    /**
     * Retreats the peeker after damage, or moves the support player into the fight.
     * @param round current lab round
     * @throws java.util.NoSuchElementException if the fixture's retreat or support route is unreachable
     */
    @Override
    public void advanceOneTick(RoundState round) {
        Player peeker = round.players().getFirst();
        if (!support && peeker.alive() && peeker.health() < Player.FULL_HEALTH && !retreating) {
            route(peeker, new GridPosition(7, 5));
            retreating = true;
        }
        if (support && tick == 3) route(round.players().get(1), new GridPosition(8, 9));
        for (Player player : round.players()) if (player.alive()) player.mover().advanceOneTick();
        tick++;
    }

    /**
     * Keeps gaze independent of movement so backing away does not imply turning around.
     * @param playerId fixture player
     * @return facing in degrees
     * @throws IllegalArgumentException if playerId is outside the fixture
     * @throws NullPointerException if playerId is null
     */
    @Override
    public double facingDegrees(PlayerId playerId) {
        int id = playerId.value();
        if (id < 1 || id > 10) throw new IllegalArgumentException("Unknown lab player " + id);
        if (id == 1) return 0;
        if (id == 6) return 180;
        if (id == 2 && support && tick >= 4) return 0;
        return 270;
    }

    /** Internal scripted route assignment still uses the real map pathfinder. */
    private void route(Player player, GridPosition target) {
        player.mover().followPath(Pathfinder.findPath(map, map.gridPositionOf(player.mover().position()), target).orElseThrow());
    }
}
