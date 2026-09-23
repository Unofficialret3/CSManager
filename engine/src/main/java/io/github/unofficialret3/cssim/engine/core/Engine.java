package io.github.unofficialret3.cssim.engine.core;

import io.github.unofficialret3.cssim.engine.map.ZoneId;
import io.github.unofficialret3.cssim.engine.tactics.*;
import io.github.unofficialret3.cssim.engine.igl.Recommendation;
import io.github.unofficialret3.cssim.engine.ai.GameplanPhaseExecutor;
import io.github.unofficialret3.cssim.engine.ai.RoleAssignment;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.BiFunction;

/**
 * Externally-driven tick loop (roadmap 1.9): deliberately NOT a simulateMatch()-style
 * blocking call. The caller decides how many ticks happen and when, by calling
 * {@link #advanceOneTick()} repeatedly — e.g. batch's Main loop (A4), or a test.
 *
 * Layered on top (A7): {@link #advanceToNextDecisionPoint()} / {@link #submit(Decision)}
 * / {@link #isFinished()} implement the {@link DecisionPoint}/{@link Controller}
 * protocol from roadmap 1.9 — the same code path a human (live match) or an IGL-AI
 * (instant-sim, Block I) will drive later. A legacy engine built from {@link
 * MatchSetup} alone still has exactly one decision point, {@link MatchStart}, so for it
 * {@link #isFinished()} means "the decision-point protocol has nothing left queued"
 * rather than "the match is over". A round-aware engine (roadmap I, P2; see {@link
 * #Engine(RoundSetup, long)}) adds a second, recurring decision point, {@link
 * RoundStart}, after which {@link #isFinished()} genuinely does mean the round has
 * ended.
 */
public final class Engine {

    /** Fixed timestep in milliseconds (roadmap 1.4). Stored in the replay once replays exist. */
    public static final int TICK_MS = 100;

    private enum Phase { NOT_STARTED, AWAITING_SUBMIT, RESOLVED }

    /**
     * Round-aware lifecycle (roadmap I, P2), active only for an engine built via
     * {@link #Engine(RoundSetup, long)}/{@link #Engine(RoundSetup, long, BiFunction)}.
     * A legacy engine built from {@link MatchSetup} alone never leaves the
     * {@code MatchStart}/{@code Acknowledge} dance {@link Phase} already models above
     * — this second state machine simply doesn't exist for it, gated by
     * {@link #roundSetup} being {@code null}. P2 handles exactly one round: {@code
     * RUNNING} transitions straight to {@code FINISHED} once the round ends, rather
     * than pausing at {@code ROUND_ENDED} — Block I's P9 is what reopens {@code
     * AWAITING_ROUND_DECISIONS} for a second round.
     */
    enum MatchPhase { CREATED, AWAITING_ROUND_DECISIONS, RUNNING, ROUND_ENDED, FINISHED }

    private final MatchState state;
    private Phase phase = Phase.NOT_STARTED;
    private DecisionPoint pendingDecisionPoint;

    /** Non-null only for a round-aware engine; every round-lifecycle branch below is
     * gated on this field so a legacy engine's behavior cannot change (roadmap I, P2). */
    private final RoundSetup roundSetup;
    private final BiFunction<StandardRound.Assembly, Engine, RoundDriver> driverFactory;
    private MatchPhase roundPhase;
    private final Map<Side, Decision> bufferedRoundDecisions = new EnumMap<>(Side.class);
    private final List<AcceptedInput> journal = new ArrayList<>();
    private StandardRound.Assembly activeAssembly;
    private RoundSimulator activeSimulator;
    private RoundDriver activeDriver;
    private Map<Side, Recommendation> recommendations = Map.of();
    private final Map<Side, GameplanPlan> selectedPlans = new LinkedHashMap<>();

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
        this.roundSetup = null;
        this.driverFactory = null;
    }

    /**
     * Creates a round-aware match (roadmap I, P2): after {@link MatchStart} resolves,
     * {@link #advanceToNextDecisionPoint()} yields a {@link RoundStart} requiring one
     * {@link Decision} per {@link Side} via {@link #submit(Side, Decision)}.
     *
     * @param roundSetup this round's construction input
     * @param seed       the match seed
     * @throws NullPointerException if {@code roundSetup} is null
     */
    public Engine(RoundSetup roundSetup, long seed) {
        this(roundSetup, seed, (assembly, engine) -> assembly.look());
    }

    /**
     * Creates a round-aware match with an explicit round driver factory — the seam a
     * diagnostic wrapper (e.g. batch's {@code EncounterTrace}) attaches through,
     * applied immediately before the round starts ticking. The factory receives the
     * assembled round and this engine (for e.g. reading {@link #state()}'s tick index),
     * and returns the {@link RoundDriver} the round will actually run with.
     *
     * @param roundSetup    this round's construction input
     * @param seed          the match seed
     * @param driverFactory produces the round's driver from its {@link
     *                      StandardRound.Assembly} and this engine; {@code (assembly,
     *                      engine) -> assembly.look()} for no decoration
     * @throws NullPointerException if {@code roundSetup} or {@code driverFactory} is null
     */
    public Engine(RoundSetup roundSetup, long seed, BiFunction<StandardRound.Assembly, Engine, RoundDriver> driverFactory) {
        Objects.requireNonNull(roundSetup, "roundSetup");
        Objects.requireNonNull(driverFactory, "driverFactory");
        this.state = new MatchState(new MatchSetup(roundSetup.map().mapId()), seed);
        roundSetup.tactics().validate(roundSetup);
        this.roundSetup = roundSetup;
        this.driverFactory = driverFactory;
        this.roundPhase = MatchPhase.CREATED;
    }

    /**
     * Advances the match by exactly one tick and emits a {@link Tick} event for it. The
     * caller controls cadence — this is a single-step primitive, not a blocking
     * run-to-completion call (roadmap 1.9). Once a round-aware engine's round has ended,
     * further calls are a no-op and return the unchanged state — a frame-driven caller
     * (e.g. the viewer stepping once more before it notices completion) may overshoot by
     * a tick.
     *
     * @return the mutated {@link MatchState}, same instance as {@link #state()}
     * @throws IllegalStateException if this is a round-aware engine currently awaiting
     *                                {@link RoundStart} decisions
     */
    public MatchState advanceOneTick() {
        if (roundSetup != null) {
            if (roundPhase == MatchPhase.CREATED || roundPhase == MatchPhase.AWAITING_ROUND_DECISIONS) {
                throw new IllegalStateException("cannot advance ticks while awaiting round decisions");
            }
            if (roundPhase == MatchPhase.RUNNING) {
                activeSimulator.advanceOneTick();
                if (activeAssembly.round().isOver()) {
                    // P2 handles exactly one round; this collapses straight to FINISHED
                    // rather than pausing at ROUND_ENDED, which P9 uses once
                    // AWAITING_ROUND_DECISIONS reopens for a second round.
                    roundPhase = MatchPhase.FINISHED;
                }
                return state;
            }
            // roundPhase == FINISHED (or ROUND_ENDED, unreachable in P2): an extra tick
            // after the round already ended is a benign race for a frame-driven caller
            // (e.g. the viewer stepping once more before it notices completion) — matches
            // RoundSimulator's own established no-op-when-over philosophy, not a caller
            // error like the two throws above.
            return state;
        }
        return advanceInternalTick();
    }

    /**
     * Package-private: the clock bump and {@link Tick} event only, reused by the
     * public {@link #advanceOneTick()} above (legacy engines, and round-aware engines
     * outside {@link MatchPhase#RUNNING}) and by {@link RoundSimulator}'s own tick
     * (roadmap I, P2) — never re-entrant through the public method above, which is
     * what made the old {@code RoundSimulator}-calls-{@code Engine} call graph
     * recursive.
     *
     * @return the mutated {@link MatchState}, same instance as {@link #state()}
     */
    MatchState advanceInternalTick() {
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
        if (phase == Phase.NOT_STARTED) {
            phase = Phase.AWAITING_SUBMIT;
            pendingDecisionPoint = new MatchStart();
            return pendingDecisionPoint;
        }
        if (roundSetup != null && roundPhase == MatchPhase.CREATED) {
            roundPhase = MatchPhase.AWAITING_ROUND_DECISIONS;
            phase = Phase.AWAITING_SUBMIT;
            recommendations = roundSetup.tactics().recommend(roundSetup, state.rng());
            pendingDecisionPoint = new RoundStart(0);
            return pendingDecisionPoint;
        }
        throw new IllegalStateException(
                "no further decision points defined yet — call only while !isFinished()");
    }

    /**
     * Submits a {@link Controller}'s response to the decision point most recently
     * returned by {@link #advanceToNextDecisionPoint()}.
     *
     * @param decision the controller's decision
     * @throws IllegalStateException if there is no pending decision point to resolve —
     *                                {@link #advanceToNextDecisionPoint()} must be
     *                                called first — or the pending decision point is
     *                                round-scoped (use {@link #submit(Side, Decision)}
     *                                instead)
     */
    public void submit(Decision decision) {
        if (phase != Phase.AWAITING_SUBMIT) {
            throw new IllegalStateException("no pending decision — call advanceToNextDecisionPoint() first");
        }
        if (!(pendingDecisionPoint instanceof MatchStart)) {
            throw new IllegalStateException(
                    "pending decision point is round-scoped — call submit(Side, Decision) instead");
        }
        phase = Phase.RESOLVED;
    }

    /**
     * Submits one team's response to the pending {@link RoundStart} decision (roadmap
     * I, P2). Both sides must submit before the round begins; a buffered decision is
     * inert — no RNG consumed, no journal entry, no round assembled — until then. Once
     * both are in, they commit in stable {@link Side#T}-then-{@link Side#CT} order
     * regardless of submission arrival order, and the round is assembled via {@link
     * StandardRound#assemble(RoundSetup, Engine)} (reusing this engine's own RNG) — not
     * from the constructor-time {@code roundSetup} field verbatim, but from a derived
     * setup carrying the committed decisions' merged gameplan zone objectives (roadmap
     * I, P8b; see {@link #withCommittedGameplanChoices()}) — and the engine transitions
     * to {@link MatchPhase#RUNNING}.
     *
     * @param side     which team is responding
     * @param decision that team's decision
     * @throws NullPointerException     if {@code side} or {@code decision} is null
     * @throws IllegalStateException    if this engine is not round-aware, no {@link
     *                                   RoundStart} is currently pending, or {@code side}
     *                                   already submitted a decision for it
     * @throws IllegalArgumentException if a {@code GameplanChoice} names a player who
     *                                   is not on {@code side}
     */
    public void submit(Side side, Decision decision) {
        Objects.requireNonNull(side, "side");
        Objects.requireNonNull(decision, "decision");
        if (roundSetup == null) {
            throw new IllegalStateException("this engine is not round-aware");
        }
        if (phase != Phase.AWAITING_SUBMIT || !(pendingDecisionPoint instanceof RoundStart roundStart)) {
            throw new IllegalStateException("no pending RoundStart decision — call advanceToNextDecisionPoint() first");
        }
        if (bufferedRoundDecisions.containsKey(side)) {
            throw new IllegalStateException(side + " already submitted a decision for this RoundStart");
        }
        if (decision instanceof Acknowledge && recommendations.containsKey(side)) decision = GameplanChoice.select(recommendations.get(side).selected().id());
        if (decision instanceof GameplanChoice choice) {
            validateGameplanChoiceSide(side, choice);
        }
        bufferedRoundDecisions.put(side, decision);
        if (bufferedRoundDecisions.size() < Side.values().length) {
            return;
        }
        // Assemble the round into locals first, and only mutate this engine's own state
        // (journal, buffered decisions, phase, roundPhase, active*) once every step below
        // has succeeded — driverFactory is caller-supplied code and StandardRound.assemble
        // could in principle throw, and we don't want a partial commit to leave the engine
        // stuck in MatchPhase.RUNNING with activeSimulator == null (which would NPE on the
        // next advanceOneTick() instead of surfacing the real failure).
        StandardRound.Assembly assembly = StandardRound.assemble(withCommittedGameplanChoices(), this);
        RoundDriver driver = driverFactory.apply(assembly, this);
        GameplanPhaseExecutor phases = null;
        if (!selectedPlans.isEmpty()) {
            Map<Side, List<PlayerId>> ordered = new LinkedHashMap<>();
            Map<Side, PlayerId> igls = new LinkedHashMap<>();
            for (Side team : List.of(Side.T, Side.CT)) {
                ordered.put(team, roundSetup.players().stream().filter(p -> p.side()==team).map(RoundSetup.PlayerSetup::id).toList());
                roundSetup.players().stream().filter(p -> p.side()==team && p.isDesignatedIgl()).findFirst().ifPresent(p -> igls.put(team,p.id()));
            }
            for (var entry : selectedPlans.entrySet()) {
                var assignment = new GameplanAssignment(RoundTactics.initial(entry.getValue()), ordered.get(entry.getKey()));
                assignment.utilityObjectivesByPlayer().forEach((id, goal) -> assembly.tactical().applyGameplanUtilityCall(id, java.util.Optional.of(goal)));
            }
            phases = new GameplanPhaseExecutor(driver, assembly.tactical(), selectedPlans, ordered, igls, assembly.map(), assembly.round().players(), roundSetup.tactics().roles());
            driver = phases;
        }
        RoundSimulator simulator = new RoundSimulator(this, assembly.round(), assembly.map(),
                List.of(new io.github.unofficialret3.cssim.engine.map.StaticSightBlocker(assembly.map())),
                assembly.weapon(), driver);
        if (phases != null) phases.attachSimulator(simulator);
        assembly.look().attachSimulator(simulator);
        assembly.tactical().attachSimulator(simulator);

        for (Side committed : List.of(Side.T, Side.CT)) {
            if (selectedPlans.containsKey(committed)) {
                var recommendation=recommendations.get(committed);
                simulator.recordTactic(committed,null,TacticEvent.Kind.SELECTED,selectedPlans.get(committed).id()
                        + (recommendation==null ? " override" : " suggested="+recommendation.selected().id()+" reasons="+recommendation.reasons()));
            }
            journal.add(new AcceptedInput(roundStart.roundIndex(), committed, bufferedRoundDecisions.get(committed)));
        }
        bufferedRoundDecisions.clear();
        activeAssembly = assembly;
        activeDriver = driver;
        activeSimulator = simulator;
        phase = Phase.RESOLVED;
        roundPhase = MatchPhase.RUNNING;
    }

    /** Rejects a {@link GameplanChoice} naming a player who isn't on {@code side} —
     *  a caller bug, checked before the choice is buffered so a rejected side remains
     *  free to resubmit (roadmap I, P8b). */
    private void validateGameplanChoiceSide(Side side, GameplanChoice choice) {
        if (!choice.planId().isBlank()) roundSetup.tactics().require(side, choice.planId());
        for (PlayerId playerId : choice.zoneObjectives().keySet()) {
            boolean onSide = roundSetup.players().stream()
                    .anyMatch(player -> player.id().equals(playerId) && player.side() == side);
            if (!onSide) {
                throw new IllegalArgumentException(
                        side + "'s GameplanChoice contains a zone objective for " + playerId
                                + ", who is not on that side");
            }
        }
    }

    /** Builds the effective RoundSetup this barrier's committed decisions produce
     *  (roadmap I, P8b): a side that submitted a GameplanChoice contributes exactly
     *  that map for its own players — full-replace, not an overlay: a player of a
     *  GameplanChoice-submitting side who isn't individually named in it gets NO
     *  objective, never a fall-back to the original roundSetup's (now-discarded)
     *  entry for them (already validated to contain only that side's PlayerIds, see
     *  validateGameplanChoiceSide); a side that acknowledged contributes exactly its
     *  slice of the original roundSetup's gameplanZoneObjectives, unchanged — so an
     *  all-Acknowledge round (every pre-P8b production caller) produces a content-
     *  identical merged map to what roundSetup already carried, preserving full
     *  backward compatibility. */
    private RoundSetup withCommittedGameplanChoices() {
        Map<PlayerId, ZoneId> merged = new LinkedHashMap<>();
        var roles = new LinkedHashMap<>(roundSetup.roleAssignments());
        selectedPlans.clear();
        for (Side side : List.of(Side.T, Side.CT)) {
            if (bufferedRoundDecisions.get(side) instanceof GameplanChoice c && !c.planId().isBlank()) {
                var graph = roundSetup.tactics().require(side, c.planId()); selectedPlans.put(side, graph);
                var ids=roundSetup.players().stream().filter(p -> p.side()==side).map(RoundSetup.PlayerSetup::id).toList();
                var definition=RoundTactics.initial(graph);
                for (int i=0;i<ids.size();i++) {
                    var slot=definition.slots().get(i); merged.put(ids.get(i),slot.zoneObjective());
                    if (!slot.role().isBlank()) roles.put(ids.get(i), RoleAssignment.pinnedTo(roundSetup.tactics().roles().require(slot.role()),slot.zoneObjective()));
                }
            }
        }
        for (RoundSetup.PlayerSetup player : roundSetup.players()) {
            Decision decision = bufferedRoundDecisions.get(player.side());
            if (selectedPlans.containsKey(player.side())) continue;
            if (decision instanceof GameplanChoice choice) {
                if (choice.zoneObjectives().containsKey(player.id())) {
                    merged.put(player.id(), choice.zoneObjectives().get(player.id()));
                }
                // else: this player's side submitted a GameplanChoice that doesn't name
                // them — full-replace semantics: no objective for them, never a fall-back
                // to the original roundSetup's (now-discarded) entry. Matches RoundSetup's
                // own established "need not cover every player" convention.
            } else if (roundSetup.gameplanZoneObjectives().containsKey(player.id())) {
                merged.put(player.id(), roundSetup.gameplanZoneObjectives().get(player.id()));
            }
        }
        return new RoundSetup(roundSetup.map(), roundSetup.weapon(), roundSetup.players(),
                roles, roundSetup.aiWeights(), merged, roundSetup.tactics());
    }

    /** Returns cached suggestions without RNG consumption or mutable world state.
     * @return immutable side-local suggestions generated at RoundStart
     */
    public Map<Side, Recommendation> recommendations() { return recommendations; }

    /**
     * Returns whether the decision-point protocol has nothing left queued. For a legacy
     * (non-round-aware) engine this becomes {@code true} once {@link MatchStart} is
     * resolved; for a round-aware engine it becomes {@code true} once the round has run
     * to completion (see {@link MatchPhase#FINISHED}).
     *
     * @return {@code true} if there is no further decision point to advance to
     */
    public boolean isFinished() {
        if (roundSetup == null) {
            return phase == Phase.RESOLVED;
        }
        return roundPhase == MatchPhase.FINISHED;
    }

    /**
     * Returns this round-aware match's accepted input journal (roadmap I, P2) — the
     * canonical, immutable record of every committed {@link RoundStart} decision, in
     * commit order. Replay reconstructs a match as {@code RoundSetup + seed + this
     * journal}.
     *
     * @return the journal so far, oldest first
     * @throws IllegalStateException if this engine is not round-aware
     */
    public List<AcceptedInput> journal() {
        requireRoundAware();
        return List.copyOf(journal);
    }

    /**
     * Returns this round-aware match's current round state.
     *
     * @return the round
     * @throws IllegalStateException if this engine is not round-aware, or no round has
     *                                 been assembled yet
     */
    public RoundState round() {
        return activeAssembly().round();
    }

    /**
     * Returns this round-aware match's simulator, once the round has started.
     *
     * @return the simulator
     * @throws IllegalStateException if this engine is not round-aware, or the round
     *                                 has not started yet
     */
    public RoundSimulator simulator() {
        requireRoundAware();
        if (activeSimulator == null) {
            throw new IllegalStateException("round has not started yet — submit both RoundStart decisions first");
        }
        return activeSimulator;
    }

    /**
     * Returns this round-aware match's round driver, once the round has started —
     * whatever this engine's driver factory (roadmap I, P2 §8) produced.
     *
     * @return the driver
     * @throws IllegalStateException if this engine is not round-aware, or the round
     *                                 has not started yet
     */
    public RoundDriver driver() {
        requireRoundAware();
        if (activeDriver == null) {
            throw new IllegalStateException("round has not started yet — submit both RoundStart decisions first");
        }
        return activeDriver;
    }

    /**
     * Returns the round this engine assembled once its {@link RoundStart} barrier
     * committed. Package-private: an internal detail Task 2 (round ticking) and this
     * task's own tests need; external callers use {@link #round()}/{@link
     * #simulator()}/{@link #driver()} instead once Task 2 adds them.
     *
     * @return the assembled round
     * @throws IllegalStateException if this engine is not round-aware, or no round has
     *                                 been assembled yet
     */
    StandardRound.Assembly activeAssembly() {
        requireRoundAware();
        if (activeAssembly == null) {
            throw new IllegalStateException("no round has been assembled yet — submit both RoundStart decisions first");
        }
        return activeAssembly;
    }

    private void requireRoundAware() {
        if (roundSetup == null) {
            throw new IllegalStateException("this engine is not round-aware");
        }
    }
}
