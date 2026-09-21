package io.github.unofficialret3.cssim.viewer;

import io.github.unofficialret3.cssim.batch.Roster;
import io.github.unofficialret3.cssim.batch.Scenario;
import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.igl.Recommendation;
import io.github.unofficialret3.cssim.engine.igl.RoundStartRecommender;
import io.github.unofficialret3.cssim.engine.igl.SiteCommitmentObserver;
import io.github.unofficialret3.cssim.engine.igl.SiteCommitmentTendency;
import io.github.unofficialret3.cssim.engine.igl.SiteCommitmentTracker;
import io.github.unofficialret3.cssim.engine.map.*;
import io.github.unofficialret3.cssim.engine.perception.EnemyBelief;
import io.github.unofficialret3.cssim.engine.tactics.GameplanDefinition;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Viewer-owned live session; package-private so UI state never becomes engine policy. */
final class LiveRound {
    private final Scenario scenario;
    private final Engine engine;
    private RoundState round;
    private RoundDriver ai;
    private RoundSimulator simulator;
    private final List<SightBlocker> blockers;
    private final boolean lab;
    private final Optional<SiteCommitmentTendency> sessionTendency;
    private PreparedRoundStart preparedRoundStart;

    /** RoundStart recommendations computed during construction, pending {@link #resume}
     *  (roadmap I, P8d) - present only when at least one side has a real pending
     *  decision; a side absent from {@code recommendations} gets a bare Acknowledge. */
    record PreparedRoundStart(Map<Side, Recommendation> recommendations) { }

    /** Internal session factory follows the batch runner's spawn and command policy. */
    LiveRound(Scenario scenario, long seed) { this(scenario, seed, "Standard round", Optional.empty()); }

    /** Internal optional combat demonstration; simulation rules remain shared. */
    LiveRound(Scenario scenario, long seed, String mode) { this(scenario, seed, mode, Optional.empty()); }

    /** Internal session continuation (roadmap I, P9d): {@code sessionTendency} carries
     *  a prior round's learned opponent read into this one's CT recommendation, or is
     *  empty for a session's first round (or any round with nothing carried forward).
     *  A present tendency whose {@code observedSide()} is {@code Side.CT}, or whose
     *  {@code map()} doesn't match this scenario's map, throws {@code
     *  IllegalArgumentException} from inside {@code TeamPlanEvaluator.recommend} during
     *  construction - this constructor does not pre-validate either condition itself. */
    LiveRound(Scenario scenario, long seed, String mode, Optional<SiteCommitmentTendency> sessionTendency) {
        this.lab = !mode.equals("Standard round");
        boolean support = mode.equals("Support swing");
        this.scenario = scenario;
        this.sessionTendency = sessionTendency;
        var map = scenario.map();

        if (lab) {
            var players = new ArrayList<Player>();
            for (int team = 0; team < 2; team++) {
                Side side = team == 0 ? scenario.aSide() : (scenario.aSide() == Side.T ? Side.CT : Side.T);
                for (int slot = 0; slot < 5; slot++) {
                    players.add(new Player(new PlayerId(team * 5 + slot + 1), side,
                            new Mover(map, map.cellCenter(CombatLab.spawn(team * 5 + slot, support)), 320),
                            new Attributes(50, 50, 50, 50, 50, 100, 50)));
                }
            }
            engine = new Engine(new MatchSetup(map.mapId()), seed);
            engine.submit(new DummyController().decide(engine.advanceToNextDecisionPoint()));
            var rules = new RoundRules(100, RoundRules.DEFAULT_PLANT_TICKS,
                    RoundRules.DEFAULT_DEFUSE_TICKS, RoundRules.DEFAULT_BOMB_FUSE_TICKS,
                    List.of(new ZoneId("A_SITE"), new ZoneId("B_SITE")));
            round = new RoundState(rules, map, players,
                    players.stream().filter(p -> p.side() == Side.T).findFirst().orElseThrow().id());
            blockers = List.of(new StaticSightBlocker(map));
            ai = new CombatLab(map, support);
            simulator = new RoundSimulator(engine, round, map, blockers, scenario.weapons().require(scenario.weaponId()), ai);
        } else {
            var setup = scenario.toRoundSetup();
            engine = new Engine(setup, seed);
            engine.submit(new DummyController().decide(engine.advanceToNextDecisionPoint()));
            engine.advanceToNextDecisionPoint(); // opens the RoundStart barrier; resume() submits both sides' decisions
            blockers = List.of(new StaticSightBlocker(scenario.map()));
            Map<Side, Recommendation> recommendations = computeRecommendations(setup);
            if (recommendations.isEmpty()) {
                resume(Map.of(Side.T, new Acknowledge(), Side.CT, new Acknowledge()));
            } else {
                preparedRoundStart = new PreparedRoundStart(recommendations);
            }
        }
    }

    /** Internal per-side recommendation computation (roadmap I, P8d/P9c): reuses
     *  {@code Scenario#toRoundSetup(Rng)}'s own two gating checks - a non-blank
     *  designated IGL and at least one candidate compatible with (side, this
     *  scenario's map) - driving {@link RoundStartRecommender} through the real
     *  RoundStart barrier. CT's {@code SideInput} carries {@link #sessionTendency};
     *  T's never does - a tendency can only ever validly describe {@code Side.T}'s
     *  own commitment (roadmap I, P9b/P9c), so it is only ever valid input for a
     *  {@code Side.CT} call. A side that fails either gating check contributes
     *  nothing. */
    private Map<Side, Recommendation> computeRecommendations(RoundSetup setup) {
        Map<Side, RoundStartRecommender.SideInput> perSide = new EnumMap<>(Side.class);
        for (Side side : List.of(Side.T, Side.CT)) {
            Roster roster = rosterFor(side);
            if (roster.iglName().isBlank()) continue;
            List<GameplanDefinition> candidates = scenario.candidatePlans().stream()
                    .filter(p -> p.side() == side && p.mapId().equals(scenario.map().mapId()))
                    .toList();
            if (candidates.isEmpty()) continue;
            var iglMember = resolveDesignatedIgl(roster);
            List<PlayerId> orderedPlayers = setup.players().stream()
                    .filter(player -> player.side() == side).map(RoundSetup.PlayerSetup::id).toList();
            Optional<SiteCommitmentTendency> tendencyForThisSide = side == Side.CT ? sessionTendency : Optional.empty();
            perSide.put(side, new RoundStartRecommender.SideInput(iglMember.iglProfile(),
                    iglMember.attributes().leadership(), candidates, orderedPlayers, tendencyForThisSide));
        }
        return perSide.isEmpty() ? Map.of() : RoundStartRecommender.recommend(perSide, engine.state().rng());
    }

    /** Internal roster lookup follows Scenario's own team-A/side pairing. */
    private Roster rosterFor(Side side) {
        return side == scenario.aSide() ? scenario.a() : scenario.b();
    }

    /** Internal designated-IGL lookup, shared by {@link #computeRecommendations} and
     *  {@link #nextSessionTendency} so this file states the "iglName matches no
     *  member is a data bug" invariant exactly once. */
    private static Roster.Member resolveDesignatedIgl(Roster roster) {
        return roster.players().stream()
                .filter(member -> member.name().equals(roster.iglName())).findFirst()
                .orElseThrow(() -> new IllegalStateException(
                        "Roster " + roster.name() + "'s iglName " + roster.iglName() + " matches no member"));
    }

    /** Internal tendency continuation (roadmap I, P9d): folds this round's own
     *  observed outcome into {@link #sessionTendency} for the next round in the same
     *  viewer session, starting a fresh tendency if none was carried in yet. Returns
     *  empty when CT has no designated IGL (nothing to track) or this is a lab
     *  session (no real rounds to observe). Only meaningful once this round has
     *  actually finished - callers step/finish first. */
    Optional<SiteCommitmentTendency> nextSessionTendency() {
        if (lab) return Optional.empty();
        Roster ctRoster = rosterFor(Side.CT);
        if (ctRoster.iglName().isBlank()) return Optional.empty();
        SiteCommitmentTendency base = sessionTendency.orElseGet(
                () -> SiteCommitmentTendency.initial(Side.T, scenario.map().mapId()));
        Optional<ZoneId> observedSite = SiteCommitmentObserver.deriveObservedSite(events());
        if (observedSite.isEmpty()) return Optional.of(base);
        var iglMember = resolveDesignatedIgl(ctRoster);
        double adaptability = iglMember.iglProfile().adaptability();
        return Optional.of(SiteCommitmentTracker.observe(base, observedSite.get(), adaptability,
                base.lastUpdatedRound() + 1));
    }

    /** Internal non-lab session access: present only when a real recommendation is
     *  waiting on at least one side; always empty for a lab session or once {@link
     *  #resume} has run. */
    Optional<PreparedRoundStart> preparedRoundStart() {
        return Optional.ofNullable(preparedRoundStart);
    }

    /**
     * Submits each side's RoundStart decision and finishes constructing this session
     * (roadmap I, P8d). Called automatically by the constructor when nothing needs
     * deciding; a caller resumes explicitly only when {@link #preparedRoundStart()} was
     * present.
     *
     * @param decisions one {@link Decision} per {@link Side}, keyed by {@code Side.T}
     *                   and {@code Side.CT}
     * @throws IllegalStateException if this session's RoundStart barrier is already
     *                                resolved
     */
    void resume(Map<Side, Decision> decisions) {
        if (round != null) {
            throw new IllegalStateException("RoundStart decisions already resolved for this session");
        }
        engine.submit(Side.T, decisions.get(Side.T));
        engine.submit(Side.CT, decisions.get(Side.CT));
        round = engine.round();
        ai = engine.driver();
        simulator = engine.simulator();
        preparedRoundStart = null;
    }

    /** Internal combat snapshot keeps the viewer independent of scheduler implementation. */
    CombatStatus combat(int index) { return simulator.combatStatusOf(player(index).id()); }

    /** Internal stepping keeps JavaFX cadence outside the simulation. */
    void step() { if (lab) simulator.advanceOneTick(); else engine.advanceOneTick(); }
    /** Internal batch path used to verify live/batch equivalence. */
    void finish() { if (lab) simulator.runToCompletion(); else { while (!engine.isFinished()) engine.advanceOneTick(); } }
    /** Internal state access for the ground-truth renderer. */
    RoundState round() { return round; }
    /** Internal immutable map access. */
    GridMap map() { return scenario.map(); }
    /** Internal clock access. */
    int tick() { return engine.state().tickIndex(); }
    /** Internal event access for the log and determinism checks. */
    EventStream events() { return engine.state().eventStream(); }
    /** Internal stable roster-index access; IDs remain engine IDs. */
    Player player(int index) { return round.players().get(index); }
    /** Internal display identity from the input roster. */
    String name(int index) { return (index < 5 ? scenario.a() : scenario.b()).players().get(index % 5).name(); }
    /** Internal equipped-weapon display follows the simulator's shared weapon policy. */
    String weapon(int index) { return player(index).alive() ? scenario.weapons().require(scenario.weaponId()).name() : "—"; }
    /** Internal position access for map projection. */
    Position position(int index) { return player(index).mover().position(); }
    /** Internal cone uses the simulator's actual facing and fixed 90-degree FOV. */
    SightCone cone(int index) { return new SightCone(ai.facingDegrees(player(index).id()), 90); }
    /** Internal geometry query; this is deliberately not a belief query. */
    boolean visible(int observer, int target) {
        return observer != target && player(observer).alive() && player(target).alive()
                && cone(observer).isVisible(map(), position(observer), position(target), blockers);
    }

    /** Internal perception query (roadmap E5): what {@code observer} currently believes about {@code target}, if anything. */
    Optional<EnemyBelief> beliefAbout(int observer, int target) {
        return simulator.beliefStateOf(player(observer).id()).beliefAbout(player(target).id());
    }

    /** Internal decay query: a belief's confidence right now, from {@code observer}'s own GameSense. */
    double decayedConfidence(int observer, EnemyBelief belief) {
        return io.github.unofficialret3.cssim.engine.perception.BeliefState.decayedConfidence(
                belief, tick(), player(observer).attributes().gameSense());
    }

    /** Internal representative point for a zone (roadmap E5): delegates to {@link GridMap#zoneCenter}. */
    Position zoneCenter(ZoneId zone) {
        return map().zoneCenter(zone);
    }
}
