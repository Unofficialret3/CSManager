package io.github.unofficialret3.cssim.engine.core;

import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.GridPosition;
import io.github.unofficialret3.cssim.engine.map.Pathfinder;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import io.github.unofficialret3.cssim.engine.perception.Perception;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A {@link RoundDriver} decorator (roadmap F1, staged) that reroutes a badly hurt player
 * one zone back, breaking whatever sideline/angle they're currently losing a fight over.
 * This is deliberately the smallest possible reflex, not the roadmap's real
 * {@code Fallback(zone)} Action-Set item: it never gives up more than the single zone a
 * player is standing in right now, and it never targets spawn. Abandoning a lane or a
 * site entirely is a genuine tactical commitment that has to come from a real gamesense
 * evaluation (F2's utility scoring, at the earliest) — see the "S — ohne Ausnahme"
 * scoping note this class's own DECISIONS.md entry documents. Wraps a movement driver
 * and delegates {@link #facingDegrees} to it unchanged; this class only ever touches
 * where a player is walking, never where they're looking.
 */
public final class DisengageAi implements RoundDriver {

    /**
     * Health fraction of {@link Player#FULL_HEALTH} below which a player disengages.
     * Placeholder, unsourced — same spirit as {@code DuelModel}'s distance curve or
     * {@code weapons.json}'s community-baseline numbers: qualitatively "badly hurt", not
     * measured against anything.
     */
    static final double DISENGAGE_HEALTH_FRACTION = 0.4;

    private final RoundDriver wrapped;
    private final GridMap map;
    private final List<Player> players;
    /** Each player's zone as of the end of the previous tick this class looked. */
    private final Map<PlayerId, ZoneId> currentZone = new LinkedHashMap<>();
    /** The zone each player occupied immediately before {@link #currentZone} — the
     *  fallback destination candidate if they disengage right now. */
    private final Map<PlayerId, ZoneId> previousZone = new LinkedHashMap<>();
    /** One-shot per player: never reset, so this can't flip-flop mid-round (health only
     *  ever decreases within a round — see this class's DECISIONS.md entry). */
    private final Map<PlayerId, Boolean> disengaged = new LinkedHashMap<>();

    /**
     * Wraps a movement driver with the disengage reflex.
     *
     * @param wrapped the movement/facing policy to wrap; {@link #facingDegrees} is
     *                delegated to it unchanged
     * @param map     the map being played, for zone lookup and pathfinding
     * @param players every player in the round, in any order
     */
    public DisengageAi(RoundDriver wrapped, GridMap map, List<Player> players) {
        this.wrapped = wrapped;
        this.map = map;
        this.players = players;
        for (Player player : players) {
            disengaged.put(player.id(), false);
        }
    }

    /**
     * {@inheritDoc}
     * @param playerId the player to look up
     * @return the wrapped driver's facing for this player, unchanged
     */
    @Override
    public double facingDegrees(PlayerId playerId) {
        return wrapped.facingDegrees(playerId);
    }

    /**
     * Triggers a disengage reroute for any newly-eligible player, then delegates
     * movement to the wrapped driver — in that order, so a reroute decided this tick
     * takes effect on this same tick's movement, exactly like a fresh path assignment
     * from {@link PlaceholderAi} would.
     *
     * @param round the round to act within
     */
    @Override
    public void advanceOneTick(RoundState round) {
        for (Player player : players) {
            if (player.alive() && !disengaged.get(player.id())) {
                maybeDisengage(player);
            }
        }
        wrapped.advanceOneTick(round);
        for (Player player : players) {
            if (player.alive()) {
                trackZone(player);
            }
        }
    }

    private void maybeDisengage(Player player) {
        if (player.health() >= DISENGAGE_HEALTH_FRACTION * Player.FULL_HEALTH) {
            return;
        }
        ZoneId fallbackZone = previousZone.get(player.id());
        if (fallbackZone == null) {
            return; // no zone history yet - hurt in the opening seconds, nowhere defensible to go
        }
        disengaged.put(player.id(), true);
        List<GridPosition> candidates = map.walkableCellsInZone(fallbackZone);
        if (candidates.isEmpty()) {
            return;
        }
        GridPosition start = map.gridPositionOf(player.mover().position());
        GridPosition nearest = nearestTo(start, candidates);
        Pathfinder.findPath(map, start, nearest).ifPresent(player.mover()::followPath);
    }

    private static GridPosition nearestTo(GridPosition from, List<GridPosition> candidates) {
        GridPosition best = candidates.get(0);
        double bestDistance = distance(from, best);
        for (GridPosition candidate : candidates) {
            double distance = distance(from, candidate);
            if (distance < bestDistance) {
                best = candidate;
                bestDistance = distance;
            }
        }
        return best;
    }

    private static double distance(GridPosition a, GridPosition b) {
        return Math.hypot(a.x() - b.x(), a.y() - b.y());
    }

    private void trackZone(Player player) {
        ZoneId zoneNow = Perception.zoneOf(map, player);
        if (zoneNow == null) {
            return;
        }
        ZoneId zoneBefore = currentZone.get(player.id());
        if (zoneBefore != null && !zoneBefore.equals(zoneNow)) {
            previousZone.put(player.id(), zoneBefore);
        }
        currentZone.put(player.id(), zoneNow);
    }
}
