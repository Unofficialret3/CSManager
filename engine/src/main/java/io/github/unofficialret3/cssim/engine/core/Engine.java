package io.github.unofficialret3.cssim.engine.core;

import io.github.unofficialret3.cssim.engine.map.ZoneId;
import io.github.unofficialret3.cssim.engine.ai.TacticalAction;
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
    private Map<TeamId, BuyPlanner.Recommendation> buyRecommendations = Map.of();
    private RoundContext buyRecommendationsContext;
    private RoundContext context;
    private final List<MatchAcceptedInput> matchJournal = new ArrayList<>();
    private io.github.unofficialret3.cssim.engine.igl.SiteCommitmentTendency tendency;

    /** J-06 regulation/halftime/OT lifecycle (roadmap J3 &#167;8); false for every other
     * repeated-round mode, which keeps its existing fixed-side, count-driven completion. */
    private boolean regulationLifecycle;
    private MatchScore mapScore;
    private boolean overtimeStage;
    private int halfRoundsPlayed;
    private int halfIndex;
    private int otBlockIndex;
    private MatchScore otBlockScore;
    private TeamId mapWinner;
    private SideAssignment nextSides;
    private EconomyLedger.Reset nextReset = EconomyLedger.Reset.NONE;
    /** Side-conditioned opponent site-commitment memory, keyed by the persistent team
     * that was observed attacking — never by {@link Side}, which a halftime/OT swap
     * would otherwise blend across two different teams' habits. Regulation-lifecycle
     * only; other modes keep the single fixed-side {@link #tendency} field above. */
    private final Map<TeamId, io.github.unofficialret3.cssim.engine.igl.SiteCommitmentTendency> tendencyByTeam = new LinkedHashMap<>();

    /** J-07 series/veto lifecycle (roadmap J4 &#167;9); false for every other mode, which
     * plays exactly the one map given at construction. Play order is adopted as veto
     * resolution order: each pick, then the automatic REMAINING map, in the order they
     * resolve — a documented simulator convention, not a claimed tournament rule. */
    private boolean seriesLifecycle;
    private VetoRules vetoRules;
    private Map<TeamId, List<io.github.unofficialret3.cssim.engine.map.MapId>> mapPreferences = Map.of();
    private List<VetoAction> vetoScript;
    private List<io.github.unofficialret3.cssim.engine.map.MapId> vetoRemainingPool;
    private int vetoStepIndex;
    private io.github.unofficialret3.cssim.engine.map.MapId pendingSideChoiceMap;
    private TeamId pendingSideChoiceTeam;
    private final List<AcceptedVeto> vetoJournal = new ArrayList<>();
    private final List<AcceptedSideChoice> sideChoiceJournal = new ArrayList<>();
    private final List<io.github.unofficialret3.cssim.engine.map.MapId> seriesMapOrder = new ArrayList<>();
    private final Map<io.github.unofficialret3.cssim.engine.map.MapId, SideAssignment> seriesMapSides = new LinkedHashMap<>();
    private Map<io.github.unofficialret3.cssim.engine.map.MapId, Integer> poolIndexByMapId;
    private boolean seriesMapReady;
    private boolean pendingMapTransition;
    private int seriesMapIndex = -1;
    private MatchScore seriesScore;
    private final List<TeamId> seriesMapWinners = new ArrayList<>();
    private boolean seriesFinished;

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

    /** Package-private: a series-lifecycle engine (J-07) is round-aware from the start
     * (it needs a real driver ready once veto resolves and the first map's round
     * assembles) but has no single {@link RoundSetup} yet at construction — unlike
     * {@link #Engine(RoundSetup, long, BiFunction)}, which requires one immediately.
     * @param setup static match input; only its {@code mapId} is meaningful before the
     *              first series map is decided
     * @param seed the match seed
     * @param driverFactory produces each assembled round's driver, exactly like
     *                      {@link #Engine(RoundSetup, long, BiFunction)}'s own parameter
     */
    Engine(MatchSetup setup, long seed, BiFunction<StandardRound.Assembly, Engine, RoundDriver> driverFactory) {
        this.state = new MatchState(setup, seed);
        this.roundSetup = null;
        this.driverFactory = Objects.requireNonNull(driverFactory, "driverFactory");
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

    /** Creates a full regulation map: score-driven halftime, repeated overtime blocks and
     * side-conditioned opponent memory (J-06, roadmap J3 &#167;8), instead of a caller-supplied
     * round count. Completion is decided by score against {@code setup.format()}, not a
     * fixed count; a genuine draw is impossible under MR-style rules, but a pathological
     * non-terminating run still aborts explicitly at {@link MatchFormat#maxRoundsPerMap()}
     * rather than fabricate a winner. Series veto and multiple maps remain J-07.
     * @param setup persistent teams, one selected map template and lifecycle bounds
     * @param mapIndex selected map pool entry
     * @param rules validated economy/equipment rules and catalog
     * @param seed one seed for the whole map
     * @return engine awaiting MatchStart, then BuyStart and RoundStart for each round
     * @throws NullPointerException if setup or rules is null
     * @throws IndexOutOfBoundsException if mapIndex is outside the pool
     * @throws IllegalArgumentException if the template carries a static tendency, which
     *         regulation mode derives itself and would otherwise silently ignore
     */
    public static Engine regulationRounds(FullMatchSetup setup, int mapIndex, EconomyRules rules, long seed) {
        Objects.requireNonNull(setup, "setup");
        Objects.requireNonNull(rules, "rules");
        var template = setup.mapPool().get(mapIndex);
        if (template.tactics().tendency().isPresent())
            throw new IllegalArgumentException("Regulation lifecycle derives its own side-conditioned tendency");
        Engine engine = new Engine(template, seed);
        engine.repeatedSetup = setup;
        engine.repeatedMapIndex = mapIndex;
        engine.regulationLifecycle = true;
        engine.context = new RoundContext(mapIndex, 0, 0, setup.initialSides(mapIndex));
        engine.mapScore = MatchScore.initial(setup.teamA().id(), setup.teamB().id());
        for (TeamId team : List.of(setup.teamA().id(), setup.teamB().id()))
            engine.tendencyByTeam.put(team, io.github.unofficialret3.cssim.engine.igl.SiteCommitmentTendency.initial(Side.T, template.map().mapId()));
        engine.economyRules = rules;
        engine.economy = EconomyLedger.start(rules, setup.teamA(), setup.teamB(), engine.context);
        engine.emitEconomySince(0);
        return engine;
    }

    /** Creates a full series: veto, then each selected map's own score-driven regulation
     * lifecycle (J-07, roadmap J4 &#167;9), all owned by this one Engine/RNG/global clock —
     * no nested Engine construction. Every {@code setup.mapPool()} entry's tactics must
     * carry no static tendency, exactly like {@link #regulationRounds}: this mode derives
     * its own, freshly per map. Map play order is veto resolution order (each pick, then
     * the automatic {@link VetoAction#REMAINING} map) — a documented simulator
     * convention. {@code preferences} lists each team's static map ranking, most
     * preferred first; a team absent or with a partial ranking falls back to stable
     * {@link io.github.unofficialret3.cssim.engine.map.MapId} order for the unranked
     * remainder, used only by {@link VetoPlanner}'s recommendation, never to invent an
     * actual choice.
     * @param setup persistent teams, the full candidate map pool and lifecycle bounds
     * @param rules validated economy/equipment rules and catalog
     * @param veto validated veto pool size and BO1/BO3/BO5 scripts
     * @param preferences each team's declared static map preference, most preferred first
     * @param seed one seed for the entire series
     * @return engine awaiting MatchStart, then the veto script's decision points
     * @throws NullPointerException if any argument is null
     * @throws IllegalArgumentException if the pool is smaller than {@code veto.poolSize()},
     *         or any map template carries a static tendency
     */
    public static Engine series(FullMatchSetup setup, EconomyRules rules, VetoRules veto,
            Map<TeamId, List<io.github.unofficialret3.cssim.engine.map.MapId>> preferences, long seed) {
        Objects.requireNonNull(setup, "setup"); Objects.requireNonNull(rules, "rules");
        Objects.requireNonNull(veto, "veto"); Objects.requireNonNull(preferences, "preferences");
        if (setup.mapPool().size() < veto.poolSize()) throw new IllegalArgumentException("Map pool smaller than veto.poolSize()");
        for (var template : setup.mapPool()) if (template.tactics().tendency().isPresent())
            throw new IllegalArgumentException("Series lifecycle derives its own side-conditioned tendency per map");
        Engine engine = new Engine(new MatchSetup(setup.mapPool().get(0).map().mapId()), seed, (assembly, e) -> assembly.look());
        engine.repeatedSetup = setup;
        engine.seriesLifecycle = true;
        engine.economyRules = rules;
        engine.vetoRules = veto;
        engine.mapPreferences = Map.copyOf(preferences);
        engine.vetoScript = veto.script(setup.format().bestOf());
        engine.vetoRemainingPool = setup.mapPool().stream().limit(veto.poolSize()).map(r -> r.map().mapId()).toList();
        engine.poolIndexByMapId = new LinkedHashMap<>();
        for (int i = 0; i < setup.mapPool().size(); i++) engine.poolIndexByMapId.put(setup.mapPool().get(i).map().mapId(), i);
        engine.seriesScore = MatchScore.initial(setup.teamA().id(), setup.teamB().id());
        return engine;
    }

    /** Validates both teams' purchases before committing any engine state. Recorded as
     * an explicit override; use {@link #submitBuyDecisions} to also accept cached
     * recommendations and journal their origin.
     * @param expected exact pending round context
     * @param batches one ordered purchase list for each persistent team
     * @throws NullPointerException if an input is null
     * @throws IllegalStateException unless BuyStart is pending
     * @throws IllegalArgumentException if context or any purchase is invalid
     */
    public void submitPurchases(RoundContext expected, Map<TeamId, List<Purchase>> batches) {
        Objects.requireNonNull(batches, "batches");
        var origins = new LinkedHashMap<TeamId, AcceptedPurchases.Origin>();
        batches.keySet().forEach(team -> origins.put(team, AcceptedPurchases.Origin.OVERRIDE));
        commitPurchases(expected, batches, origins);
    }

    /** Reexecutes resolved purchases while retaining their recorded reporting provenance.
     * No recommendation is recomputed; provenance never changes purchase legality.
     * @param expected exact current buy context, reconstructed by the replay consumer
     * @param batches resolved ordered purchases for both teams
     * @param origins recorded origin for exactly the same team keys
     * @throws NullPointerException if an input, team or origin is null
     * @throws IllegalArgumentException if keys, context or purchases are invalid
     * @throws IllegalStateException unless BuyStart is pending
     */
    public void submitRecordedPurchases(RoundContext expected, Map<TeamId, List<Purchase>> batches,
            Map<TeamId, AcceptedPurchases.Origin> origins) {
        Objects.requireNonNull(batches, "batches");
        var copiedOrigins = Map.copyOf(origins);
        if (!copiedOrigins.keySet().equals(batches.keySet()))
            throw new IllegalArgumentException("Recorded purchase origins must match batch teams");
        commitPurchases(expected, batches, copiedOrigins);
    }

    /** Resolves each team's {@link BuyDecision} — accepting the cached recommendation or
     * an explicit override — into a concrete batch, then commits both atomically. The
     * committed journal ({@link #purchaseJournal()}) always records the resolved
     * purchases themselves, so replay never depends on recomputing a recommendation from
     * a later planner implementation.
     * @param expected exact pending round context
     * @param policy versioned buy policy used to resolve any {@link AcceptBuyRecommendation}
     * @param decisions one decision for each persistent team
     * @throws NullPointerException if an input is null
     * @throws IllegalStateException unless BuyStart is pending
     * @throws IllegalArgumentException if context or any resolved purchase is invalid
     */
    public void submitBuyDecisions(RoundContext expected, BuyPolicy policy,
            Map<TeamId, BuyDecision> decisions) {
        Objects.requireNonNull(expected, "expected"); Objects.requireNonNull(policy, "policy");
        Objects.requireNonNull(decisions, "decisions");
        var recommendations = buyRecommendations(policy);
        var batches = new LinkedHashMap<TeamId, List<Purchase>>();
        var origins = new LinkedHashMap<TeamId, AcceptedPurchases.Origin>();
        decisions.forEach((team, decision) -> {
            Objects.requireNonNull(team); Objects.requireNonNull(decision);
            switch (decision) {
                case AcceptBuyRecommendation ignored -> {
                    var recommendation = recommendations.get(team);
                    if (recommendation == null) throw new IllegalArgumentException("No recommendation for team: " + team);
                    batches.put(team, recommendation.purchases());
                    origins.put(team, AcceptedPurchases.Origin.RECOMMENDED);
                }
                case ExplicitPurchases explicit -> {
                    batches.put(team, explicit.purchases());
                    origins.put(team, AcceptedPurchases.Origin.OVERRIDE);
                }
            }
        });
        commitPurchases(expected, batches, origins);
    }

    /** Returns this team-pair's cached buy-planner recommendations for the current buy
     * barrier, computing and caching them at most once per barrier (roadmap J-05, no
     * RNG consumption) — identical for every caller, like {@link #recommendations()} for
     * tactics.
     * @param policy versioned buy policy
     * @return immutable recommendations for both persistent teams
     * @throws NullPointerException if policy is null
     * @throws IllegalStateException unless BuyStart is pending
     */
    public Map<TeamId, BuyPlanner.Recommendation> buyRecommendations(BuyPolicy policy) {
        Objects.requireNonNull(policy, "policy");
        if(economy == null || phase != Phase.AWAITING_SUBMIT || !(pendingDecisionPoint instanceof BuyStart))
            throw new IllegalStateException("No pending buy barrier");
        if (!context.equals(buyRecommendationsContext)) {
            var result = new LinkedHashMap<TeamId, BuyPlanner.Recommendation>();
            for (TeamId team : List.of(repeatedSetup.teamA().id(), repeatedSetup.teamB().id())) {
                Side side = context.sides().sideOf(team);
                var profile = roundSetup.tactics().profiles().getOrDefault(side,
                        io.github.unofficialret3.cssim.engine.igl.IglProfile.NEUTRAL);
                result.put(team, BuyPlanner.plan(policy, economyRules, economy, team, roundSetup.roleAssignments(), profile));
            }
            buyRecommendations = Map.copyOf(result);
            buyRecommendationsContext = context;
        }
        return buyRecommendations;
    }

    /** Returns whether every veto step, including every side choice, has committed.
     * False for a non-series engine (there is nothing to resolve). */
    private boolean vetoResolved() {
        return !seriesLifecycle || (vetoStepIndex >= vetoScript.size() && pendingSideChoiceMap == null);
    }

    /** Computes (and, for the automatic {@link VetoAction#REMAINING} step, resolves) the
     * next veto decision point. Resolving REMAINING has no external actor to ask, so it
     * commits as a side effect of advancing, exactly like {@link #prepareNextRound()}
     * already does for other automatic transitions. */
    private DecisionPoint nextVetoDecisionPoint() {
        if (pendingSideChoiceMap != null) return new SideChoiceStart(pendingSideChoiceMap, pendingSideChoiceTeam);
        VetoAction action = vetoScript.get(vetoStepIndex);
        if (action == VetoAction.REMAINING) {
            var map = vetoRemainingPool.get(0);
            seriesMapOrder.add(map);
            pendingSideChoiceMap = map;
            pendingSideChoiceTeam = vetoRules.remainingMapSideChooser() == VetoRules.Actor.A ? repeatedSetup.teamA().id() : repeatedSetup.teamB().id();
            return new SideChoiceStart(pendingSideChoiceMap, pendingSideChoiceTeam);
        }
        TeamId actingTeam = (action == VetoAction.A_BAN || action == VetoAction.A_PICK) ? repeatedSetup.teamA().id() : repeatedSetup.teamB().id();
        return new MapVetoStart(vetoStepIndex, actingTeam, action, vetoRemainingPool);
    }

    /** Returns the deterministic baseline recommendation for the pending veto step.
     * Computed fresh each call — a pure function of already-committed pool/preference
     * state, so unlike {@link #buyRecommendations}, caching is a pure efficiency
     * nicety this slice skips, not a correctness requirement.
     * @param team the acting team, for a clearer error on a mismatched caller
     * @return the recommended map
     * @throws IllegalStateException if no {@link MapVetoStart} is pending for {@code team}
     */
    public VetoPlanner.Recommendation vetoRecommendation(TeamId team) {
        if (!(pendingDecisionPoint instanceof MapVetoStart step) || phase != Phase.AWAITING_SUBMIT || !step.actingTeam().equals(team))
            throw new IllegalStateException("No pending veto barrier for team: " + team);
        return VetoPlanner.recommend(step.action(), step.remainingPool(), mapPreferences.getOrDefault(team, List.of()));
    }

    /** Resolves and commits the pending {@link MapVetoStart} — a ban removes the map
     * from the pool; a pick also schedules the non-picker's {@link SideChoiceStart}.
     * @param decision accept the cached recommendation or name an explicit map
     * @throws NullPointerException if decision is null
     * @throws IllegalStateException if no {@link MapVetoStart} is pending
     * @throws IllegalArgumentException if the chosen map is not in the remaining pool
     */
    public void submitVetoChoice(VetoDecision decision) {
        Objects.requireNonNull(decision, "decision");
        if (!(pendingDecisionPoint instanceof MapVetoStart step) || phase != Phase.AWAITING_SUBMIT)
            throw new IllegalStateException("No pending MapVetoStart");
        var map = switch (decision) {
            case AcceptVetoRecommendation ignored -> vetoRecommendation(step.actingTeam()).map();
            case ExplicitMapChoice explicit -> explicit.map();
        };
        var origin = decision instanceof AcceptVetoRecommendation ? AcceptedPurchases.Origin.RECOMMENDED : AcceptedPurchases.Origin.OVERRIDE;
        commitVeto(step, map, origin);
    }

    /** Reexecutes a recorded veto without replacing its reporting provenance.
     * @param entry resolved step, actor, action, map and recorded origin
     * @throws NullPointerException if entry is null
     * @throws IllegalArgumentException if the step/actor/action or map is invalid
     * @throws IllegalStateException unless MapVetoStart is pending
     */
    public void submitRecordedVeto(AcceptedVeto entry) {
        Objects.requireNonNull(entry, "entry");
        if (!(pendingDecisionPoint instanceof MapVetoStart step) || phase != Phase.AWAITING_SUBMIT)
            throw new IllegalStateException("No pending MapVetoStart");
        if (entry.stepIndex() != step.stepIndex() || !entry.team().equals(step.actingTeam()) || entry.action() != step.action())
            throw new IllegalArgumentException("Recorded veto does not match pending step");
        commitVeto(step, entry.map(), entry.origin());
    }

    /** Both live and replay paths validate eligibility before any journal/pool mutation. */
    private void commitVeto(MapVetoStart step, io.github.unofficialret3.cssim.engine.map.MapId map, AcceptedPurchases.Origin origin) {
        if (!step.remainingPool().contains(map)) throw new IllegalArgumentException("Map not in remaining pool: " + map);
        vetoJournal.add(new AcceptedVeto(step.stepIndex(), step.actingTeam(), step.action(), map, origin));
        vetoRemainingPool = vetoRemainingPool.stream().filter(m -> !m.equals(map)).toList();
        if (step.action() == VetoAction.A_PICK || step.action() == VetoAction.B_PICK) {
            seriesMapOrder.add(map);
            pendingSideChoiceMap = map;
            pendingSideChoiceTeam = step.actingTeam().equals(repeatedSetup.teamA().id()) ? repeatedSetup.teamB().id() : repeatedSetup.teamA().id();
        }
        vetoStepIndex++;
        phase = Phase.RESOLVED;
    }

    /** Resolves and commits the pending {@link SideChoiceStart}.
     * @param team the choosing team, validated against the pending barrier
     * @param side the chosen starting side for {@code team} on that map
     * @throws NullPointerException if either argument is null
     * @throws IllegalStateException if no {@link SideChoiceStart} is pending
     * @throws IllegalArgumentException if team does not match the pending barrier
     */
    public void submitSideChoice(TeamId team, Side side) {
        Objects.requireNonNull(team, "team"); Objects.requireNonNull(side, "side");
        if (!(pendingDecisionPoint instanceof SideChoiceStart step) || phase != Phase.AWAITING_SUBMIT)
            throw new IllegalStateException("No pending SideChoiceStart");
        if (!team.equals(step.choosingTeam())) throw new IllegalArgumentException("Wrong choosing team");
        TeamId other = team.equals(repeatedSetup.teamA().id()) ? repeatedSetup.teamB().id() : repeatedSetup.teamA().id();
        seriesMapSides.put(step.map(), side == Side.T ? new SideAssignment(team, other) : new SideAssignment(other, team));
        sideChoiceJournal.add(new AcceptedSideChoice(step.map(), team, side));
        pendingSideChoiceMap = null; pendingSideChoiceTeam = null;
        // A picked map is already removed from the pool. Its side choice must not
        // consume the following REMAINING step (the BO5 fourth-pick boundary).
        if (vetoScript.get(vetoStepIndex) == VetoAction.REMAINING
                && vetoRemainingPool.contains(step.map())) vetoStepIndex++;
        phase = Phase.RESOLVED;
        // Eager, not lazy: if this was the last resolving step, initialize map zero right
        // now rather than waiting for the next advanceToNextDecisionPoint() call, so no
        // accessor (isFinished(), mapWinner(), regulationLifecycle-gated ones, ...) is
        // ever asked to answer during the otherwise-observable gap between "veto done"
        // and "first map exists". advanceToNextDecisionPoint()'s own check stays as a
        // harmless, idempotent fallback.
        if (seriesLifecycle && !seriesMapReady && vetoResolved()) {
            startFirstSeriesMap();
            seriesMapReady = true;
        }
    }

    /** Initializes map zero of the series once veto has fully resolved — the series
     * analogue of what {@link #regulationRounds} does at construction, deferred here
     * because the first map isn't known until veto decides it. */
    private void startFirstSeriesMap() {
        seriesMapIndex = 0;
        var mapId = seriesMapOrder.get(0);
        repeatedMapIndex = poolIndexByMapId.get(mapId);
        var template = repeatedSetup.mapPool().get(repeatedMapIndex);
        var sides = seriesMapSides.get(mapId);
        resetPerMapState(template, sides);
        context = new RoundContext(repeatedMapIndex, 0, state.tickIndex(), sides);
        roundSetup = new RoundSetup(template.map(), template.weapon(), currentSidePlayers(template, sides),
                template.roleAssignments(), template.aiWeights(), template.gameplanZoneObjectives(),
                new RoundTactics(template.tactics().plans(), template.tactics().profiles(),
                        java.util.Optional.of(tendencyByTeam.get(sides.terrorists())), template.tactics().roles()), template.mapKnowledge());
        economy = EconomyLedger.start(economyRules, repeatedSetup.teamA(), repeatedSetup.teamB(), context);
        emitEconomySince(0);
        regulationLifecycle = true;
        roundPhase = MatchPhase.CREATED;
    }

    /** Resets the regulation-lifecycle state a new map always starts fresh (roadmap J3
     * &#167;8's reset matrix: "New map memory; no cross-map zone reuse"). */
    private void resetPerMapState(RoundSetup template, SideAssignment sides) {
        mapScore = MatchScore.initial(repeatedSetup.teamA().id(), repeatedSetup.teamB().id());
        overtimeStage = false; halfIndex = 0; halfRoundsPlayed = 0; otBlockIndex = 0; otBlockScore = null; mapWinner = null;
        tendencyByTeam.clear();
        for (TeamId team : List.of(repeatedSetup.teamA().id(), repeatedSetup.teamB().id()))
            tendencyByTeam.put(team, io.github.unofficialret3.cssim.engine.igl.SiteCommitmentTendency.initial(Side.T, template.map().mapId()));
    }

    /** Advances the series past a concluded map: scores it, then either finishes the
     * series or schedules the next map, consumed once by {@link #prepareNextRound()}. */
    private void advanceSeriesAfterMap(TeamId winner) {
        seriesScore = seriesScore.increment(winner);
        seriesMapWinners.add(winner);
        if (seriesScore.wins(winner) >= repeatedSetup.format().mapsToWin() || seriesMapIndex + 1 >= seriesMapOrder.size()) {
            seriesFinished = true;
            roundPhase = MatchPhase.FINISHED;
        } else {
            pendingMapTransition = true;
            roundPhase = MatchPhase.ROUND_ENDED;
        }
    }

    /** Rebuilds engine state for the series' next map, mirroring what {@link
     * #prepareNextRound()} does within one map but resetting every per-map lifecycle
     * field instead of carrying it forward. */
    private void prepareNextMap() {
        pendingMapTransition = false;
        seriesMapIndex++;
        var mapId = seriesMapOrder.get(seriesMapIndex);
        repeatedMapIndex = poolIndexByMapId.get(mapId);
        var template = repeatedSetup.mapPool().get(repeatedMapIndex);
        var sides = seriesMapSides.get(mapId);
        resetPerMapState(template, sides);
        roundIndex = 0;
        roundStartTick = state.tickIndex();
        var players = currentSidePlayers(template, sides);
        var config = template.tactics();
        var nextTactics = new RoundTactics(config.plans(), config.profiles(),
                java.util.Optional.of(tendencyByTeam.get(sides.terrorists())), config.roles());
        roundSetup = new RoundSetup(template.map(), template.weapon(), players,
                template.roleAssignments(), template.aiWeights(), template.gameplanZoneObjectives(), nextTactics, template.mapKnowledge());
        context = new RoundContext(repeatedMapIndex, roundIndex, roundStartTick, sides);
        int previousEntries = economy.entries().size();
        economy = economy.nextRound(context, EconomyLedger.Reset.MAP_START, Map.of());
        emitEconomySince(previousEntries);
        activeAssembly = null; activeSimulator = null; activeDriver = null;
        recommendations = Map.of(); selectedPlans.clear();
        roundPhase = MatchPhase.CREATED;
    }

    /** Returns committed veto ban/pick inputs in script order.
     * @return immutable accepted veto prefix
     * @throws IllegalStateException if this is not a series-lifecycle engine
     */
    public List<AcceptedVeto> vetoJournal() {
        if (!seriesLifecycle) throw new IllegalStateException("Not a series-lifecycle engine");
        return List.copyOf(vetoJournal);
    }
    /** Returns committed starting-side choices, in commit order.
     * @return immutable accepted side-choice prefix
     * @throws IllegalStateException if this is not a series-lifecycle engine
     */
    public List<AcceptedSideChoice> sideChoiceJournal() {
        if (!seriesLifecycle) throw new IllegalStateException("Not a series-lifecycle engine");
        return List.copyOf(sideChoiceJournal);
    }
    /** Returns the resolved map play order, growing as veto resolves; complete once
     * {@link #isVetoResolved()} is {@code true}.
     * @return immutable ordered maps, pick order then the automatic remaining map
     * @throws IllegalStateException if this is not a series-lifecycle engine
     */
    public List<io.github.unofficialret3.cssim.engine.map.MapId> seriesMapOrder() {
        if (!seriesLifecycle) throw new IllegalStateException("Not a series-lifecycle engine");
        return List.copyOf(seriesMapOrder);
    }
    /** Returns whether the veto script, including every side choice, has fully resolved.
     * @return {@code true} once every map and starting side is decided
     * @throws IllegalStateException if this is not a series-lifecycle engine
     */
    public boolean isVetoResolved() {
        if (!seriesLifecycle) throw new IllegalStateException("Not a series-lifecycle engine");
        return vetoResolved();
    }
    /** Returns the cumulative series map-win score, keyed by persistent team.
     * @return current score
     * @throws IllegalStateException if this is not a series-lifecycle engine
     */
    public MatchScore seriesScore() {
        if (!seriesLifecycle) throw new IllegalStateException("Not a series-lifecycle engine");
        return seriesScore;
    }
    /** Returns the decided series winner, once enough maps have been won.
     * @return the winning persistent team, or empty while the series is still in progress
     * @throws IllegalStateException if this is not a series-lifecycle engine
     */
    public java.util.Optional<TeamId> seriesWinner() {
        if (!seriesLifecycle) throw new IllegalStateException("Not a series-lifecycle engine");
        return seriesFinished && !aborted ? seriesScore.wins(repeatedSetup.teamA().id()) >= repeatedSetup.format().mapsToWin()
                ? java.util.Optional.of(repeatedSetup.teamA().id()) : java.util.Optional.of(repeatedSetup.teamB().id())
                : java.util.Optional.empty();
    }
    /** Returns each concluded map's winner, in play order.
     * @return immutable per-map winners so far
     * @throws IllegalStateException if this is not a series-lifecycle engine
     */
    public List<TeamId> seriesMapWinners() {
        if (!seriesLifecycle) throw new IllegalStateException("Not a series-lifecycle engine");
        return List.copyOf(seriesMapWinners);
    }

    /** Shared validated commit for {@link #submitPurchases} and {@link #submitBuyDecisions}. */
    private void commitPurchases(RoundContext expected, Map<TeamId, List<Purchase>> batches, Map<TeamId, AcceptedPurchases.Origin> origins) {
        if(economy == null || phase != Phase.AWAITING_SUBMIT || !(pendingDecisionPoint instanceof BuyStart))
            throw new IllegalStateException("No pending buy barrier");
        // Copy authored inputs once; both validation and journaling use these snapshots.
        var copied = new LinkedHashMap<TeamId,List<Purchase>>();
        batches.forEach((team, purchases) -> copied.put(Objects.requireNonNull(team), List.copyOf(purchases)));
        var next = economy.buy(expected, copied);
        int previousEntries = economy.entries().size();
        for(var team : List.of(repeatedSetup.teamA().id(), repeatedSetup.teamB().id()))
            purchaseJournal.add(new AcceptedPurchases(context, team, copied.get(team), origins.get(team)));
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
                    StandardRound.Assembly ended = activeAssembly;
                    // P2 handles exactly one round; this collapses straight to FINISHED
                    // rather than pausing at ROUND_ENDED, which P9 uses once
                    // AWAITING_ROUND_DECISIONS reopens for a second round.
                    if (repeatedSetup != null) finishRepeatedRound();
                    else roundPhase = MatchPhase.FINISHED;
                    releaseRoundCaches(ended);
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

    /** Drops an ended round's static-geometry memo caches (facing candidates and distance
     * fields, spatial zone indexes, route risk fields). Private: called only right after
     * this engine observes the round end, when that round's drivers will never tick again.
     * Memory only — the caches are pure functions of immutable map/atlas data and every
     * decision, diagnostic and RNG draw is unaffected; it matters because the final
     * round stays reachable from this engine for as long as the finished match is kept. */
    private static void releaseRoundCaches(StandardRound.Assembly ended) {
        ended.look().releaseRoundCaches();
        ended.tactical().releaseRoundCaches();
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
        if (seriesLifecycle && !seriesMapReady) {
            if (!vetoResolved()) {
                phase = Phase.AWAITING_SUBMIT;
                pendingDecisionPoint = nextVetoDecisionPoint();
                return pendingDecisionPoint;
            }
            startFirstSeriesMap();
            seriesMapReady = true;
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
        RoundSetup committedSetup = withCommittedGameplanChoices();
        StandardRound.Assembly assembly = StandardRound.assemble(committedSetup, this);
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
            phases = new GameplanPhaseExecutor(driver, assembly.tactical(), selectedPlans, ordered, igls, assembly.map(), assembly.round().players(), roundSetup.tactics().roles(), roundSetup.tactics().profiles());
            driver = phases;
        }
        RoundSimulator simulator = new RoundSimulator(this, assembly.round(), assembly.map(),
                List.of(new io.github.unofficialret3.cssim.engine.map.StaticSightBlocker(assembly.map())),
                assembly.weapon(), driver, committedSetup.mapKnowledge());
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
                roles, roundSetup.aiWeights(), merged, roundSetup.tactics(), roundSetup.mapKnowledge());
    }

    /** Settles only this round's public observation; never scans prior-round plants. */
    private void finishRepeatedRound() {
        if (economy != null) settleEconomy();
        if (regulationLifecycle) {
            updateTendencyByTeam();
            state.eventStream().add(new RoundLifecycle(state.tickIndex(), context, RoundLifecycle.Kind.COMPLETED));
            advanceRegulationLifecycle();
            return;
        }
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

    /** Attributes any plant observed this round to whichever persistent team was
     * currently T, so a later side swap never blends two teams' habits together. */
    private void updateTendencyByTeam() {
        var profile = roundSetup.tactics().profiles().get(Side.CT);
        if (profile == null) return;
        var events = state.eventStream().events();
        for (int i = roundEventOffset; i < events.size(); i++) {
            if (events.get(i) instanceof BombPlanted planted) {
                // Engine's own roundIndex is global and strictly increasing across halftime/OT,
                // so it always strictly exceeds this team's own last update, whichever earlier
                // round that was (SiteCommitmentTracker.observe requires exactly that).
                TeamId attacker = context.sides().terrorists();
                var current = tendencyByTeam.get(attacker);
                tendencyByTeam.put(attacker, io.github.unofficialret3.cssim.engine.igl.SiteCommitmentTracker.observe(
                        current, planted.site(), profile.adaptability(), roundIndex));
                break;
            }
        }
    }

    /** Advances the regulation/halftime/overtime state machine (J-06, roadmap J3 &#167;8)
     * after a round has settled: updates the cumulative map score, decides whether the
     * map is over, and otherwise schedules the next round's side assignment and economy
     * reset — consumed once by {@link #prepareNextRound()}. */
    private void advanceRegulationLifecycle() {
        TeamId winner = context.sides().teamOn(activeAssembly.round().outcome().winner());
        mapScore = mapScore.increment(winner);
        nextSides = context.sides();
        nextReset = EconomyLedger.Reset.NONE;
        var format = repeatedSetup.format();
        halfRoundsPlayed++;
        if (!overtimeStage) {
            if (mapScore.wins(winner) >= format.regulationWinTarget()) { concludeMap(winner); return; }
            if (halfRoundsPlayed == format.regulationRoundsPerHalf()) {
                if (halfIndex == 0) {
                    nextSides = context.sides().swapped(); nextReset = EconomyLedger.Reset.HALFTIME;
                    halfIndex = 1; halfRoundsPlayed = 0;
                } else {
                    overtimeStage = true; otBlockIndex = 0; otBlockScore = mapScore.zeroed();
                    halfIndex = 0; halfRoundsPlayed = 0;
                    nextReset = EconomyLedger.Reset.OVERTIME; // overtimeFirstSide: RETAIN_REGULATION_SECOND_HALF, no swap
                }
            }
        } else {
            otBlockScore = otBlockScore.increment(winner);
            if (otBlockScore.wins(winner) >= format.overtimeWinTarget()) { concludeMap(winner); return; }
            if (halfRoundsPlayed == format.overtimeRoundsPerHalf()) {
                if (halfIndex == 0) {
                    nextSides = context.sides().swapped(); nextReset = EconomyLedger.Reset.OVERTIME;
                    halfIndex = 1; halfRoundsPlayed = 0;
                } else {
                    otBlockIndex++; otBlockScore = otBlockScore.zeroed();
                    halfIndex = 0; halfRoundsPlayed = 0;
                    nextReset = EconomyLedger.Reset.OVERTIME; // nextOvertimeFirstSide: RETAIN_PREVIOUS_BLOCK_SECOND_HALF, no swap
                }
            }
        }
        if (roundIndex + 1 >= format.maxRoundsPerMap()) {
            aborted = true;
            state.eventStream().add(new RoundLifecycle(state.tickIndex(), context, RoundLifecycle.Kind.ABORTED));
            roundPhase = MatchPhase.FINISHED;
            return;
        }
        roundPhase = MatchPhase.ROUND_ENDED;
    }

    /** Terminal regulation/overtime outcome: the map is decided, never a fabricated draw. */
    private void concludeMap(TeamId winner) {
        mapWinner = winner;
        if (seriesLifecycle) advanceSeriesAfterMap(winner);
        else roundPhase = MatchPhase.FINISHED;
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
        if (pendingMapTransition) { prepareNextMap(); return; }
        roundIndex++;
        roundStartTick = state.tickIndex();
        var template = repeatedSetup.mapPool().get(repeatedMapIndex);
        var config = template.tactics();
        SideAssignment sides;
        EconomyLedger.Reset reset;
        List<RoundSetup.PlayerSetup> players;
        RoundTactics nextTactics;
        if (regulationLifecycle) {
            sides = nextSides;
            reset = nextReset;
            players = currentSidePlayers(template, sides);
            var currentTTendency = tendencyByTeam.get(sides.terrorists());
            nextTactics = new RoundTactics(config.plans(), config.profiles(), java.util.Optional.of(currentTTendency), config.roles());
        } else {
            sides = repeatedSetup.initialSides(repeatedMapIndex);
            reset = EconomyLedger.Reset.NONE;
            players = template.players();
            nextTactics = new RoundTactics(config.plans(), config.profiles(), java.util.Optional.of(tendency), config.roles());
        }
        roundSetup = new RoundSetup(template.map(), template.weapon(), players,
                template.roleAssignments(), template.aiWeights(), template.gameplanZoneObjectives(), nextTactics, template.mapKnowledge());
        context = new RoundContext(repeatedMapIndex, roundIndex, roundStartTick, sides);
        if (economy != null) {
            int previousEntries = economy.entries().size();
            if (reset == EconomyLedger.Reset.NONE) {
                Map<PlayerId,Loadout> carry = new LinkedHashMap<>();
                for (Player player : activeAssembly.round().players()) if (player.alive())
                    carry.put(player.id(),player.loadout().orElseThrow());
                economy = economy.nextRound(context,EconomyLedger.Reset.NONE,carry);
            } else {
                economy = economy.nextRound(context, reset, Map.of());
            }
            emitEconomySince(previousEntries); // no-op for NONE, which adds no ledger entries
        }
        activeAssembly = null;
        activeSimulator = null;
        activeDriver = null;
        recommendations = Map.of();
        selectedPlans.clear();
        roundPhase = MatchPhase.CREATED;
    }

    /** Recomputes this round's ten players so each side gets the physically correct
     * spawn slot and side flag for whichever persistent team currently holds it, while
     * each player's own identity, attributes, disposition and IGL designation stay with
     * their team (roadmap J3 &#167;8: "roster identity ... stay with the team, never with T
     * or CT"). Team-internal roster order is preserved; only which team occupies the
     * template's original T/CT spawn slots can change. A no-op when {@code sides} equals
     * the template's own original assignment (round one never differs from today's
     * fixed-side behavior). */
    private List<RoundSetup.PlayerSetup> currentSidePlayers(RoundSetup template, SideAssignment sides) {
        var byId = new LinkedHashMap<PlayerId, RoundSetup.PlayerSetup>();
        for (var p : template.players()) byId.put(p.id(), p);
        List<RoundSetup.PlayerSetup> tSlots = template.players().stream().filter(p -> p.side() == Side.T).toList();
        List<RoundSetup.PlayerSetup> ctSlots = template.players().stream().filter(p -> p.side() == Side.CT).toList();
        List<PlayerId> tTeamOrder = sides.terrorists().equals(repeatedSetup.teamA().id()) ? repeatedSetup.teamA().players() : repeatedSetup.teamB().players();
        List<PlayerId> ctTeamOrder = sides.counterTerrorists().equals(repeatedSetup.teamA().id()) ? repeatedSetup.teamA().players() : repeatedSetup.teamB().players();
        var result = new ArrayList<RoundSetup.PlayerSetup>();
        for (int i = 0; i < 5; i++) {
            var identity = byId.get(tTeamOrder.get(i));
            result.add(new RoundSetup.PlayerSetup(identity.id(), Side.T, tSlots.get(i).spawn(),
                    identity.attributes(), identity.disposition(), identity.isDesignatedIgl()));
        }
        for (int i = 0; i < 5; i++) {
            var identity = byId.get(ctTeamOrder.get(i));
            result.add(new RoundSetup.PlayerSetup(identity.id(), Side.CT, ctSlots.get(i).spawn(),
                    identity.attributes(), identity.disposition(), identity.isDesignatedIgl()));
        }
        return result;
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
        if (regulationLifecycle) throw new IllegalStateException("Regulation lifecycle tracks tendency per team — use observedTendencies()");
        return tendency;
    }

    /** Returns side-conditioned observed attack memory, one entry per persistent team,
     * from completed regulation-lifecycle rounds (J-06). A team's entry describes only
     * the rounds it actually played as T; a side swap starts fresh evidence for the team
     * now attacking, never converting the other team's prior habits into this team's.
     * @return current per-team tendencies, including each team's configured prior
     * @throws IllegalStateException if this is not a regulation-lifecycle engine
     */
    public Map<TeamId, io.github.unofficialret3.cssim.engine.igl.SiteCommitmentTendency> observedTendencies() {
        if (!regulationLifecycle) throw new IllegalStateException("Not a regulation-lifecycle engine");
        return Map.copyOf(tendencyByTeam);
    }

    /** Returns the cumulative map round score, keyed by persistent team (J-06).
     * @return current score, including overtime rounds
     * @throws IllegalStateException if this is not a regulation-lifecycle engine
     */
    public MatchScore mapScore() {
        if (!regulationLifecycle) throw new IllegalStateException("Not a regulation-lifecycle engine");
        return mapScore;
    }

    /** Captures public round importance using current sides and the active score stage.
     * The returned value is immutable and consumes no RNG. Fixed-count diagnostics
     * retain neutral match importance; tactical living-count pressure still applies.
     * @return pre-round context for assembly, or neutral outside regulation lifecycle
     */
    public RoundPressureContext roundPressureContext() {
        if (!regulationLifecycle) return RoundPressureContext.NEUTRAL;
        var stage = overtimeStage ? otBlockScore : mapScore;
        var sides = context.sides();
        int target = overtimeStage ? repeatedSetup.format().overtimeWinTarget()
                : repeatedSetup.format().regulationWinTarget();
        return new RoundPressureContext(mapScore.wins(sides.terrorists()), mapScore.wins(sides.counterTerrorists()),
                stage.wins(sides.terrorists()), stage.wins(sides.counterTerrorists()), target, overtimeStage);
    }

    /** Returns the decided map winner, once regulation/overtime has concluded it.
     * @return the winning persistent team, or empty while the map is still in progress
     * @throws IllegalStateException if this is not a regulation-lifecycle engine
     */
    public java.util.Optional<TeamId> mapWinner() {
        if (!regulationLifecycle) throw new IllegalStateException("Not a regulation-lifecycle engine");
        return java.util.Optional.ofNullable(mapWinner);
    }

    /** Returns whether the map is currently in an overtime block.
     * @return {@code true} once regulation ended 12-12-style tied and overtime began
     * @throws IllegalStateException if this is not a regulation-lifecycle engine
     */
    public boolean isOvertime() {
        if (!regulationLifecycle) throw new IllegalStateException("Not a regulation-lifecycle engine");
        return overtimeStage;
    }

    /** Returns the current overtime block index, for reporting only.
     * @return zero-based block index; zero before overtime begins
     * @throws IllegalStateException if this is not a regulation-lifecycle engine
     */
    public int overtimeBlockIndex() {
        if (!regulationLifecycle) throw new IllegalStateException("Not a regulation-lifecycle engine");
        return otBlockIndex;
    }

    /** Returns cached suggestions without RNG consumption or mutable world state.
     * @return immutable side-local suggestions generated at RoundStart
     */
    public Map<Side, Recommendation> recommendations() { return recommendations; }

    /**
     * Returns whether the decision-point protocol has nothing left queued. For a legacy
     * (non-round-aware) engine this becomes {@code true} once {@link MatchStart} is
     * resolved; for a round-aware engine it becomes {@code true} once the round has run
     * to completion (see {@link MatchPhase#FINISHED}). A series-lifecycle engine is
     * never finished while veto is still resolving or its first map hasn't been
     * initialized yet — both leave {@code roundSetup} {@code null}, the same signal a
     * legacy engine uses for "resolved", so that ambiguity is resolved explicitly here
     * rather than reporting a false "finished" the instant the last veto submission
     * commits, one {@link #advanceToNextDecisionPoint()} call before the first map
     * actually exists.
     *
     * @return {@code true} if there is no further decision point to advance to
     */
    public boolean isFinished() {
        if (seriesLifecycle && !seriesMapReady) {
            return false;
        }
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
     * Returns an immutable, bounded diagnostic snapshot of every current round player's
     * spatial state (roadmap 2.1 §A) — destination, route preview, facing and attention,
     * plus the committed tactical action. Computed fresh on demand from already-decided
     * state: consumes no RNG, mutates nothing, and never influences movement, perception
     * or combat. Since roadmap 2.1-C the snapshot also carries each player's latest
     * cached spatial destination review ({@link SpatialSnapshot#candidates()} and
     * {@link SpatialSnapshot#review()}), read from the tactical driver's retained
     * decision rather than rescored; since 2.1-D also its latest cached route-policy
     * plan ({@link SpatialSnapshot#routePlan()}); since 2.1-E also its latest stored
     * attention decision ({@link SpatialSnapshot#attention()}).
     *
     * @return one snapshot per current round player, in round roster order
     * @throws IllegalStateException if this engine is not round-aware, or no round has
     *                                 been assembled yet
     */
    public List<SpatialSnapshot> spatialSnapshots() {
        var assembly = activeAssembly();
        var result = new ArrayList<SpatialSnapshot>();
        for (Player player : assembly.round().players()) {
            TacticalAction action = assembly.tactical().currentActionFor(player.id());
            result.add(new SpatialSnapshot(state.tickIndex(), player.id(), player.side(), player.alive(),
                    player.mover().position(), java.util.Optional.ofNullable(action),
                    player.mover().destination(), player.mover().remainingRoute(SpatialSnapshot.MAX_ROUTE_CELLS),
                    player.mover().remainingWaypointCount(), assembly.look().facingDegrees(player.id()),
                    assembly.tactical().attentionZone(player.id()), assembly.look().attentionAnchor(player.id()),
                    assembly.tactical().spatialCandidatesFor(player.id()),
                    assembly.tactical().spatialReviewFor(player.id()),
                    assembly.tactical().routePlanFor(player.id()),
                    assembly.look().attentionSnapshot(player.id())));
        }
        return List.copyOf(result);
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
