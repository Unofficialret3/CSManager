package io.github.unofficialret3.cssim.engine.core;

import io.github.unofficialret3.cssim.engine.map.Mover;

/**
 * A player in a round: identity, side, movement, and attributes (roadmap C1, 1.8).
 * Economic rounds attach owned weapons, finite armor, kits and grenade inventory.
 * Historical diagnostic rounds leave that inventory absent and use their fixed setup.
 */
public final class Player {

    /** CS's fixed starting health — a game rule, not a skill attribute. */
    public static final double FULL_HEALTH = 100.0;

    private final PlayerId id;
    private final Side side;
    private final Mover mover;
    private final Attributes attributes;
    private final Disposition disposition;
    private final boolean isDesignatedIgl;
    private boolean alive = true;
    private double health = FULL_HEALTH;
    /** Tick this player stops being fully blind (roadmap H2); {@code 0} means "never flashed". */
    private int flashFullBlindUntilTick = 0;
    /** Tick this player's reaction penalty reaches zero; always {@code >= flashFullBlindUntilTick}. */
    private int flashFadeUntilTick = 0;
    /** Consecutive ticks this player has stood in molotov fire (roadmap H3); resets to
     * zero the instant they leave, read by {@code MolotovFire.damagePerTick}. */
    private int fireExposureTicks = 0;

    private io.github.unofficialret3.cssim.engine.economy.Loadout physicalLoadout;
    private io.github.unofficialret3.cssim.engine.combat.WeaponDefinition equippedWeapon;
    private int equippedDefuseTicks;

    /** Returns actual owned equipment in economic rounds, absent in historical diagnostics.
     * @return immutable inventory snapshot
     */
    public java.util.Optional<io.github.unofficialret3.cssim.engine.economy.Loadout> loadout() {
        return java.util.Optional.ofNullable(physicalLoadout);
    }

    /** Engine assembly alone installs purchased gear before the first tick. */
    void equip(io.github.unofficialret3.cssim.engine.economy.Loadout loadout,
            io.github.unofficialret3.cssim.engine.economy.EconomyRules rules) {
        if (physicalLoadout != null) throw new IllegalStateException("Already equipped");
        equippedWeapon = rules.weapons().require(loadout.primary().isBlank() ? loadout.secondary() : loadout.primary());
        physicalLoadout = loadout;
        equippedDefuseTicks = loadout.kit() ? rules.equipment().defuseWithKit() : rules.equipment().defuseWithoutKit();
    }

    /** Keeps the fixed-weapon diagnostic path explicit while using owned gear in economic play. */
    io.github.unofficialret3.cssim.engine.combat.WeaponDefinition weapon(
            io.github.unofficialret3.cssim.engine.combat.WeaponDefinition fallback) {
        return equippedWeapon == null ? fallback : equippedWeapon;
    }

    /** Actual kit ownership determines the duration at the start of each attempt. */
    int defuseTicks(int fallback) { return physicalLoadout == null ? fallback : equippedDefuseTicks; }

    /** Returns how long this player's own defuse attempt would take — own-state
     * information (kit ownership) a planner may read to check an objective deadline
     * (roadmap §2.1-C), with exactly the duration {@link RoundState#startDefuse} uses.
     * @param fallback the round rules' default defuse duration, used without owned gear
     * @return the defuse duration in ticks
     */
    public int expectedDefuseTicks(int fallback) { return defuseTicks(fallback); }

    /** The simulator consumes a real grenade once, after validating the physical request. */
    void consumeUtility(UtilityKind kind) {
        if (physicalLoadout == null) return;
        var gear = physicalLoadout;
        if (!alive || (kind != UtilityKind.SMOKE && kind != UtilityKind.FLASH)
                || (kind == UtilityKind.SMOKE ? gear.smokes() : gear.flashes()) == 0)
            throw new IllegalStateException("No usable owned grenade");
        physicalLoadout = new io.github.unofficialret3.cssim.engine.economy.Loadout(gear.primary(),gear.secondary(),gear.armor(),
                gear.helmet(),gear.kit(),gear.smokes()-(kind==UtilityKind.SMOKE?1:0),gear.flashes()-(kind==UtilityKind.FLASH?1:0));
    }

    /** Only the combat scheduler applies armor depletion from an actual firing quantum. */
    void consumeArmor(int amount) {
        if (physicalLoadout == null) throw new IllegalStateException("No physical armor state");
        var gear=physicalLoadout;
        if(amount<0 || amount>gear.armor()) throw new IllegalArgumentException("Invalid armor consumption");
        physicalLoadout=new io.github.unofficialret3.cssim.engine.economy.Loadout(gear.primary(),gear.secondary(),gear.armor()-amount,
                gear.helmet(),gear.kit(),gear.smokes(),gear.flashes());
    }

    /**
     * Creates a player, alive, at whatever position its {@link Mover} starts at, with a
     * neutral {@link Disposition} (roadmap F5) and not currently designated IGL — a
     * convenience for callers that don't care about personality-level bias: most engine
     * tests, {@code PlaceholderAi} fixtures, and every {@code Roster}-loaded player
     * until Block K generates real dispositions.
     *
     * @param id         this player's identifier
     * @param side       this player's team side
     * @param mover      this player's position and movement
     * @param attributes this player's skill attributes
     */
    public Player(PlayerId id, Side side, Mover mover, Attributes attributes) {
        this(id, side, mover, attributes, Disposition.NEUTRAL, false);
    }

    /**
     * Creates a player, alive, at whatever position its {@link Mover} starts at, not
     * currently designated IGL (roadmap I, P0-P6 behavior, unchanged) — every caller
     * predating roadmap I's P7.
     *
     * @param id          this player's identifier
     * @param side        this player's team side
     * @param mover       this player's position and movement
     * @param attributes  this player's skill attributes
     * @param disposition this player's disposition (roadmap F5) — what they want to do,
     *                    distinct from {@code attributes}' what they're capable of
     */
    public Player(PlayerId id, Side side, Mover mover, Attributes attributes, Disposition disposition) {
        this(id, side, mover, attributes, disposition, false);
    }

    /**
     * Creates a player, alive, at whatever position its {@link Mover} starts at.
     *
     * @param id              this player's identifier
     * @param side            this player's team side
     * @param mover           this player's position and movement
     * @param attributes      this player's skill attributes
     * @param disposition     this player's disposition (roadmap F5) — what they want to
     *                        do, distinct from {@code attributes}' what they're capable of
     * @param isDesignatedIgl whether this player is currently their side's designated
     *                        IGL (roadmap I, P7/§9) — fixed for the whole round; a dead
     *                        IGL is still "the IGL" for this purpose, see
     *                        {@code engine.ai.TransitionKind}'s dead-IGL policy for how
     *                        P6 handles that case at the call level instead
     */
    public Player(PlayerId id, Side side, Mover mover, Attributes attributes, Disposition disposition,
            boolean isDesignatedIgl) {
        this.id = id;
        this.side = side;
        this.mover = mover;
        this.attributes = attributes;
        this.disposition = disposition;
        this.isDesignatedIgl = isDesignatedIgl;
    }

    /**
     * Returns this player's identifier.
     *
     * @return the {@link PlayerId}
     */
    public PlayerId id() {
        return id;
    }

    /**
     * Returns this player's team side.
     *
     * @return the {@link Side}
     */
    public Side side() {
        return side;
    }

    /**
     * Returns this player's position and movement.
     *
     * @return the {@link Mover}
     */
    public Mover mover() {
        return mover;
    }

    /**
     * Returns this player's skill attributes.
     *
     * @return the {@link Attributes}
     */
    public Attributes attributes() {
        return attributes;
    }

    /**
     * Returns this player's disposition.
     *
     * @return the {@link Disposition}
     */
    public Disposition disposition() {
        return disposition;
    }

    /**
     * Returns whether this player is currently their side's designated IGL (roadmap I,
     * P7/§9) — fixed for the whole round.
     *
     * @return {@code true} if this player is the designated IGL
     */
    public boolean isDesignatedIgl() {
        return isDesignatedIgl;
    }

    /**
     * Returns whether this player is still alive.
     *
     * @return {@code true} if alive
     */
    public boolean alive() {
        return alive;
    }

    /**
     * Returns this player's current health. Fresh at {@link #FULL_HEALTH} for every new
     * round — health doesn't carry between rounds, only within one life.
     *
     * @return the current health, in {@code [0, FULL_HEALTH]}
     */
    public double health() {
        return health;
    }

    /**
     * Marks this player dead outright, regardless of remaining health. Package-private:
     * only {@link RoundState} calls this, so bomb-carry/plant/defuse fallout is always
     * handled alongside it.
     *
     * @throws IllegalStateException if this player is already dead
     */
    void kill() {
        if (!alive) {
            throw new IllegalStateException(id + " is already dead");
        }
        alive = false;
        health = 0;
    }

    /**
     * Reduces this player's health, killing them if it reaches zero. Package-private:
     * only {@link RoundState} calls this, for the same reason as {@link #kill()}.
     *
     * @param amount damage to apply, must be positive
     * @return {@code true} if this damage killed the player
     * @throws IllegalStateException    if this player is already dead
     * @throws IllegalArgumentException if {@code amount} is not positive
     */
    boolean takeDamage(double amount) {
        if (!alive) {
            throw new IllegalStateException(id + " is already dead");
        }
        if (!Double.isFinite(amount) || amount <= 0) {
            throw new IllegalArgumentException("amount must be positive, was " + amount);
        }
        health = Math.max(0, health - amount);
        if (health <= 0) {
            alive = false;
        }
        return !alive;
    }

    /**
     * Applies a flashbang exposure starting at {@code currentTick} (roadmap H2):
     * {@link #isFullyBlind} for {@code fullBlindTicks}, then {@link #flashPenalty}
     * decaying linearly to zero over the following {@code fadeTicks}. A second flash
     * only ever extends the effect — each end tick is taken as the max of its current
     * value and this call's candidate, never shortened by a weaker or already-expiring
     * flash. (Overlapping flashes of very different strength can blend into an odd
     * combined window rather than a realistic composite; an accepted simplification,
     * not a bug — see DECISIONS.md.) Package-private: only {@link RoundSimulator} calls
     * this, so it stays the single place flash exposure gets decided.
     *
     * @param currentTick   the tick this exposure happens at
     * @param fullBlindTicks how many ticks of full blindness this exposure causes
     * @param fadeTicks      how many ticks of fading reaction penalty follow
     * @throws IllegalArgumentException if any argument is negative
     */
    void applyFlash(int currentTick, int fullBlindTicks, int fadeTicks) {
        if (currentTick < 0 || fullBlindTicks < 0 || fadeTicks < 0) {
            throw new IllegalArgumentException("currentTick, fullBlindTicks and fadeTicks must be nonnegative");
        }
        int candidateFullBlindUntil = currentTick + fullBlindTicks;
        int candidateFadeUntil = candidateFullBlindUntil + fadeTicks;
        flashFullBlindUntilTick = Math.max(flashFullBlindUntilTick, candidateFullBlindUntil);
        flashFadeUntilTick = Math.max(flashFadeUntilTick, candidateFadeUntil);
    }

    /**
     * Returns whether this player is fully blind (can perceive nothing) at {@code tick}.
     *
     * @param tick the tick to check
     * @return {@code true} if {@code tick} falls within an active full-blind window
     */
    public boolean isFullyBlind(int tick) {
        return tick < flashFullBlindUntilTick;
    }

    /**
     * Returns this player's flash-induced reaction-time penalty at {@code tick} (roadmap
     * H2, read by {@code DuelModel.tReact}): {@code 1.0} throughout the full-blind
     * window, decaying linearly to {@code 0.0} across the fade window that follows, and
     * {@code 0.0} outside both.
     *
     * @param tick the tick to check
     * @return the penalty, in {@code [0, 1]}
     */
    public double flashPenalty(int tick) {
        if (isFullyBlind(tick)) {
            return 1.0;
        }
        if (tick >= flashFadeUntilTick || flashFadeUntilTick <= flashFullBlindUntilTick) {
            return 0.0;
        }
        return (double) (flashFadeUntilTick - tick) / (flashFadeUntilTick - flashFullBlindUntilTick);
    }

    /**
     * Updates this player's continuous fire-exposure counter (roadmap H3): increments
     * if {@code inFire}, otherwise resets to zero. Package-private: only {@link
     * RoundSimulator} calls this, once per tick per player, so it stays the single
     * place fire exposure gets decided.
     *
     * @param inFire whether this player is standing in active molotov fire right now
     */
    void updateFireExposure(boolean inFire) {
        fireExposureTicks = inFire ? fireExposureTicks + 1 : 0;
    }

    /**
     * Returns how many consecutive ticks this player has been standing in molotov fire.
     *
     * @return the consecutive-exposure tick count, {@code 0} if not currently in fire
     */
    public int fireExposureTicks() {
        return fireExposureTicks;
    }
}
