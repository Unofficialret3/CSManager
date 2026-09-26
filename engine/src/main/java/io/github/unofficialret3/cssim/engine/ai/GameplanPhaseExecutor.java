package io.github.unofficialret3.cssim.engine.ai;

import io.github.unofficialret3.cssim.engine.core.BombState;
import io.github.unofficialret3.cssim.engine.core.Carried;
import io.github.unofficialret3.cssim.engine.core.Defused;
import io.github.unofficialret3.cssim.engine.core.Defusing;
import io.github.unofficialret3.cssim.engine.core.Dropped;
import io.github.unofficialret3.cssim.engine.core.Exploded;
import io.github.unofficialret3.cssim.engine.core.Planted;
import io.github.unofficialret3.cssim.engine.core.Planting;
import io.github.unofficialret3.cssim.engine.core.Player;
import io.github.unofficialret3.cssim.engine.core.PlayerId;
import io.github.unofficialret3.cssim.engine.core.RoundDriver;
import io.github.unofficialret3.cssim.engine.core.RoundSimulator;
import io.github.unofficialret3.cssim.engine.core.RoundState;
import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.igl.IglProfile;
import io.github.unofficialret3.cssim.engine.igl.MidRoundCaller;
import io.github.unofficialret3.cssim.engine.igl.MidRoundWeights;
import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import io.github.unofficialret3.cssim.engine.perception.EnemyBelief;
import io.github.unofficialret3.cssim.engine.perception.Perception;
import io.github.unofficialret3.cssim.engine.tactics.BombStateSummary;
import io.github.unofficialret3.cssim.engine.tactics.Call;
import io.github.unofficialret3.cssim.engine.tactics.GameplanAssignment;
import io.github.unofficialret3.cssim.engine.tactics.GameplanPhase;
import io.github.unofficialret3.cssim.engine.tactics.GameplanPlan;
import io.github.unofficialret3.cssim.engine.tactics.GameplanSlot;
import io.github.unofficialret3.cssim.engine.tactics.PhaseTransition;
import io.github.unofficialret3.cssim.engine.tactics.ReadinessStage;
import io.github.unofficialret3.cssim.engine.tactics.RestrictedRoundView;
import io.github.unofficialret3.cssim.engine.tactics.TeammateStatus;
import io.github.unofficialret3.cssim.engine.tactics.TransitionKind;
import io.github.unofficialret3.cssim.engine.tactics.TriState;
import io.github.unofficialret3.cssim.engine.tactics.UtilityReadiness;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * A {@link RoundDriver} decorator running Block I P6's phase-graph mechanism — the
 * exact pattern {@code KnowledgeBasedFacing} already proves: do own per-tick work,
 * then delegate to a wrapped driver. Does all of P6's live work (build this tick's
 * {@link RestrictedRoundView}, evaluate the active phase's transitions, issue/deliver
 * {@link Call}s). Engine installs this decorator around the ordinary facing and
 * diagnostic driver when a round selects an executable graph. Readiness follows
 * physical throws and effects, never an estimated delay after receiving a call.
 */
public final class GameplanPhaseExecutor implements RoundDriver {

    /** Floor before a phase's own transitions are even considered (roadmap I,
     *  P6/§7.1's anti-oscillation floor). Unsourced placeholder. */
    static final int MIN_PHASE_DURATION_TICKS = 50;
    /** Fixed delay from issue to delivery (roadmap I, P6/§7.3) — distinct from {@code
     *  Comms.CALLOUT_DELAY_TICKS}, since a tactical call carries more information
     *  than a sighting callout. Unsourced placeholder. */
    static final int CALL_DELIVERY_DELAY_TICKS = 5;
    /** How long after delivery a call remains valid to apply (roadmap I, P6/§7.3).
     *  Unsourced placeholder. */
    static final int CALL_EXPIRY_WINDOW_TICKS = 200;
    private final RoundDriver wrapped;
    private final TacticalAi tactical;
    private final Map<Side, GameplanPlan> plans;
    private final Map<Side, List<PlayerId>> orderedPlayersBySide;
    private final Map<Side, PlayerId> designatedIgls;
    private final GridMap map;
    private final List<Player> players;
    private final Map<Side, IglProfile> iglProfiles;

    private final Map<Side, String> currentPhaseId = new LinkedHashMap<>();
    private final Map<Side, Integer> enteredPhaseTick = new LinkedHashMap<>();
    private final Map<Side, String> previousLeadingOptionId = new LinkedHashMap<>();
    private final Map<Side, Integer> nextRevision = new LinkedHashMap<>();
    private final Map<PlayerId, Integer> lastDeliveredRevision = new LinkedHashMap<>();
    private final List<Call> pendingCalls = new ArrayList<>();
    private final List<UtilityReadiness> utilityReadiness = new ArrayList<>();
    private RoleCatalog roleCatalog;
    private final Map<PlayerId, Integer> requestTicks = new LinkedHashMap<>();
    private final Map<PlayerId, Integer> requestFirstThrowIds = new LinkedHashMap<>();
    private final Map<PlayerId, io.github.unofficialret3.cssim.engine.tactics.UtilityObjective> requestedUtility = new LinkedHashMap<>();

    private RoundSimulator simulator;

    /**
     * Creates a phase-graph executor wrapping another driver.
     *
     * @param wrapped               the driver to delegate to after this tick's own
     *                              phase-graph work
     * @param tactical              this round's {@link TacticalAi}, mutated on call
     *                              delivery
     * @param plans                 each designated side's phase graph; a side absent
     *                              here does no phase-graph work at all
     * @param orderedPlayersBySide  each designated side's five players, in the exact
     *                              slot order their {@link GameplanAssignment} uses —
     *                              the same order used to bind the plan's starting
     *                              phase
     * @param designatedIgls        each designated side's IGL {@link PlayerId}
     * @param map                   the map being played
     * @param players               every player in the round, in any order
     * @throws NullPointerException if any argument is null
     */
    public GameplanPhaseExecutor(RoundDriver wrapped, TacticalAi tactical, Map<Side, GameplanPlan> plans,
            Map<Side, List<PlayerId>> orderedPlayersBySide, Map<Side, PlayerId> designatedIgls,
            GridMap map, List<Player> players) {
        this(wrapped, tactical, plans, orderedPlayersBySide, designatedIgls, map, players, Map.of());
    }

    /** Creates the production executor with the catalog needed by phase role changes.
     * @param wrapped existing facing/diagnostic driver
     * @param tactical local action planner
     * @param plans selected team graphs
     * @param orderedPlayersBySide fixed bindings
     * @param designatedIgls caller identities
     * @param map map geometry
     * @param players round players
     * @param roleCatalog validated role definitions
     */
    public GameplanPhaseExecutor(RoundDriver wrapped, TacticalAi tactical, Map<Side, GameplanPlan> plans,
            Map<Side,List<PlayerId>> orderedPlayersBySide,Map<Side,PlayerId> designatedIgls,
            GridMap map,List<Player> players,RoleCatalog roleCatalog) {
        this(wrapped, tactical, plans, orderedPlayersBySide, designatedIgls, map, players, roleCatalog, Map.of());
    }

    /**
     * Creates a phase-graph executor wrapping another driver, with each designated
     * side's IGL leadership profile for {@link MidRoundCaller} to score
     * {@code CALLER_ISSUED} candidates against.
     *
     * @param wrapped               the driver to delegate to after this tick's own
     *                              phase-graph work
     * @param tactical              this round's {@link TacticalAi}, mutated on call
     *                              delivery
     * @param plans                 each designated side's phase graph; a side absent
     *                              here does no phase-graph work at all
     * @param orderedPlayersBySide  each designated side's five players, in the exact
     *                              slot order their {@link GameplanAssignment} uses —
     *                              the same order used to bind the plan's starting
     *                              phase
     * @param designatedIgls        each designated side's IGL {@link PlayerId}
     * @param map                   the map being played
     * @param players               every player in the round, in any order
     * @param iglProfiles           each designated side's IGL leadership profile; a
     *                              side absent here defaults to {@link IglProfile#NEUTRAL}
     * @throws NullPointerException if any argument is null
     */
    public GameplanPhaseExecutor(RoundDriver wrapped, TacticalAi tactical, Map<Side, GameplanPlan> plans,
            Map<Side, List<PlayerId>> orderedPlayersBySide, Map<Side, PlayerId> designatedIgls,
            GridMap map, List<Player> players, Map<Side, IglProfile> iglProfiles) {
        this.wrapped = Objects.requireNonNull(wrapped, "wrapped");
        this.tactical = Objects.requireNonNull(tactical, "tactical");
        // Collections.unmodifiableMap(new LinkedHashMap<>(...)), not Map.copyOf: the
        // latter's ImmutableCollections.MapN salts its iteration order from
        // nanoTime() per JVM run (CLAUDE.md forbids both HashMap-family iteration
        // order and any nanoTime() read inside engine) - plans.entrySet() is walked
        // every tick in advanceOneTick, so its order must be the caller's insertion
        // order, deterministically, every run. All three fields get the same
        // treatment for consistency even though only plans is iterated today.
        this.plans = Collections.unmodifiableMap(new LinkedHashMap<>(Objects.requireNonNull(plans, "plans")));
        this.orderedPlayersBySide = Collections.unmodifiableMap(
                new LinkedHashMap<>(Objects.requireNonNull(orderedPlayersBySide, "orderedPlayersBySide")));
        this.designatedIgls = Collections.unmodifiableMap(
                new LinkedHashMap<>(Objects.requireNonNull(designatedIgls, "designatedIgls")));
        this.map = Objects.requireNonNull(map, "map");
        this.players = Objects.requireNonNull(players, "players");
        this.iglProfiles = Collections.unmodifiableMap(
                new LinkedHashMap<>(Objects.requireNonNull(iglProfiles, "iglProfiles")));
        for (Map.Entry<Side, GameplanPlan> entry : this.plans.entrySet()) {
            currentPhaseId.put(entry.getKey(), entry.getValue().startPhaseId());
            enteredPhaseTick.put(entry.getKey(), 0);
            nextRevision.put(entry.getKey(), 0);
        }
    }

    /** Creates the production executor with the catalog needed by phase role changes,
     * and each designated side's IGL leadership profile for {@link MidRoundCaller}.
     * @param wrapped existing facing/diagnostic driver
     * @param tactical local action planner
     * @param plans selected team graphs
     * @param orderedPlayersBySide fixed bindings
     * @param designatedIgls caller identities
     * @param map map geometry
     * @param players round players
     * @param roleCatalog validated role definitions
     * @param iglProfiles each designated side's IGL leadership profile; a side absent
     *                    here defaults to {@link IglProfile#NEUTRAL}
     */
    public GameplanPhaseExecutor(RoundDriver wrapped, TacticalAi tactical, Map<Side, GameplanPlan> plans,
            Map<Side,List<PlayerId>> orderedPlayersBySide,Map<Side,PlayerId> designatedIgls,
            GridMap map,List<Player> players,RoleCatalog roleCatalog, Map<Side, IglProfile> iglProfiles) {
        this(wrapped,tactical,plans,orderedPlayersBySide,designatedIgls,map,players,iglProfiles);
        this.roleCatalog=Objects.requireNonNull(roleCatalog);
    }

    /** Returns this side's designated IGL's leadership profile, or {@link
     *  IglProfile#NEUTRAL} if none was supplied. */
    private IglProfile iglProfileFor(Side side) {
        return iglProfiles.getOrDefault(side, IglProfile.NEUTRAL);
    }

    /**
     * Completes this driver's two-phase construction: supplies the {@link
     * RoundSimulator} this round runs on, so {@link #advanceOneTick} can read belief
     * state and the current tick. Must be called exactly once, after the simulator is
     * constructed with this driver and before the first tick — the same contract
     * {@code TacticalAi#attachSimulator}/{@code KnowledgeBasedFacing#attachSimulator}
     * already use.
     *
     * @param simulator the round's simulator
     * @throws NullPointerException if {@code simulator} is null
     */
    public void attachSimulator(RoundSimulator simulator) {
        this.simulator = Objects.requireNonNull(simulator, "simulator");
        enteredPhaseTick.replaceAll((side, tick) -> simulator.currentTick());
        for (var entry : plans.entrySet()) {
            var d=phaseById(entry.getValue(), entry.getValue().startPhaseId()).definition();
            var ids=orderedPlayersBySide.get(entry.getKey());
            for(int i=0;i<ids.size();i++) updateRequest(ids.get(i),d.slots().get(i).utilityObjective());
        }
    }

    @Override
    public void advanceOneTick(RoundState round) {
        Objects.requireNonNull(round, "round");
        advanceUtilityReadiness();
        for (Map.Entry<Side, GameplanPlan> entry : plans.entrySet()) {
            advancePhaseGraph(entry.getKey(), entry.getValue(), round);
        }
        deliverPendingCalls();
        wrapped.advanceOneTick(round);
    }

    @Override
    public double facingDegrees(PlayerId playerId) {
        return wrapped.facingDegrees(playerId);
    }

    @Override
    public Optional<ZoneId> attentionZone(PlayerId playerId) {
        return wrapped.attentionZone(playerId);
    }

    private void advancePhaseGraph(Side side, GameplanPlan plan, RoundState round) {
        if (simulator == null) return;
        int now = simulator.currentTick();
        if (pendingCalls.stream().anyMatch(c -> c.team()==side)) return;
        if (now - enteredPhaseTick.get(side) < MIN_PHASE_DURATION_TICKS) return;
        GameplanPhase phase = phaseById(plan, currentPhaseId.get(side));
        // A terminal, transitions-free phase (a plan that has already settled) has
        // nothing left to evaluate - skip this tick's view-building/transition work
        // entirely rather than doing it for a loop that can never fire (roadmap I,
        // P6/§7 step 1).
        if (phase.transitions().isEmpty()) return;
        PlayerId igl = designatedIgls.get(side);
        RestrictedRoundView view = buildView(side, igl, round, now);
        GameplanAssignment assignment = new GameplanAssignment(phase.definition(), orderedPlayersBySide.get(side));

        for (PhaseTransition transition : phase.transitions()) {
            if (transition.kind() != TransitionKind.PRE_AGREED) continue;
            if (transition.predicate().evaluate(view, assignment) == TriState.TRUE) {
                issueCall(side, transition.targetPhaseId(), assignment, now, igl);
                return;
            }
        }

        // Unlike PRE_AGREED (an own-team/timer fact, never gated on an IGL at all),
        // CALLER_ISSUED needs someone to actually make the judgment call - the only
        // null-check left is "is a designated IGL assigned at all," never liveness
        // (a dead-but-designated igl still reaches MidRoundCaller below).
        if (igl == null) return;
        List<MidRoundCaller.CandidateOption> eligible = new ArrayList<>();
        for (PhaseTransition transition : phase.transitions()) {
            if (transition.kind() != TransitionKind.CALLER_ISSUED) continue;
            if (transition.predicate().evaluate(view, assignment) != TriState.TRUE) continue;
            GameplanPhase target = phaseByIdOrNull(plans.get(side), transition.targetPhaseId());
            if (target == null) continue; // Default's own merge already dropped ineligible
                                           // targets (Phase 3, Task 17) - this guard only
                                           // matters for hand-authored content that isn't
                                           // as careful.
            eligible.add(new MidRoundCaller.CandidateOption(transition, target.definition()));
        }
        if (eligible.isEmpty()) return;
        int ticksInPhase = now - enteredPhaseTick.get(side);
        var decision = MidRoundCaller.choose(view, eligible, iglProfileFor(side), ticksInPhase,
                Optional.ofNullable(previousLeadingOptionId.get(side)), simulator.rng(), MidRoundWeights.DEFAULT);
        decision.newLeadingOptionId().ifPresent(id -> previousLeadingOptionId.put(side, id));
        decision.chosen().ifPresent(transition -> issueCall(side, transition.targetPhaseId(), assignment, now, igl));
    }

    private void issueCall(Side side, String targetPhaseId, GameplanAssignment assignment, int now, PlayerId issuer) {
        simulator.recordTactic(side, issuer, io.github.unofficialret3.cssim.engine.core.TacticEvent.Kind.CALL_ISSUED, targetPhaseId);
        int revision = nextRevision.get(side);
        nextRevision.put(side, revision + 1);
        pendingCalls.add(new Call(side, issuer, revision, assignment.playerBySlot(), now,
                now + CALL_DELIVERY_DELAY_TICKS, now + CALL_DELIVERY_DELAY_TICKS + CALL_EXPIRY_WINDOW_TICKS, targetPhaseId));
    }

    private void deliverPendingCalls() {
        if (simulator == null) return;
        int now = simulator.currentTick();
        Iterator<Call> iterator = pendingCalls.iterator();
        while (iterator.hasNext()) {
            Call call = iterator.next();
            if (call.deliveryTick() > now) continue;
            iterator.remove();
            // Currently unreachable: delivery is synchronized (one global deliveryTick
            // applied to every recipient the same tick), so a call is always delivered
            // exactly at its own deliveryTick, never discovered late - this check only
            // starts doing real work if/when per-recipient-staggered delivery is ever
            // built (deferred, see the design spec's corrected §5 and DECISIONS.md).
            if (call.expiryTick() < now) continue;
            GameplanPlan plan = plans.get(call.team());
            GameplanPhase targetPhase = phaseByIdOrNull(plan, call.targetPhaseId());
            if (targetPhase == null) continue;
            currentPhaseId.put(call.team(), call.targetPhaseId());
            enteredPhaseTick.put(call.team(), now);
            simulator.recordTactic(call.team(), call.issuer(), io.github.unofficialret3.cssim.engine.core.TacticEvent.Kind.CALL_DELIVERED, call.targetPhaseId());
            List<PlayerId> orderedPlayers = orderedPlayersBySide.get(call.team());
            for (PlayerId recipient : call.recipients()) {
                // Currently unreachable for the same reason as the expiry check above:
                // with synchronized single-tick delivery and a monotonically increasing
                // per-side revision counter, a recipient can never have already received
                // a later revision than the one being delivered right now. Stays inert
                // until staggered delivery lets deliveries for the same side interleave.
                Integer last = lastDeliveredRevision.get(recipient);
                if (last != null && last >= call.revision()) continue;
                lastDeliveredRevision.put(recipient, call.revision());
                int slotIndex = orderedPlayers.indexOf(recipient);
                GameplanSlot slot = targetPhase.definition().slots().get(slotIndex);
                if(roleCatalog!=null) tactical.applyGameplanSlot(recipient,slot,roleCatalog);
                else {
                    tactical.applyGameplanZoneCall(recipient, slot.zoneObjective());
                    tactical.applyGameplanUtilityCall(recipient, slot.utilityObjective());
                }
                updateRequest(recipient, slot.utilityObjective());
            }
        }
    }

    private void updateRequest(PlayerId id, Optional<io.github.unofficialret3.cssim.engine.tactics.UtilityObjective> goal) {
        utilityReadiness.removeIf(r -> r.thrower().equals(id));
        requestedUtility.remove(id); requestTicks.remove(id); requestFirstThrowIds.remove(id);
        goal.ifPresent(g -> {
            requestedUtility.put(id,g); requestTicks.put(id,simulator.currentTick());
            int next=simulator.friendlyUtility(playerById(id).side()).stream().mapToInt(p -> p.id()+1).max().orElse(0);
            requestFirstThrowIds.put(id,next);
            utilityReadiness.add(new UtilityReadiness(id,ReadinessStage.CALLED,simulator.currentTick()));
        });
    }
    private void advanceUtilityReadiness() {
        if (simulator==null) return;
        for (int i=0;i<utilityReadiness.size();i++) {
            var prior=utilityReadiness.get(i); var goal=requestedUtility.get(prior.thrower());
            if(goal==null) continue;
            var actual=simulator.friendlyUtility(playerById(prior.thrower()).side()).stream()
                    .filter(p -> p.thrower().equals(prior.thrower()) && p.id()>=requestFirstThrowIds.get(prior.thrower())
                            && p.thrownTick()>=requestTicks.get(prior.thrower()) && p.kind()==goal.kind() && goal.zone().equals(p.zone()))
                    .findFirst();
            if(actual.isEmpty()) continue;
            var p=actual.get();
            int window=p.kind()==io.github.unofficialret3.cssim.engine.core.UtilityKind.SMOKE
                    ? io.github.unofficialret3.cssim.engine.utility.SmokeCloud.ACTIVE_TICKS
                    : io.github.unofficialret3.cssim.engine.utility.FlashBang.MAX_FULL_BLIND_TICKS;
            var stage=p.effectTick()<0 ? ReadinessStage.THROWN : simulator.currentTick()-p.effectTick()>=window
                    ? ReadinessStage.EXPIRED : ReadinessStage.BLOOMED_OR_DETONATED;
            utilityReadiness.set(i,new UtilityReadiness(p.thrower(),stage,p.effectTick()>=0?p.effectTick():p.thrownTick()));
            if(stage!=prior.stage()) simulator.recordTactic(playerById(p.thrower()).side(),p.thrower(),
                    stage==ReadinessStage.EXPIRED ? io.github.unofficialret3.cssim.engine.core.TacticEvent.Kind.REQUEST_CANCELLED : stage==ReadinessStage.THROWN ? io.github.unofficialret3.cssim.engine.core.TacticEvent.Kind.UTILITY_THROWN
                            : io.github.unofficialret3.cssim.engine.core.TacticEvent.Kind.UTILITY_EFFECT, goal.toString());
        }
    }

    /** Package-private test seam: this thrower's current readiness, if any. */
    Optional<UtilityReadiness> utilityReadinessForTesting(PlayerId thrower) {
        return utilityReadiness.stream().filter(r -> r.thrower().equals(thrower)).findFirst();
    }

    private RestrictedRoundView buildView(Side side, PlayerId igl, RoundState round, int now) {
        double observerGameSense = igl != null ? playerById(igl).attributes().gameSense() : 50.0;
        List<EnemyBelief> beliefs = igl != null ? simulator.beliefStateOf(igl).allBeliefs() : List.of();
        BombStateSummary bombState = summarize(round.bomb().state());
        Optional<ZoneId> plantedSite = round.bomb().state() instanceof Planted planted
                ? Optional.of(planted.site()) : Optional.empty();
        List<TeammateStatus> statuses = new ArrayList<>();
        for (Player player : round.players()) {
            if (player.side() != side) continue;
            ZoneId zone = player.alive() ? Perception.zoneOf(map, player) : null;
            statuses.add(new TeammateStatus(player.id(), player.alive(), Optional.ofNullable(zone)));
        }
        return new RestrictedRoundView(side, simulator.elapsedRoundTicks(), observerGameSense, bombState, statuses, beliefs,
                utilityReadiness.stream().filter(r -> playerById(r.thrower()).side()==side).toList(),
                igl != null ? simulator.beliefStateOf(igl).utilityBeliefs() : List.of(), now, plantedSite);
    }

    private static BombStateSummary summarize(BombState state) {
        return switch (state) {
            case Carried ignored -> BombStateSummary.NOT_PLANTED;
            case Dropped ignored -> BombStateSummary.NOT_PLANTED;
            case Planting ignored -> BombStateSummary.NOT_PLANTED;
            case Planted ignored -> BombStateSummary.PLANTED;
            case Defusing ignored -> BombStateSummary.DEFUSING;
            case Defused ignored -> BombStateSummary.DEFUSED;
            case Exploded ignored -> BombStateSummary.EXPLODED;
        };
    }

    private Player playerById(PlayerId id) {
        return players.stream().filter(p -> p.id().equals(id)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException(id + " is not in this round's player list"));
    }

    private boolean isAlive(PlayerId id) {
        return playerById(id).alive();
    }

    private static GameplanPhase phaseById(GameplanPlan plan, String phaseId) {
        return plan.phases().stream().filter(p -> p.id().equals(phaseId)).findFirst()
                .orElseThrow(() -> new IllegalStateException(phaseId + " is not a phase of " + plan.id()));
    }

    /** Package-private test seam: this side's current phase id. */
    String currentPhaseIdForTesting(Side side) {
        return currentPhaseId.get(side);
    }

    private static GameplanPhase phaseByIdOrNull(GameplanPlan plan, String phaseId) {
        return plan.phases().stream().filter(p -> p.id().equals(phaseId)).findFirst().orElse(null);
    }
}
