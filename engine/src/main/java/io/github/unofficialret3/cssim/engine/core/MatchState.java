package io.github.unofficialret3.cssim.engine.core;

/**
 * Mutable per-match state, explicitly threaded through the engine (roadmap 1.1).
 * tickIndex is the engine's only notion of time — no wall-clock reads anywhere in this
 * module (roadmap 1.1/1.4).
 *
 * Mutated in place rather than rebuilt per tick: once players/rounds/economy attach in
 * later blocks, rebuilding an immutable snapshot every 100ms tick gets expensive at the
 * batch scale Block D targets (10,000 matches). advanceTick() is package-private so only
 * Engine's loop can move time forward.
 */
public final class MatchState {

    private final MatchSetup setup;
    private final Rng rng;
    private final EventStream eventStream;
    private int tickIndex;

    /**
     * Package-private: only {@link Engine} may construct a {@code MatchState}, so
     * there is exactly one per match and exactly one {@link Rng} instance backing it.
     *
     * @param setup the static match input (map, later roster/economy)
     * @param seed  the match seed, forwarded to the new {@link Rng}
     */
    MatchState(MatchSetup setup, long seed) {
        this.setup = setup;
        this.rng = new Rng(seed);
        this.eventStream = new EventStream();
        this.tickIndex = 0;
    }

    /**
     * Returns the static input this match was set up with.
     *
     * @return the match's {@link MatchSetup}
     */
    public MatchSetup setup() {
        return setup;
    }

    /**
     * Returns this match's single RNG instance.
     *
     * @return the match's {@link Rng}
     */
    public Rng rng() {
        return rng;
    }

    /**
     * Returns the current tick.
     *
     * @return the tick index, starting at 0 before any tick has been advanced
     */
    public int tickIndex() {
        return tickIndex;
    }

    /**
     * Returns this match's event output.
     *
     * @return the match's {@link EventStream}
     */
    public EventStream eventStream() {
        return eventStream;
    }

    /**
     * Advances time by exactly one tick. Package-private so only {@link Engine}'s loop
     * can move time forward — nothing outside {@code core} can desync {@code tickIndex}
     * from whatever else the loop does per tick later.
     */
    void advanceTick() {
        tickIndex++;
    }
}
