package io.github.unofficialret3.cssim.engine.combat;

import io.github.unofficialret3.cssim.engine.core.Attributes;

import java.util.Objects;

/**
 * One side of a duel (roadmap C3/1.6): everything {@link DuelModel} needs to compute
 * that combatant's time-to-kill, deliberately decoupled from {@code engine.core.Player}
 * so the duel model stays a pure, directly testable function — not tied to how
 * positions/weapons/armor get tracked in a live match (that wiring is later work).
 *
 * @param attributes     this combatant's skill attributes
 * @param weapon         this combatant's weapon
 * @param distance       distance to the opponent, in game units
 * @param movementState  this combatant's own movement state
 * @param expectation    how much this combatant expects contact right now, {@code [0, 1]}
 *                       — {@code 0} fully surprised, {@code 1} fully expected. Externally
 *                       supplied on purpose: see {@link DuelModel}'s class doc
 * @param armored        whether this combatant is wearing armor — read by the
 *                       <em>opponent's</em> damage calculation, not this combatant's own
 * @param health         this combatant's current health entering this fight, in
 *                       {@code (0, FULL_HEALTH]} — less than full if already wounded
 *                       from an earlier fight in the same life (roadmap C4: trades)
 * @param flashPenalty   this combatant's current flash-induced reaction penalty,
 *                       {@code [0, 1]} — {@code 0} unaffected, {@code 1} maximal (just
 *                       past full blindness). Externally supplied, same as {@code
 *                       expectation}: {@code engine.core.Player#flashPenalty} is the
 *                       real source (roadmap H2). Read by {@link DuelModel#tReact}
 * @param designatedIgl  whether this combatant is currently their side's designated
 *                       IGL (roadmap I, P7/§9) — {@code false} for every pre-P7 call
 *                       site via the convenience constructors below. Externally
 *                       supplied, same as {@code expectation}/{@code flashPenalty}:
 *                       {@code engine.core.Player#isDesignatedIgl} is the real source.
 *                       Read by {@link DuelModel#tReact}, which also reads {@code
 *                       attributes().leadership()} when this is {@code true}
 */
public record Combatant(
        Attributes attributes,
        WeaponDefinition weapon,
        double distance,
        MovementState movementState,
        double expectation,
        boolean armored,
        double health,
        double flashPenalty,
        boolean designatedIgl) {

    /** CS's fixed starting health — a game rule, not a skill attribute. */
    public static final double FULL_HEALTH = 100.0;

    /**
     * Validates this combatant's inputs.
     *
     * @throws NullPointerException     if {@code attributes}, {@code weapon}, or
     *                                   {@code movementState} is null
     * @throws IllegalArgumentException if {@code distance} is negative or non-finite,
     *                                   {@code expectation} is outside {@code [0, 1]},
     *                                   {@code health} is outside {@code (0, FULL_HEALTH]},
     *                                   or {@code flashPenalty} is outside {@code [0, 1]}
     */
    public Combatant {
        Objects.requireNonNull(attributes, "attributes");
        Objects.requireNonNull(weapon, "weapon");
        Objects.requireNonNull(movementState, "movementState");
        if (!Double.isFinite(distance) || distance < 0) {
            throw new IllegalArgumentException("distance must be finite and nonnegative, was " + distance);
        }
        if (!Double.isFinite(expectation) || expectation < 0 || expectation > 1) {
            throw new IllegalArgumentException("expectation must be in [0, 1], was " + expectation);
        }
        if (!Double.isFinite(health) || health <= 0 || health > FULL_HEALTH) {
            throw new IllegalArgumentException("health must be in (0, " + FULL_HEALTH + "], was " + health);
        }
        if (!Double.isFinite(flashPenalty) || flashPenalty < 0 || flashPenalty > 1) {
            throw new IllegalArgumentException("flashPenalty must be in [0, 1], was " + flashPenalty);
        }
    }

    /**
     * Creates a combatant at full health with no flash penalty and not currently
     * designated IGL — the common case for a fresh, unwounded, unflashed fight.
     *
     * @param attributes    this combatant's skill attributes
     * @param weapon        this combatant's weapon
     * @param distance      distance to the opponent, in game units
     * @param movementState this combatant's own movement state
     * @param expectation   how much this combatant expects contact right now, {@code [0, 1]}
     * @param armored       whether this combatant is wearing armor
     */
    public Combatant(
            Attributes attributes, WeaponDefinition weapon, double distance, MovementState movementState,
            double expectation, boolean armored) {
        this(attributes, weapon, distance, movementState, expectation, armored, FULL_HEALTH, 0.0, false);
    }

    /**
     * Creates a combatant with no flash penalty and not currently designated IGL — the
     * common case outside a trade (roadmap C4), which is the only place a nonzero
     * {@code health} matters today.
     *
     * @param attributes    this combatant's skill attributes
     * @param weapon        this combatant's weapon
     * @param distance      distance to the opponent, in game units
     * @param movementState this combatant's own movement state
     * @param expectation   how much this combatant expects contact right now, {@code [0, 1]}
     * @param armored       whether this combatant is wearing armor
     * @param health        this combatant's current health entering this fight
     */
    public Combatant(
            Attributes attributes, WeaponDefinition weapon, double distance, MovementState movementState,
            double expectation, boolean armored, double health) {
        this(attributes, weapon, distance, movementState, expectation, armored, health, 0.0, false);
    }
}
