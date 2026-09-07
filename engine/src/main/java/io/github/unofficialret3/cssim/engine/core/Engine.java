package io.github.unofficialret3.cssim.engine.core;

/**
 * Externally-driven tick loop (roadmap 1.9): deliberately NOT a simulateMatch()-style
 * blocking call. The caller decides how many ticks happen and when, by calling
 * advanceOneTick() repeatedly — e.g. batch's Main loop (A4), or a test.
 *
 * A7 will add advanceToNextDecisionPoint()/submit() as a layer on top of this, once
 * DecisionPoint exists — nothing in this shape needs to change when that lands.
 */
public final class Engine {

    /** Fixed timestep in milliseconds (roadmap 1.4). Stored in the replay once replays exist. */
    public static final int TICK_MS = 100;

    private final MatchState state;

    /**
     * Creates a new match. Constructs the match's single {@link MatchState} (and,
     * inside it, its single {@link Rng}) — nothing about the match runs yet; call
     * {@link #advanceOneTick()} to step it.
     *
     * @param setup the static match input (map, later roster/economy)
     * @param seed  the match seed; same setup + same seed always produces the same
     *              sequence of ticks and RNG draws
     */
    public Engine(MatchSetup setup, long seed) {
        this.state = new MatchState(setup, seed);
    }

    /**
     * Advances the match by exactly one tick and emits a {@link Tick} event for it. The
     * caller controls cadence — this is a single-step primitive, not a blocking
     * run-to-completion call (roadmap 1.9).
     *
     * @return the mutated {@link MatchState}, same instance as {@link #state()}
     */
    public MatchState advanceOneTick() {
        state.advanceTick();
        state.eventStream().add(new Tick(state.tickIndex()));
        return state;
    }

    /**
     * Returns the current match state, for reading between or after ticks.
     *
     * @return the match's {@link MatchState}
     */
    public MatchState state() {
        return state;
    }
}
