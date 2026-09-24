package io.github.unofficialret3.cssim.engine.core;

import io.github.unofficialret3.cssim.engine.map.ZoneId;
import io.github.unofficialret3.cssim.engine.economy.*;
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

    /** Current immutable round inputs; replaced only at a repeated-round boundary.
     * Null preserves the legacy non-round engine path. */
    private RoundSetup roundSetup;
    private final BiFunction<StandardRound.Assembly, Engine, RoundDriver> driverFactory;
    private FullMatchSetup repeatedSetup;
    private int repeatedMapIndex;
    private int requestedRounds = 1;
    private int roundIndex;
    private int roundStartTick;
    private int roundEventOffset;
    private boolean aborted;
    private EconomyRules economyRules;
    private EconomyLedger economy;
    private final List<AcceptedPurchases> purchaseJournal = new ArrayList<>();
    private RoundContext context;
    private final List<MatchAcceptedInput> matchJournal = new ArrayList<>();
    private io.github.unofficialret3.cssim.engine.igl.SiteCommitmentTendency tendency;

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

    /** Creates a fixed-loadout, fixed-side lifecycle diagnostic with one RNG and clock.
     * No economy, regulation, side swaps or veto is implied by this mode.
     * @param setup persistent identities and map templates
     * @param mapIndex selected pool entry
     * @param rounds requested number of dependent rounds
     * @param seed seed for the entire run, never incremented per round
     * @return engine awaiting MatchStart, then contextual team tactic inputs
     * @throws NullPointerException if setup is null
     * @throws IndexOutOfBoundsException if mapIndex is outside the pool
     * @throws IllegalArgumentException if rounds exceed the limit or a prior describes CT
     */
    public static Engine fixedLoadoutRounds(FullMatchSetup setup, int mapIndex, int rounds, long seed) {
        Objects.requireNonNull(setup, "setup");
        if (rounds < 1 || rounds > setup.format().maxRoundsPerMap())
            throw new IllegalArgumentException("Round count outside diagnostic limits");
        var template = setup.mapPool().get(mapIndex);
        if (template.tactics().tendency().isPresent()
                && template.tactics().tendency().get().observedSide() != Side.T)
            throw new IllegalArgumentException("Plant observations can only describe attacking opponents");
        Engine engine = new Engine(template, seed);
        engine.repeatedSetup = setup;
        engine.repeatedMapIndex = mapIndex;
        engine.requestedRounds = rounds;
        engine.tendency = template.tactics().tendency().orElseGet(() ->
                io.github.unofficialret3.cssim.engine.igl.SiteCommitmentTendency.initial(Side.T, template.map().mapId()));
        engine.context = new RoundContext(mapIndex, 0, 0, setup.initialSides(mapIndex));
        return engine;
    }

    /** Creates equipped economic rounds on one fixed map/side assignment.
     * Buys precede tactics, and actual outcomes settle the ledger before survivor carry.
     * Regulation, halftime, veto and automatic buy policy are not implemented by this mode.
     * @param setup persistent teams and map content
     * @param mapIndex selected map pool entry
     * @param rounds requested dependent rounds
     * @param rules validated economy/equipment rules and catalog
     * @param seed one seed for the whole run
     * @return engine awaiting MatchStart, then BuyStart and RoundStart for each round
     * @throws NullPointerException if setup or rules is null
     * @throws IllegalArgumentException if the fixed-round setup or count is invalid
     * @throws IndexOutOfBoundsException if mapIndex is outside the pool
     */
    public static Engine economyRounds(FullMatchSetup setup, int mapIndex, int rounds, EconomyRules rules, long seed) {
        Objects.requireNonNull(rules, "rules");
        Engine engine = fixedLoadoutRounds(setup, mapIndex, rounds, seed);
        engine.economyRules = rules;
        engine.economy = EconomyLedger.start(rules, setup.teamA(), setup.teamB(), engine.context);
        engine.emitEconomySince(0);
        return engine;
    }

    /** Validates both teams' purchases before committing any engine state.
     * @param expected exact pending round context
     * @param batches one ordered purchase list for each persistent team
     * @throws NullPointerException if an input is null
     * @throws IllegalStateException unless BuyStart is pending
     * @throws IllegalArgumentException if context or any purchase is invalid
     */
    public void submitPurchases(RoundContext expected, Map<TeamId, List<Purchase>> batches) {
        if(economy == null || phase != Phase.AWAITING_SUBMIT || !(pendingDecisionPoint instanceof BuyStart))
            throw new IllegalStateException("No pending buy barrier");
        // Copy authored inputs once; both validation and journaling use these snapshots.
        Objects.requireNonNull(batches, "batches");
        var copied = new LinkedHashMap<TeamId,List<Purchase>>();
        batches.forEach((team, purchases) -> copied.put(Objects.requireNonNull(team), List.copyOf(purchases)));
        var next = economy.buy(expected, copied);
        int previousEntries = economy.entries().size();
        for(var team : List.of(repeatedSetup.teamA().id(), repeatedSetup.teamB().id()))
            purchaseJournal.add(new AcceptedPurchases(context, team, copied.get(team)));
        economy = next;
        emitEconomySince(previousEntries);
        phase = Phase.RESOLVED;
    }

    /** Returns the immutable current economy state for diagnostic consumers.
     * Player-facing controllers must receive a restricted own-team projection, not this debug API.
     * @return current ledger
     * @throws IllegalStateException if economy is not enabled
     */
    public EconomyLedger economy() {
        if(economy == null) throw new IllegalStateException("Economy is not enabled");
        return economy;
    }

    /** Returns committed purchase inputs in round/team order.
     * @return immutable accepted purchase prefix
     */
    public List<AcceptedPurchases> purchaseJournal() { return List.copyOf(purchaseJournal); }

    /** Appends only newly committed ledger entries; failures never reach this method. */
    private void emitEconomySince(int previousEntries) {
        for(int i=previousEntries;i<economy.entries().size();i++)
            state.eventStream().add(new EconomyAdjusted(state.tickIndex(),economy.entries().get(i)));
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
                if (repeatedSetup != null && state.tickIndex() >= repeatedSetup.format().maxTicksPerSeries()) {
                    aborted = true;
                    state.eventStream().add(new RoundLifecycle(state.tickIndex(), context, RoundLifecycle.Kind.ABORTED));
                    roundPhase = MatchPhase.FINISHED;
                    return state;
                }
                activeSimulator.advanceOneTick();
                if (activeAssembly.round().isOver()) {
                    // P2 handles exactly one round; this collapses straight to FINISHED
                    // rather than pausing at ROUND_ENDED, which P9 uses once
                    // AWAITING_ROUND_DECISIONS reopens for a second round.
                    if (repeatedSetup != null) finishRepeatedRound();
                    else roundPhase = MatchPhase.FINISHED;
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
        if (repeatedSetup != null && roundPhase == MatchPhase.RUNNING) {
            while (roundPhase == MatchPhase.RUNNING) advanceOneTick();
        }
        if (repeatedSetup != null && roundPhase == MatchPhase.ROUND_ENDED) prepareNextRound();
        if (roundSetup != null && roundPhase == MatchPhase.CREATED && economy != null
                && economy.phase() == EconomyLedger.Phase.BUY) {
            phase = Phase.AWAITING_SUBMIT;
            pendingDecisionPoint = new BuyStart(context);
            return pendingDecisionPoint;
        }
        if (roundSetup != null && roundPhase == MatchPhase.CREATED) {
            roundPhase = MatchPhase.AWAITING_ROUND_DECISIONS;
            phase = Phase.AWAITING_SUBMIT;
            recommendations = roundSetup.tactics().recommend(roundSetup, state.rng());
            pendingDecisionPoint = new RoundStart(roundIndex);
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
        if (repeatedSetup != null) throw new IllegalStateException("Use contextual team submission for repeated rounds");
        submitRound(side, decision);
    }

    /** Commits a team's tactic input only for the exact current round context.
     * @param expected context obtained at the pending round barrier
     * @param team persistent submitting team
     * @param decision tactic choice or cached recommendation acceptance
     * @throws NullPointerException if any argument is null
     * @throws IllegalArgumentException if context is stale or team/choice is invalid
     * @throws IllegalStateException if no repeated-round barrier awaits this team
     */
    public void submit(RoundContext expected, TeamId team, Decision decision) {
        Objects.requireNonNull(expected, "expected");
        Objects.requireNonNull(team, "team");
        Objects.requireNonNull(decision, "decision");
        if (repeatedSetup == null) throw new IllegalStateException("Not a repeated-round engine");
        if (!expected.equals(context)) throw new IllegalArgumentException("Stale round context");
        submitRound(context.sides().sideOf(team), decision);
    }

    /** Shared validation/assembly keeps both modes on the same production round path. */
    private void submitRound(Side side, Decision decision) {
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
        if (economy != null) for (Player player : assembly.round().players())
            player.equip(economy.account(player.id()).loadout(), economyRules);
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

        if (repeatedSetup != null) {
            roundEventOffset = state.eventStream().events().size();
            state.eventStream().add(new RoundLifecycle(state.tickIndex(), context, RoundLifecycle.Kind.STARTED));
            for (TeamId team : List.of(repeatedSetup.teamA().id(), repeatedSetup.teamB().id()))
                matchJournal.add(new MatchAcceptedInput(context, team,
                        bufferedRoundDecisions.get(context.sides().sideOf(team))));
        }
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

    /** Settles only this round's public observation; never scans prior-round plants. */
    private void finishRepeatedRound() {
        if (economy != null) settleEconomy();
        var profile = roundSetup.tactics().profiles().get(Side.CT);
        if (profile != null) {
            var events = state.eventStream().events();
            for (int i = roundEventOffset; i < events.size(); i++) {
                if (events.get(i) instanceof BombPlanted planted) {
                    tendency = io.github.unofficialret3.cssim.engine.igl.SiteCommitmentTracker.observe(
                            tendency, planted.site(), profile.adaptability(), tendency.lastUpdatedRound() + 1);
                    break;
                }
            }
        }
        state.eventStream().add(new RoundLifecycle(state.tickIndex(), context, RoundLifecycle.Kind.COMPLETED));
        roundPhase = roundIndex + 1 == requestedRounds ? MatchPhase.FINISHED : MatchPhase.ROUND_ENDED;
    }

    /** Converts actual completed-round events/actors to complete typed economic facts. */
    private void settleEconomy() {
        var deaths = new ArrayList<RoundEconomyFacts.Death>();
        java.util.Optional<PlayerId> planter = java.util.Optional.empty();
        var events = state.eventStream().events();
        for(int i=roundEventOffset;i<events.size();i++) {
            var event = events.get(i);
            if(event instanceof Kill kill) deaths.add(new RoundEconomyFacts.Death(kill.victim(),
                    java.util.Optional.of(kill.killer()),RoundEconomyFacts.DeathKind.FIREARM,kill.weapon().id()));
            else if(event instanceof FireKill kill) deaths.add(new RoundEconomyFacts.Death(kill.victim(),
                    java.util.Optional.of(kill.thrower()),RoundEconomyFacts.DeathKind.FIRE,""));
            else if(event instanceof BombPlanted planted) {
                if(planter.isPresent()) throw new IllegalStateException("Multiple completed plants in one round");
                planter = java.util.Optional.of(planted.player());
            }
        }
        var survivors = activeAssembly.round().players().stream().filter(Player::alive).map(Player::id).toList();
        var facts = new RoundEconomyFacts(activeAssembly.round().outcome(),deaths,planter,activeSimulator.completedDefuser(),survivors);
        var next = economy.settle(context,facts);
        int previousEntries=economy.entries().size();
        economy=next;
        emitEconomySince(previousEntries);
    }

    /** Rebuilds round inputs without reusing actors, belief stores, drivers or simulators. */
    private void prepareNextRound() {
        roundIndex++;
        roundStartTick = state.tickIndex();
        var template = repeatedSetup.mapPool().get(repeatedMapIndex);
        var config = template.tactics();
        var nextTactics = new RoundTactics(config.plans(), config.profiles(),
                java.util.Optional.of(tendency), config.roles());
        roundSetup = new RoundSetup(template.map(), template.weapon(), template.players(),
                template.roleAssignments(), template.aiWeights(), template.gameplanZoneObjectives(), nextTactics);
        context = new RoundContext(repeatedMapIndex, roundIndex, roundStartTick,
                repeatedSetup.initialSides(repeatedMapIndex));
        if (economy != null) {
            Map<PlayerId,Loadout> carry = new LinkedHashMap<>();
            for (Player player : activeAssembly.round().players()) if (player.alive())
                carry.put(player.id(),player.loadout().orElseThrow());
            economy = economy.nextRound(context,EconomyLedger.Reset.NONE,carry);
        }
        activeAssembly = null;
        activeSimulator = null;
        activeDriver = null;
        recommendations = Map.of();
        selectedPlans.clear();
        roundPhase = MatchPhase.CREATED;
    }

    /** Returns the global origin of the current round's elapsed-time clock.
     * @return tick at round preparation, zero in historical single-round mode
     */
    public int roundStartTick() { return roundStartTick; }

    /** Returns the current repeated-round context for subsequent team submission.
     * @return immutable round identity and clock origin
     * @throws IllegalStateException if this is not a repeated-round engine
     */
    public RoundContext roundContext() {
        if (repeatedSetup == null) throw new IllegalStateException("Not a repeated-round engine");
        return context;
    }

    /** Returns canonical team-keyed accepted tactic inputs, not a full-match replay.
     * @return immutable accepted prefix in team A/B order for each round
     */
    public List<MatchAcceptedInput> matchJournal() { return List.copyOf(matchJournal); }

    /** Reports explicit safety termination rather than a fabricated round winner.
     * @return true only after a repeated-round safety abort
     */
    public boolean isAborted() { return aborted; }

    /** Returns fixed-side observed attack memory from completed diagnostic rounds.
     * @return current tendency, including the configured prior
     * @throws IllegalStateException if this is not a repeated-round engine
     */
    public io.github.unofficialret3.cssim.engine.igl.SiteCommitmentTendency observedTendency() {
        if (repeatedSetup == null) throw new IllegalStateException("Not a repeated-round engine");
        return tendency;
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
     * @throws IllegalStateException if this engine is not round-aware or uses contextual repeated-round inputs
     */
    public List<AcceptedInput> journal() {
        requireRoundAware();
        if (repeatedSetup != null) throw new IllegalStateException("Use matchJournal for contextual inputs");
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
