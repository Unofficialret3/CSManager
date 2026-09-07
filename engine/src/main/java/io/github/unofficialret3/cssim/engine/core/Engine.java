package io.github.unofficialret3.cssim.engine.core;

/**
 * Externally-driven tick loop (roadmap 1.9): deliberately NOT a simulateMatch()-style
 * blocking call. The caller decides how many ticks happen and when, by calling
 * {@link #advanceOneTick()} repeatedly — e.g. batch's Main loop (A4), or a test.
 *
 * Layered on top (A7): {@link #advanceToNextDecisionPoint()} / {@link #submit(Decision)}
 * / {@link #isFinished()} implement the {@link DecisionPoint}/{@link Controller}
 * protocol from roadmap 1.9 — the same code path a human (live match) or an IGL-AI
 * (instant-sim, Block I) will drive later. Today there is exactly one decision point,
 * {@link MatchStart}, so {@link #isFinished()} means "the decision-point protocol has
 * nothing left queued" rather than "the match is over" — Block C's round-based
 * completion will broaden that meaning, not change it, once {@code ROUND_START} makes
 * decision points recur for the rest of the match. Until then, ticking past
 * {@code MatchStart} is still done with plain {@link #advanceOneTick()} calls, exactly
 * as before A7.
 */
public final class Engine {

    /** Fixed timestep in milliseconds (roadmap 1.4). Stored in the replay once replays exist. */
    public static final int TICK_MS = 100;

    private enum Phase { NOT_STARTED, AWAITING_SUBMIT, RESOLVED }

    private final MatchState state;
    private Phase phase = Phase.NOT_STARTED;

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

    /**
     * Advances to the next point where the engine needs an external decision before it
     * can continue (roadmap 1.9). Must only be called while {@link #isFinished()} is
     * {@code false}.
     *
     * @return the decision point the engine is now paused at
     * @throws IllegalStateException if a decision point is already pending (call
     *                                {@link #submit(Decision)} first) or if there is no
     *                                further decision point defined yet — today that
     *                                means {@link MatchStart} was already resolved;
     *                                Block C's {@code ROUND_START} removes that limit
     */
    public DecisionPoint advanceToNextDecisionPoint() {
        if (phase == Phase.AWAITING_SUBMIT) {
            throw new IllegalStateException("a decision point is already pending — call submit() first");
        }
        if (phase == Phase.RESOLVED) {
            throw new IllegalStateException(
                    "no further decision points defined yet — call only while !isFinished()");
        }
        phase = Phase.AWAITING_SUBMIT;
        return new MatchStart();
    }

    /**
     * Submits a {@link Controller}'s response to the decision point most recently
     * returned by {@link #advanceToNextDecisionPoint()}.
     *
     * @param decision the controller's decision
     * @throws IllegalStateException if there is no pending decision point to resolve —
     *                                {@link #advanceToNextDecisionPoint()} must be
     *                                called first
     */
    public void submit(Decision decision) {
        if (phase != Phase.AWAITING_SUBMIT) {
            throw new IllegalStateException("no pending decision — call advanceToNextDecisionPoint() first");
        }
        phase = Phase.RESOLVED;
    }

    /**
     * Returns whether the decision-point protocol has nothing left queued. Today this
     * becomes {@code true} once {@link MatchStart} is resolved; Block C broadens this to
     * mean the match/BO has actually concluded, once round-based decision points exist.
     *
     * @return {@code true} if there is no further decision point to advance to
     */
    public boolean isFinished() {
        return phase == Phase.RESOLVED;
    }
}
