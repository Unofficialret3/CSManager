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
 * {@link Call}s) with zero changes to {@code engine.core} — {@code engine.ai} already
 * legitimately depends on {@code engine.tactics}, so this class can live here while
 * {@code RoundSetup}/{@code StandardRound}/{@code RoundSimulator} stay untouched.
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
    /** Tick-estimate delay from a delivered utility call to the thrower actually
     *  throwing (roadmap I, P6/§7.4) — a deliberate simplification, not an
     *  observation of a real throw event. Unsourced placeholder. */
    static final int THROW_DELAY_TICKS = 10;
    /** Tick-estimate delay from throw to bloom/detonation (roadmap I, P6/§7.4) —
     *  likewise a deliberate simplification. Unsourced placeholder. */
    static final int BLOOM_DELAY_TICKS = 15;

    private final RoundDriver wrapped;
    private final TacticalAi tactical;
    private final Map<Side, GameplanPlan> plans;
    private final Map<Side, List<PlayerId>> orderedPlayersBySide;
    private final Map<Side, PlayerId> designatedIgls;
    private final GridMap map;
    private final List<Player> players;

    private final Map<Side, String> currentPhaseId = new LinkedHashMap<>();
    private final Map<Side, Integer> enteredPhaseTick = new LinkedHashMap<>();
    private final Map<Side, Integer> nextRevision = new LinkedHashMap<>();
    private final Map<PlayerId, Integer> lastDeliveredRevision = new LinkedHashMap<>();
    private final List<Call> pendingCalls = new ArrayList<>();
    private final List<UtilityReadiness> utilityReadiness = new ArrayList<>();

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
        for (Map.Entry<Side, GameplanPlan> entry : this.plans.entrySet()) {
            currentPhaseId.put(entry.getKey(), entry.getValue().startPhaseId());
            enteredPhaseTick.put(entry.getKey(), 0);
            nextRevision.put(entry.getKey(), 0);
        }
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
    }

    @Override
    public void advanceOneTick(RoundState round) {
        Objects.requireNonNull(round, "round");
        for (Map.Entry<Side, GameplanPlan> entry : plans.entrySet()) {
            advancePhaseGraph(entry.getKey(), entry.getValue(), round);
        }
        deliverPendingCalls();
        advanceUtilityReadiness();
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
        if (now - enteredPhaseTick.get(side) < MIN_PHASE_DURATION_TICKS) return;
        GameplanPhase phase = phaseById(plan, currentPhaseId.get(side));
        // A terminal, transitions-free phase (a plan that has already settled) has
        // nothing left to evaluate - skip this tick's view-building/transition work
        // entirely rather than doing it for a loop that can never fire (roadmap I,
        // P6/§7 step 1).
        if (phase.transitions().isEmpty()) return;
        PlayerId igl = designatedIgls.get(side);
        boolean iglAlive = igl != null && isAlive(igl);
        RestrictedRoundView view = buildView(side, igl, round, now);
        GameplanAssignment assignment = new GameplanAssignment(phase.definition(), orderedPlayersBySide.get(side));
        for (PhaseTransition transition : phase.transitions()) {
            if (transition.kind() == TransitionKind.CALLER_ISSUED && !iglAlive) continue;
            if (transition.predicate().evaluate(view, assignment) == TriState.TRUE) {
                issueCall(side, transition.targetPhaseId(), assignment, now, igl);
                currentPhaseId.put(side, transition.targetPhaseId());
                enteredPhaseTick.put(side, now);
                break;
            }
        }
    }

    private void issueCall(Side side, String targetPhaseId, GameplanAssignment assignment, int now, PlayerId issuer) {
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
                tactical.applyGameplanZoneCall(recipient, slot.zoneObjective());
                tactical.applyGameplanUtilityCall(recipient, slot.utilityObjective());
                if (slot.utilityObjective().isPresent()) {
                    utilityReadiness.add(new UtilityReadiness(recipient, ReadinessStage.CALLED, now));
                }
            }
        }
    }

    private void advanceUtilityReadiness() {
        if (simulator == null) return;
        int now = simulator.currentTick();
        List<UtilityReadiness> updated = new ArrayList<>(utilityReadiness.size());
        for (UtilityReadiness readiness : utilityReadiness) {
            if (!isAlive(readiness.thrower())) {
                updated.add(readiness);
                continue;
            }
            int elapsed = now - readiness.tick();
            if (readiness.stage() == ReadinessStage.CALLED && elapsed >= THROW_DELAY_TICKS) {
                updated.add(new UtilityReadiness(readiness.thrower(), ReadinessStage.THROWN, now));
            } else if (readiness.stage() == ReadinessStage.THROWN && elapsed >= BLOOM_DELAY_TICKS) {
                updated.add(new UtilityReadiness(readiness.thrower(), ReadinessStage.BLOOMED_OR_DETONATED, now));
            } else {
                updated.add(readiness);
            }
        }
        utilityReadiness.clear();
        utilityReadiness.addAll(updated);
    }

    /** Package-private test seam: this thrower's current readiness, if any. */
    Optional<UtilityReadiness> utilityReadinessForTesting(PlayerId thrower) {
        return utilityReadiness.stream().filter(r -> r.thrower().equals(thrower)).findFirst();
    }

    /** Package-private test seam: seeds a {@code CALLED} entry at the current tick,
     *  bypassing normal call delivery — lets a test isolate readiness *progression*
     *  from phase-transition/call-delivery timing. */
    void seedUtilityReadinessForTesting(PlayerId thrower) {
        utilityReadiness.add(new UtilityReadiness(thrower, ReadinessStage.CALLED, simulator.currentTick()));
    }

    private RestrictedRoundView buildView(Side side, PlayerId igl, RoundState round, int now) {
        double observerGameSense = igl != null ? playerById(igl).attributes().gameSense() : 50.0;
        List<EnemyBelief> beliefs = igl != null ? simulator.beliefStateOf(igl).allBeliefs() : List.of();
        BombStateSummary bombState = summarize(round.bomb().state());
        List<TeammateStatus> statuses = new ArrayList<>();
        for (Player player : round.players()) {
            if (player.side() != side) continue;
            ZoneId zone = player.alive() ? Perception.zoneOf(map, player) : null;
            statuses.add(new TeammateStatus(player.id(), player.alive(), Optional.ofNullable(zone)));
        }
        return new RestrictedRoundView(side, now, observerGameSense, bombState, statuses, beliefs);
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
