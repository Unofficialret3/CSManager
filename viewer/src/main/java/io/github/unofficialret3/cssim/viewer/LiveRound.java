package io.github.unofficialret3.cssim.viewer;

import io.github.unofficialret3.cssim.batch.Inputs;
import io.github.unofficialret3.cssim.batch.Scenario;
import io.github.unofficialret3.cssim.engine.ai.TacticalAi;
import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.map.*;
import io.github.unofficialret3.cssim.engine.perception.EnemyBelief;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Viewer-owned live session; package-private so UI state never becomes engine policy. */
final class LiveRound {
    private final Scenario scenario;
    private final Engine engine;
    private final RoundState round;
    private final RoundDriver ai;
    private final RoundSimulator simulator;
    private final List<SightBlocker> blockers;

    /** Internal session factory follows the batch runner's spawn and command policy. */
    LiveRound(Scenario scenario, long seed) { this(scenario, seed, "Standard round"); }

    /** Internal optional combat demonstration; simulation rules remain shared. */
    LiveRound(Scenario scenario, long seed, String mode) {
        boolean lab = !mode.equals("Standard round");
        boolean support = mode.equals("Support swing");
        this.scenario = scenario;
        var map = scenario.map();
        var players = new ArrayList<Player>();
        for (int team = 0; team < 2; team++) {
            Side side = team == 0 ? scenario.aSide() : (scenario.aSide() == Side.T ? Side.CT : Side.T);
            var cells = map.walkableCellsInZone(new ZoneId(side + "_SPAWN"));
            var roster = team == 0 ? scenario.a() : scenario.b();
            for (int slot = 0; slot < 5; slot++) {
                players.add(new Player(new PlayerId(team * 5 + slot + 1), side,
                        new Mover(map, map.cellCenter(lab ? CombatLab.spawn(team * 5 + slot, support) : cells.get(slot * (cells.size() - 1) / 4)), lab ? 320 : 200),
                        lab ? new Attributes(50, 50, 50, 50, 50, 100, 50) : roster.players().get(slot).attributes()));
            }
        }
        engine = new Engine(new MatchSetup(map.mapId()), seed);
        engine.submit(new DummyController().decide(engine.advanceToNextDecisionPoint()));
        var rules = new RoundRules(lab ? 100 : RoundRules.DEFAULT_ROUND_TIME_TICKS, RoundRules.DEFAULT_PLANT_TICKS,
                RoundRules.DEFAULT_DEFUSE_TICKS, RoundRules.DEFAULT_BOMB_FUSE_TICKS,
                List.of(new ZoneId("A_SITE"), new ZoneId("B_SITE")));
        round = new RoundState(rules, map, players,
                players.stream().filter(p -> p.side() == Side.T).findFirst().orElseThrow().id());
        var ordered = java.util.stream.Stream.concat(players.stream().filter(p -> p.side() == Side.T),
                players.stream().filter(p -> p.side() == Side.CT)).toList();
        KnowledgeBasedFacing look = null;
        TacticalAi tacticalAi = null;
        if (lab) {
            ai = new CombatLab(map, support);
        } else {
            var tactical = new TacticalAi(map, ordered, new ZoneId("A_SITE"), new ZoneId("B_SITE"), Inputs.aiWeights(""), engine.state().rng());
            look = new KnowledgeBasedFacing(tactical, map, ordered);
            ai = look;
            tacticalAi = tactical;
        }
        blockers = List.of(new StaticSightBlocker(map));
        simulator = new RoundSimulator(engine, round, map, blockers, scenario.weapons().require(scenario.weaponId()), ai);
        if (look != null) {
            look.attachSimulator(simulator);
        }
        if (tacticalAi != null) {
            tacticalAi.attachSimulator(simulator);
        }
    }

    /** Internal combat snapshot keeps the viewer independent of scheduler implementation. */
    CombatStatus combat(int index) { return simulator.combatStatusOf(player(index).id()); }

    /** Internal stepping keeps JavaFX cadence outside the simulation. */
    void step() { simulator.advanceOneTick(); }
    /** Internal batch path used to verify live/batch equivalence. */
    void finish() { simulator.runToCompletion(); }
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
