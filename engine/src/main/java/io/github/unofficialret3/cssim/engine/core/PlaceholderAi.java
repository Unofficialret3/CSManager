package io.github.unofficialret3.cssim.engine.core;

import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.GridPosition;
import io.github.unofficialret3.cssim.engine.map.Pathfinder;
import io.github.unofficialret3.cssim.engine.map.Position;

import java.util.ArrayList;
import java.util.List;

/**
 * Fixed-command AI (roadmap C5): assigns every player {@link PlaceholderCommand#GO_A},
 * {@link PlaceholderCommand#GO_B}, or {@link PlaceholderCommand#HOLD} at construction —
 * cycling through the roster in order, no RNG — and drives their movement and
 * plant/defuse attempts each tick. Just enough for a round to run to completion, not
 * real decision-making: look-direction and turn-timing are explicitly F1's job, not
 * this class's (roadmap B7's own note on that).
 */
public final class PlaceholderAi implements RoundDriver {

    private final GridMap map;
    private final GridPosition siteATarget;
    private final GridPosition siteBTarget;
    private final List<Assignment> assignments;

    /**
     * Assigns commands to every player.
     *
     * @param map         the map being played
     * @param players     every player to assign a command to, in roster order
     * @param siteATarget the cell {@link PlaceholderCommand#GO_A} players path toward
     * @param siteBTarget the cell {@link PlaceholderCommand#GO_B} players path toward
     */
    public PlaceholderAi(GridMap map, List<Player> players, GridPosition siteATarget, GridPosition siteBTarget) {
        this.map = map;
        this.siteATarget = siteATarget;
        this.siteBTarget = siteBTarget;
        PlaceholderCommand[] cycle = PlaceholderCommand.values();
        List<Assignment> built = new ArrayList<>();
        for (int i = 0; i < players.size(); i++) {
            built.add(new Assignment(players.get(i), cycle[i % cycle.length]));
        }
        this.assignments = built;
    }

    /**
     * Returns the facing this AI currently attributes to a player — derived from their
     * most recent movement, not a real look-direction decision (see the class doc).
     *
     * @param playerId the player to look up
     * @return their current facing, in degrees (roadmap B7 convention: 0 faces east)
     * @throws IllegalArgumentException if {@code playerId} wasn't part of this AI's roster
     */
    public double facingDegrees(PlayerId playerId) {
        return assignmentFor(playerId).facingDegrees();
    }

    /**
     * Advances every living assigned player by one tick: (re-)starts them toward their
     * site whenever they're not currently en route, moves them, updates their derived
     * facing, and attempts a plant/defuse if they're eligible right now. Re-issuing the
     * path whenever {@link io.github.unofficialret3.cssim.engine.map.Mover#isMoving()}
     * is {@code false} — rather than only once at round start — is what lets an external
     * reroute of the player's {@code Mover} (roadmap F1's {@code DisengageAi}, a
     * temporary local reflex) resolve into resumed progress toward the site, instead of
     * silently stranding the player wherever that reroute left them forever.
     *
     * @param round the round to act within
     */
    public void advanceOneTick(RoundState round) {
        for (Assignment assignment : assignments) {
            Player player = assignment.player();
            if (!player.alive()) {
                continue;
            }
            ensurePath(assignment);
            player.mover().advanceOneTick();
            assignment.updateFacing();
            attemptPlantOrDefuse(round, player);
        }
    }

    private void ensurePath(Assignment assignment) {
        if (assignment.command() == PlaceholderCommand.HOLD || assignment.player().mover().isMoving()) {
            return;
        }
        GridPosition target = assignment.command() == PlaceholderCommand.GO_A ? siteATarget : siteBTarget;
        GridPosition start = map.gridPositionOf(assignment.player().mover().position());
        Pathfinder.findPath(map, start, target).ifPresent(assignment.player().mover()::followPath);
    }

    private void attemptPlantOrDefuse(RoundState round, Player player) {
        if (player.side() == Side.T) {
            tryPlant(round, player);
        } else {
            tryDefuse(round, player);
        }
    }

    private void tryPlant(RoundState round, Player player) {
        try {
            round.startPlant(player.id());
        } catch (IllegalStateException notEligibleYet) {
            // not carrying the bomb, not on a site, or already planting - fine, retry next tick
        }
    }

    private void tryDefuse(RoundState round, Player player) {
        try {
            round.startDefuse(player.id());
        } catch (IllegalStateException notEligibleYet) {
            // bomb not planted, not at it yet, or already defusing - fine, retry next tick
        }
    }

    private Assignment assignmentFor(PlayerId playerId) {
        for (Assignment assignment : assignments) {
            if (assignment.player().id().equals(playerId)) {
                return assignment;
            }
        }
        throw new IllegalArgumentException("unknown player " + playerId);
    }

    private static final class Assignment {
        private final Player player;
        private final PlaceholderCommand command;
        private Position lastPosition;
        private double facingDegrees;

        Assignment(Player player, PlaceholderCommand command) {
            this.player = player;
            this.command = command;
            this.lastPosition = player.mover().position();
            this.facingDegrees = 0.0;
        }

        Player player() {
            return player;
        }

        PlaceholderCommand command() {
            return command;
        }

        double facingDegrees() {
            return facingDegrees;
        }

        void updateFacing() {
            Position current = player.mover().position();
            double dx = current.x() - lastPosition.x();
            double dy = current.y() - lastPosition.y();
            if (StrictMath.hypot(dx, dy) > 1e-6) {
                facingDegrees = Math.toDegrees(StrictMath.atan2(dy, dx));
            }
            lastPosition = current;
        }
    }
}
