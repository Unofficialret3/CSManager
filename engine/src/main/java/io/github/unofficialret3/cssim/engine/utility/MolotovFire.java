package io.github.unofficialret3.cssim.engine.utility;

import io.github.unofficialret3.cssim.engine.map.GridPosition;
import io.github.unofficialret3.cssim.engine.map.PathHazard;

/**
 * A thrown molotov/incendiary's fire zone (roadmap Block H, item H3): a temporary
 * damage-and-path-cost hazard, not a {@link io.github.unofficialret3.cssim.engine.map.SightBlocker}
 * — real fire doesn't meaningfully occlude sight at this simulation's fidelity, so
 * that isn't modeled. Implements {@link PathHazard} the same way {@code SmokeCloud}
 * implements {@code SightBlocker}: {@code engine.map} depends on neither, the
 * dependency runs {@code utility -> map} only.
 *
 * Lifecycle mirrors {@code SmokeCloud}'s: flying (no effect) → igniting (landed, not
 * yet burning) → active (burns, and costs extra to path through) → extinguished (no
 * effect, permanently) — entirely a function of ticks elapsed since creation, same
 * "external {@code advanceOneTick()} bump, internal counter" division of responsibility
 * as {@code Mover} and {@code SmokeCloud}.
 *
 * Damage ramps with continuous exposure rather than being a flat per-tick number
 * (weapon-sources.md explicitly warns against inventing a flat DPS) — see {@link
 * #damagePerTick}, which reads a consecutive-exposure-tick count this class knows
 * nothing about; that counter lives on {@code engine.core.Player}, since exposure is a
 * property of the player continuously standing in fire, not of any one fire instance.
 *
 * All constants are undocumented-source placeholders, the same treatment {@code
 * SmokeCloud}'s and {@code FlashBang}'s get. Only {@link #ACTIVE_TICKS} traces to a
 * sourced-but-unverified estimate (~7s, shared by both Molotov and Incendiary per
 * {@code data/weapon-sources.md}, though that source flags Incendiary's figure as
 * needing separate verification); radius, ignition delay, damage ramp and path cost
 * have no source at all.
 */
public final class MolotovFire implements PathHazard {

    /** Placeholder burn radius, in cells - a tighter patch than smoke's. */
    public static final double RADIUS_CELLS = 2.5;

    /** Placeholder ignition delay after landing, in ticks - near-instant, unlike smoke's bloom. */
    public static final int IGNITE_TICKS = 0;

    /** Sourced-but-unverified active duration, in ticks (~7s; see weapon-sources.md). */
    public static final int ACTIVE_TICKS = 70;

    /** Placeholder minimum per-tick damage, at the start of continuous exposure. */
    public static final double MIN_DAMAGE_PER_TICK = 1.0;

    /** Placeholder maximum per-tick damage, once fully ramped up. */
    public static final double MAX_DAMAGE_PER_TICK = 8.0;

    /** Placeholder ticks of continuous exposure to go from {@link #MIN_DAMAGE_PER_TICK} to {@link #MAX_DAMAGE_PER_TICK}. */
    public static final int DAMAGE_RAMP_TICKS = 10;

    /** Placeholder extra {@link PathHazard} cost for a burning cell. */
    public static final double EXTRA_PATH_COST = 20.0;

    private final GridPosition center;
    private final int flightTicks;
    private final int igniteTicks;
    private final int activeTicks;
    private final double radiusCells;
    private int elapsedTicks = 0;

    /**
     * Creates a fire zone with explicit timings, for tests and callers that don't want
     * the placeholder constants.
     *
     * @param center      the cell this fire is centered on once landed
     * @param flightTicks ticks between being thrown and landing on {@code center}
     * @param igniteTicks ticks after landing before it starts burning
     * @param activeTicks ticks it burns for, once ignited
     * @param radiusCells how far from {@code center}, in cells, it burns while active
     * @throws IllegalArgumentException if any tick count is negative or {@code radiusCells} isn't positive
     */
    public MolotovFire(GridPosition center, int flightTicks, int igniteTicks, int activeTicks, double radiusCells) {
        if (flightTicks < 0 || igniteTicks < 0 || activeTicks < 0) {
            throw new IllegalArgumentException("tick counts must be nonnegative");
        }
        if (radiusCells <= 0) {
            throw new IllegalArgumentException("radiusCells must be positive");
        }
        this.center = center;
        this.flightTicks = flightTicks;
        this.igniteTicks = igniteTicks;
        this.activeTicks = activeTicks;
        this.radiusCells = radiusCells;
    }

    /**
     * Creates a fire zone thrown from {@code origin} toward {@code target}, using the
     * placeholder constants for ignition delay, active duration and radius, and
     * {@link GrenadeFlight#ticksBetween} for flight time.
     *
     * @param origin the thrower's cell at the moment of the throw
     * @param target the cell the molotov lands on
     * @return a freshly thrown, not-yet-burning fire zone
     */
    public static MolotovFire thrownAt(GridPosition origin, GridPosition target) {
        int flightTicks = GrenadeFlight.ticksBetween(origin, target);
        return new MolotovFire(target, flightTicks, IGNITE_TICKS, ACTIVE_TICKS, RADIUS_CELLS);
    }

    /**
     * Advances this fire's internal clock by one tick. Must be called exactly once per
     * engine tick this fire exists for, same contract as {@code SmokeCloud#advanceOneTick}.
     */
    public void advanceOneTick() {
        elapsedTicks++;
    }

    /**
     * Returns whether this fire currently burns {@code cell}: {@code false} while still
     * flying or igniting, {@code false} again once the active window has elapsed,
     * otherwise {@code true} iff {@code cell} is within {@link #radiusCells} of
     * {@link #center}.
     *
     * @param cell the cell to check
     * @return {@code true} if this fire is currently active and {@code cell} is within its radius
     */
    public boolean isBurning(GridPosition cell) {
        int ticksUntilActive = flightTicks + igniteTicks;
        int ticksUntilExtinguished = ticksUntilActive + activeTicks;
        if (elapsedTicks < ticksUntilActive || elapsedTicks >= ticksUntilExtinguished) {
            return false;
        }
        double dx = cell.x() - center.x();
        double dy = cell.y() - center.y();
        return Math.sqrt(dx * dx + dy * dy) <= radiusCells;
    }

    /**
     * {@inheritDoc} Exactly {@link #EXTRA_PATH_COST} while {@code cell} is burning, else {@code 0}.
     */
    @Override
    public double extraCost(GridPosition cell) {
        return isBurning(cell) ? EXTRA_PATH_COST : 0.0;
    }

    /**
     * Returns whether this is the exact tick this fire transitioned from flying/igniting
     * to active - {@code true} for exactly one tick, letting a caller emit a one-shot
     * "became active" event without this class knowing about events at all.
     *
     * @return {@code true} only on the tick {@link #isBurning} starts being able to return {@code true}
     */
    public boolean justActivated() {
        return elapsedTicks == flightTicks + igniteTicks;
    }

    /**
     * Returns the cell this fire is centered on.
     *
     * @return the center cell
     */
    public GridPosition center() {
        return center;
    }

    /**
     * Returns how many ticks this fire will remain active for, from right now - only
     * meaningful the tick {@link #justActivated} is {@code true}.
     *
     * @return the remaining active ticks
     */
    public int activeTicksRemaining() {
        return activeTicks;
    }

    /**
     * Returns the per-tick damage for a player who has stood in fire for {@code
     * consecutiveTicks} consecutive ticks: ramps linearly from {@link
     * #MIN_DAMAGE_PER_TICK} (at {@code consecutiveTicks == 0}) to {@link
     * #MAX_DAMAGE_PER_TICK} over {@link #DAMAGE_RAMP_TICKS}, then plateaus at the
     * maximum. The only real caller, {@code RoundSimulator.applyFireDamage}, updates
     * the exposure counter before reading it, so a player's actually-applied first
     * tick of damage is {@code damagePerTick(1)} — already one ramp step above the
     * minimum — never the literal {@link #MIN_DAMAGE_PER_TICK} value at 0.
     *
     * @param consecutiveTicks how many consecutive ticks of exposure so far
     * @return the damage to apply for this tick
     */
    public static double damagePerTick(int consecutiveTicks) {
        double fraction = Math.min(1.0, consecutiveTicks / (double) DAMAGE_RAMP_TICKS);
        return MIN_DAMAGE_PER_TICK + (MAX_DAMAGE_PER_TICK - MIN_DAMAGE_PER_TICK) * fraction;
    }
}
