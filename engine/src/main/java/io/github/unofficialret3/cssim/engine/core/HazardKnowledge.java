package io.github.unofficialret3.cssim.engine.core;

import io.github.unofficialret3.cssim.engine.map.GridPosition;
import io.github.unofficialret3.cssim.engine.map.SightBlocker;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * One player's immutable permitted hazard-<em>preference</em> knowledge at one tick
 * (spatial design "Review clarifications": hazard preference knowledge, "shared by route
 * and facing"). It is the only dynamic-hazard input a preference may read: attention
 * ranking reads all of it, route cost only its {@link #ownTeam()} entries. One snapshot
 * per player is owned by {@link RoundSimulator} ({@link RoundSimulator#hazardKnowledgeOf}).
 * It is never a detection input: physical smoke keeps blocking real sight, observation
 * credit and combat through the round's authoritative live blockers, whatever this
 * snapshot says.
 *
 * <p>Admission rules:
 * <ul>
 *   <li>{@link Source#OWN_TEAM}: a currently active smoke thrown by the player's own team
 *       (the same set as {@link RoundSimulator#activeTeamSmokes}) is known the instant it
 *       is active, with its exact cells and remaining lifetime.</li>
 *   <li>{@link Source#OBSERVED}: an enemy smoke is admitted only when the player actually
 *       observed its effect — the cloud's center inside the player's <em>prior</em>
 *       (pre-turn) facing cone with authoritative line of sight through every other
 *       blocker, or the player standing inside it — while not fully blind. It then
 *       expires {@link #OBSERVED_SMOKE_RETENTION_TICKS} after its last confirmation, or
 *       earlier once the player observes its location clear again.</li>
 *   <li>Fire is never admitted: fire preference stays disabled until its conditional
 *       capability gate has passed (THROUGH-J-COMPLETION "Conditional capabilities").</li>
 * </ul>
 * A hidden effect is never inferred merely because some remote hypothetical ray would
 * be blocked.
 *
 * @param smokes known smokes, own-team entries first, each group in throw order
 */
public record HazardKnowledge(List<KnownSmoke> smokes) {

    /** Declared observed lifetime of an enemy smoke's knowledge after its last actual
     *  observation, in ticks (3 s). Placeholder, unsourced: long enough to remember a
     *  smoke one just turned away from, short enough not to outlive most real clouds
     *  ({@code SmokeCloud.ACTIVE_TICKS} is 180). */
    public static final int OBSERVED_SMOKE_RETENTION_TICKS = 30;

    /** A player who knows of no hazard. */
    public static final HazardKnowledge NONE = new HazardKnowledge(List.of());

    /** Where a known effect's knowledge came from. */
    public enum Source {
        /** Thrown by the player's own team: known from the team's own utility. */
        OWN_TEAM,
        /** Thrown by the enemy and actually observed through the player's cone and LOS. */
        OBSERVED
    }

    /**
     * One known smoke. Implements {@link SightBlocker} over its <em>known</em> cells so a
     * preference can ask "do I believe this angle is smoked?" with the ordinary raycast;
     * it must never be handed to a detection, observation-credit or combat check.
     *
     * @param throwId           the round-local physical throw identity
     * @param source            how this knowledge was admitted
     * @param center            the cloud's center cell
     * @param radiusCells       its covering radius, in cells (positive, finite)
     * @param sinceTick         the tick this smoke first entered the player's knowledge
     * @param lastConfirmedTick the latest tick its presence was confirmed (own-team: every
     *                          tick while active; observed: the latest actual observation)
     * @param expiresTick       the first tick at which this knowledge no longer applies
     */
    public record KnownSmoke(int throwId, Source source, GridPosition center, double radiusCells, int sinceTick,
            int lastConfirmedTick, int expiresTick) implements SightBlocker {

        /**
         * Validates this entry.
         *
         * @throws NullPointerException     if {@code source} or {@code center} is null
         * @throws IllegalArgumentException if {@code radiusCells} is not positive and finite,
         *                                  or the ticks are not ordered
         *                                  {@code sinceTick <= lastConfirmedTick < expiresTick}
         */
        public KnownSmoke {
            Objects.requireNonNull(source, "source");
            Objects.requireNonNull(center, "center");
            if (!(radiusCells > 0) || !Double.isFinite(radiusCells)) {
                throw new IllegalArgumentException("radiusCells must be positive and finite");
            }
            if (sinceTick > lastConfirmedTick || lastConfirmedTick >= expiresTick) {
                throw new IllegalArgumentException("ticks must satisfy since <= lastConfirmed < expires");
            }
        }

        /**
         * Returns whether this known smoke covers {@code cell}, with the same Euclidean
         * cell-distance rule as the physical cloud.
         *
         * @param cell the cell to check
         * @return {@code true} if {@code cell} lies within {@link #radiusCells} of {@link #center}
         */
        public boolean covers(GridPosition cell) {
            double dx = cell.x() - center.x();
            double dy = cell.y() - center.y();
            return Math.sqrt(dx * dx + dy * dy) <= radiusCells;
        }

        /**
         * {@inheritDoc} Answers from <em>known</em> cells only (see the class Javadoc).
         *
         * @param cell the cell to check
         * @return {@link #covers(GridPosition)}
         */
        @Override
        public boolean isBlocked(GridPosition cell) {
            return covers(cell);
        }
    }

    /**
     * Validates and defensively copies the snapshot.
     *
     * @throws NullPointerException if {@code smokes} or an entry is null
     */
    public HazardKnowledge {
        smokes = List.copyOf(smokes);
    }

    /**
     * Returns only the {@link Source#OWN_TEAM} entries, in throw order — the route
     * policy's whole hazard input (route cost stays own-team-only; observed enemy smoke is
     * a facing preference only). The entries are the snapshot's own instances, not copies.
     *
     * @return an immutable list of this snapshot's own-team smokes, possibly empty
     */
    public List<KnownSmoke> ownTeam() {
        List<KnownSmoke> own = new ArrayList<>(smokes.size());
        for (KnownSmoke smoke : smokes) if (smoke.source() == Source.OWN_TEAM) own.add(smoke);
        return List.copyOf(own);
    }

    /**
     * Returns these known smokes as preference-only sight blockers, prefixed by {@code
     * staticBlocker} — the blocker list a preference raycast uses in place of the live one.
     *
     * @param staticBlocker the map's static geometry blocker
     * @return an immutable list: {@code staticBlocker} followed by every known smoke
     * @throws NullPointerException if {@code staticBlocker} is null
     */
    public List<SightBlocker> preferenceBlockers(SightBlocker staticBlocker) {
        Objects.requireNonNull(staticBlocker, "staticBlocker");
        List<SightBlocker> blockers = new ArrayList<>(smokes.size() + 1);
        blockers.add(staticBlocker);
        blockers.addAll(smokes);
        return List.copyOf(blockers);
    }
}
