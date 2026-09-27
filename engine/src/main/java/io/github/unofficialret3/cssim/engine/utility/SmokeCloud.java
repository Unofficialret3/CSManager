package io.github.unofficialret3.cssim.engine.utility;

import io.github.unofficialret3.cssim.engine.map.GridPosition;
import io.github.unofficialret3.cssim.engine.map.SightBlocker;

/**
 * A thrown smoke grenade acting as a dynamic {@link SightBlocker} (roadmap Block H,
 * item H1). Deliberately stateful rather than a record — mirrors {@code Mover}'s
 * "external {@code advanceOneTick()} bump, internal counter" pattern instead of reaching
 * back into {@code engine.core} for the match clock. {@code engine.map} (via {@code
 * Mover}) already imports {@code engine.core.Engine} for {@code TICK_MS}, and {@code
 * engine.core.RoundSimulator} needs to depend on this class to call its own {@code
 * throwSmoke} — this class also depending on {@code engine.core} would add a second,
 * unrelated cross-reference between the same two packages on top of that existing one.
 *
 * Lifecycle, entirely a function of ticks elapsed since creation: flying (no effect) →
 * blooming (landed, not yet full size, no effect) → active (blocks sight within
 * {@link #radiusCells}) → dissipated (no effect, permanently). Nothing is ever removed
 * from a blocker list — once dissipated this instance simply always answers
 * {@code false}, same as {@link SightBlocker}'s own class-level Javadoc describes.
 *
 * Flight is a pure time delay, not a simulated trajectory: no arc, no collision, no
 * miss chance. A thrown smoke always lands exactly on its target cell.
 *
 * The constants below are undocumented-source placeholders (roadmap-speak:
 * "unverified"), the same treatment {@code DuelModel}'s curve constants get, and are
 * expected to move under a later calibration pass (see {@code data/weapon-sources.md}
 * and {@code DECISIONS.md}). Only {@link #ACTIVE_TICKS} traces to a sourced estimate
 * (~18s); radius, {@link GrenadeFlight#FLIGHT_SPEED_CELLS_PER_TICK flight speed} and
 * bloom time have no source at all yet.
 */
public final class SmokeCloud implements SightBlocker {

    /** Placeholder blocking radius, in cells — real CS's ~144-unit radius / 32 units per cell. */
    public static final double RADIUS_CELLS = 4.5;

    /** Placeholder bloom time after landing, in ticks (~1.5s). */
    public static final int BLOOM_TICKS = 15;

    /** Sourced-but-unverified active duration, in ticks (~18s; see weapon-sources.md). */
    public static final int ACTIVE_TICKS = 180;

    private final GridPosition center;
    private final int flightTicks;
    private final int bloomTicks;
    private final int activeTicks;
    private final double radiusCells;
    private int elapsedTicks = 0;

    /**
     * Creates a smoke cloud with explicit timings, for tests and callers that don't
     * want the placeholder constants.
     *
     * @param center      the cell this cloud is centered on once landed
     * @param flightTicks ticks between being thrown and landing on {@code center}
     * @param bloomTicks  ticks after landing before it blocks anything
     * @param activeTicks ticks it blocks sight for, once fully bloomed
     * @param radiusCells how far from {@code center}, in cells, it blocks sight while active
     * @throws IllegalArgumentException if any tick count is negative or {@code radiusCells} isn't positive
     */
    public SmokeCloud(GridPosition center, int flightTicks, int bloomTicks, int activeTicks, double radiusCells) {
        if (flightTicks < 0 || bloomTicks < 0 || activeTicks < 0) {
            throw new IllegalArgumentException("tick counts must be nonnegative");
        }
        if (radiusCells <= 0) {
            throw new IllegalArgumentException("radiusCells must be positive");
        }
        this.center = center;
        this.flightTicks = flightTicks;
        this.bloomTicks = bloomTicks;
        this.activeTicks = activeTicks;
        this.radiusCells = radiusCells;
    }

    /**
     * Creates a smoke cloud thrown from {@code origin} toward {@code target}, using the
     * placeholder constants for bloom time, active duration and radius, and
     * {@link GrenadeFlight#ticksBetween} for flight time.
     *
     * @param origin the thrower's cell at the moment of the throw
     * @param target the cell the smoke lands on
     * @return a freshly thrown, not-yet-active smoke cloud
     */
    public static SmokeCloud thrownAt(GridPosition origin, GridPosition target) {
        int flightTicks = GrenadeFlight.ticksBetween(origin, target);
        return new SmokeCloud(target, flightTicks, BLOOM_TICKS, ACTIVE_TICKS, RADIUS_CELLS);
    }

    /**
     * Advances this cloud's internal clock by one tick. Must be called exactly once per
     * engine tick this cloud exists for — the caller (the round scheduler) owns "now,"
     * this class only owns elapsed time, same division of responsibility as
     * {@code Mover}.
     */
    public void advanceOneTick() {
        elapsedTicks++;
    }

    /**
     * Returns whether this cloud currently blocks sight through {@code cell}: {@code
     * false} while still flying or blooming, {@code false} again once the active window
     * has elapsed, otherwise {@code true} iff {@code cell} is within {@link #radiusCells}
     * of {@link #center}.
     *
     * @param cell the cell to check
     * @return {@code true} if this cloud is currently active and {@code cell} is within its radius
     */
    @Override
    public boolean isBlocked(GridPosition cell) {
        int ticksUntilActive = flightTicks + bloomTicks;
        int ticksUntilDissipated = ticksUntilActive + activeTicks;
        if (elapsedTicks < ticksUntilActive || elapsedTicks >= ticksUntilDissipated) {
            return false;
        }
        double dx = cell.x() - center.x();
        double dy = cell.y() - center.y();
        return Math.sqrt(dx * dx + dy * dy) <= radiusCells;
    }

    /**
     * Returns whether this is the exact tick this cloud transitioned from flying/blooming
     * to active — {@code true} for exactly one tick per cloud, letting a caller emit a
     * one-shot "became active" event without this class needing to know about events at
     * all (roadmap Block H's logging).
     *
     * @return {@code true} only on the tick {@link #isBlocked} starts being able to return {@code true}
     */
    public boolean justActivated() {
        return elapsedTicks == flightTicks + bloomTicks;
    }

    /**
     * Returns the cell this cloud is centered on.
     *
     * @return the center cell
     */
    public GridPosition center() {
        return center;
    }

    /**
     * Returns whether this cloud is currently in its active (sight-blocking) window —
     * landed, fully bloomed and not yet dissipated. Equivalent to {@link #isBlocked}
     * answering {@code true} for {@link #center}.
     *
     * @return {@code true} while active
     */
    public boolean isActive() {
        int ticksUntilActive = flightTicks + bloomTicks;
        return elapsedTicks >= ticksUntilActive && elapsedTicks < ticksUntilActive + activeTicks;
    }

    /**
     * Returns the radius, in cells, this cloud blocks sight within while active.
     *
     * @return the blocking radius in cells
     */
    public double radiusCells() {
        return radiusCells;
    }

    /**
     * Returns how many more ticks this cloud stays active from right now, counting the
     * current tick: positive exactly while {@link #isActive} is {@code true}, else 0.
     *
     * @return the remaining active ticks, or 0 when not active
     */
    public int activeTicksLeft() {
        return isActive() ? flightTicks + bloomTicks + activeTicks - elapsedTicks : 0;
    }

    /**
     * Returns how many ticks this cloud will remain active for, from right now — only
     * meaningful the tick {@link #justActivated} is {@code true}.
     *
     * @return the remaining active ticks
     */
    public int activeTicksRemaining() {
        return activeTicks;
    }
}
