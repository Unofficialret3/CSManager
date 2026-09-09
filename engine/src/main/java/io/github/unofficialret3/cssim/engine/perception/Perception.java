package io.github.unofficialret3.cssim.engine.perception;

import io.github.unofficialret3.cssim.engine.core.Player;
import io.github.unofficialret3.cssim.engine.core.PlayerId;
import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.GridPosition;
import io.github.unofficialret3.cssim.engine.map.Position;
import io.github.unofficialret3.cssim.engine.map.ZoneId;

import java.util.List;
import java.util.Map;

/**
 * Writes observations into {@link BeliefState}s (roadmap E2) — kept separate from
 * {@code RoundSimulator} the same way {@code DuelModel}/{@code Trade} already are, so
 * the per-tick loop stays a sequence of named steps instead of absorbing perception's
 * internal logic. Every method here takes the belief maps and exactly the players/zone
 * information needed; deciding <em>which</em> players are candidates (living, opposing
 * side, teammates of a victim, ...) is the caller's job, mirroring how
 * {@code RoundSimulator} already filters {@code round.livingPlayers(side)} itself at
 * each call site rather than pushing that decision into a callee.
 *
 * <p>The loudness/confidence constants here are placeholders in the same spirit as
 * {@code DuelModel}'s distance curve or {@code weapons.json}'s "community baseline, not
 * verified" numbers ({@code data/README.md}): qualitatively right — seeing someone is
 * more certain than hearing them, gunfire carries further than footsteps — not measured
 * against anything.
 */
public final class Perception {

    /** Confidence a direct sighting produces — as certain as this model gets. */
    public static final double SIGHT_CONFIDENCE = 1.0;
    /** Confidence a heard footstep or gunshot produces — "medium", per roadmap 1.7. */
    public static final double SOUND_CONFIDENCE = 0.5;
    /** Confidence knowing where a teammate's killer stood produces. */
    public static final double DEATH_INFO_CONFIDENCE = 0.65;
    /** Confidence a plant's global audio/HUD cue produces — effectively certain. */
    public static final double PLANT_CONFIDENCE = 1.0;

    /** How far footsteps carry, in cells of walkable travel. */
    public static final int FOOTSTEP_RADIUS_CELLS = 8;
    /** How far a fight's gunfire carries — louder and further than footsteps. */
    public static final int GUNFIRE_RADIUS_CELLS = 20;
    /** A plant's radius: the whole connected walkable area — heard everywhere. */
    public static final int PLANT_RADIUS_CELLS = Integer.MAX_VALUE;

    private Perception() {
    }

    /**
     * Records caller-verified mutual direct sightings: both living players learn each other's exact current
     * zone at full confidence. Callers resolve expectation from whatever belief already
     * existed <em>before</em> this call — recording the sighting only afterward is what
     * makes "did I already know they were here" (not "I'm looking straight at them
     * right now") drive a duel's surprise term.
     *
     * @param beliefs every living player's belief state, keyed by their own id
     * @param a       one side of the contact
     * @param b       the other side
     * @param map     the map, to resolve each player's current zone
     * @param tick    the current tick
     */
    public static void recordSight(Map<PlayerId, BeliefState> beliefs, Player a, Player b, GridMap map, int tick) {
        recordSighting(beliefs, a, b, map, tick);
        recordSighting(beliefs, b, a, map, tick);
    }

    /**
     * Records one directed sighting after the caller has checked cone and LOS.
     * Dead observers and targets are ignored.
     * @param beliefs observer belief states
     * @param observer player who sees the target
     * @param target seen enemy
     * @param map current map
     * @param tick observation tick
     */
    public static void recordSighting(Map<PlayerId, BeliefState> beliefs, Player observer, Player target, GridMap map, int tick) {
        if (!observer.alive() || !target.alive()) return;
        ZoneId zone = zoneOf(map, target);
        if (zone == null) {
            return;
        }
        beliefs.get(observer.id()).update(new EnemyBelief(target.id(), zone, tick, SIGHT_CONFIDENCE, InfoSource.SIGHT));
    }

    /**
     * Records a living source's sound: every living listener within {@code radiusCells} of walkable travel from
     * {@code source}'s position learns {@code source}'s current zone, at
     * {@code confidence}. Silently does nothing if {@code source} is standing in an
     * unzoned cell — no zone, no zone-granularity information to give.
     *
     * @param beliefs     every living player's belief state, keyed by their own id
     * @param source      the player who made the sound
     * @param candidates  candidate listeners — the caller decides who's eligible at all
     *                    (typically the opposing side's living players)
     * @param map         the map, for both zone lookup and sound propagation
     * @param radiusCells how far this sound carries
     * @param confidence  how certain the resulting belief is
     * @param tick        the current tick
     */
    public static void recordSound(
            Map<PlayerId, BeliefState> beliefs, Player source, List<Player> candidates, GridMap map,
            int radiusCells, double confidence, int tick) {
        if (!source.alive()) return;
        ZoneId zone = zoneOf(map, source);
        if (zone == null) {
            return;
        }
        for (Player listener : SoundPropagation.audibleFrom(map, source.mover().position(), radiusCells, candidates)) {
            if (!listener.alive()) continue;
            beliefs.get(listener.id()).update(new EnemyBelief(source.id(), zone, tick, confidence, InfoSource.SOUND));
        }
    }

    /**
     * Records death info: every living player in {@code teammatesOfVictim} learns
     * {@code killer}'s current zone. Silently does nothing if {@code killer} is standing
     * in an unzoned cell.
     *
     * @param beliefs           every living player's belief state, keyed by their own id
     * @param killer            who did the killing
     * @param teammatesOfVictim the dead player's living teammates (already excludes the
     *                          victim themselves, since they're no longer alive)
     * @param map               the map, for zone lookup
     * @param tick              the current tick
     */
    public static void recordDeath(Map<PlayerId, BeliefState> beliefs, Player killer, List<Player> teammatesOfVictim, GridMap map, int tick) {
        ZoneId zone = zoneOf(map, killer);
        if (zone == null) {
            return;
        }
        for (Player teammate : teammatesOfVictim) {
            if (!teammate.alive()) continue;
            beliefs.get(teammate.id()).update(new EnemyBelief(killer.id(), zone, tick, DEATH_INFO_CONFIDENCE, InfoSource.DEATH_INFO));
        }
    }

    /**
     * Looks up the zone a player currently occupies.
     *
     * @param map    the map to resolve the zone against
     * @param player the player to look up
     * @return the player's current {@link ZoneId}, or {@code null} if their cell isn't
     *         part of any zone
     */
    public static ZoneId zoneOf(GridMap map, Player player) {
        Position position = player.mover().position();
        GridPosition at = map.gridPositionOf(position);
        return map.cellAt(at.x(), at.y()).zoneId();
    }
}
