package io.github.unofficialret3.cssim.batch;

import io.github.unofficialret3.cssim.engine.ai.TacticalAi;
import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.map.*;
import java.io.IOException;
import java.io.Writer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Batch-only observations, retained for one round; never feeds a decision back to the engine. */
final class EncounterTrace {
    /** Post-movement, pre-combat geometry; immutable values are copied from live players. */
    private record Frame(Position[] positions, boolean[] alive, boolean[][] sees, String[] actions,
                         String[] zones, double[] facing) { }
    /** One actual death, plus the ongoing contacts at its exact event ordinal. */
    private record Death(Kill event, double seconds, Frame frame, int[] targets, boolean[] fired,
                         int exposed, int supporting, double nearestMate, int ordinal) { }
    /** Package-local aggregate export ownership remains with EncounterAudit. */
    private final Scenario scenario;
    /** Fixed round seed is provenance, not a second random generator. */
    private final long seed;
    /** Index is zero-based tick; final round events may lie on the next boundary. */
    private final List<Frame> frames = new ArrayList<>();
    /** Same blockers as the production scenario, used only for omnidirectional geometry. */
    private final List<SightBlocker> blockers;
    /** Public read-only combat visibility accessor avoids copying the engine's FOV constant. */
    private RoundSimulator simulator;
    /** First post-movement geometry/contact times remain undefined until observed. */
    private double firstLos = Double.NaN, firstDirected = Double.NaN, firstMutual = Double.NaN;
    /** First directed pair explains which side initially saw whom. */
    private int firstObserver, firstTarget;

    /** Only the runner constructs a per-round recorder. */
    EncounterTrace(Scenario scenario, long seed) {
        this.scenario = scenario;
        this.seed = seed;
        blockers = List.of(new StaticSightBlocker(scenario.map()));
    }

    /** Two-phase attachment mirrors the existing AI/facing construction seam. */
    void attach(RoundSimulator value) { simulator = value; }

    /** Called after the complete movement/facing driver, before combat or deaths this tick. */
    void sample(int tick, RoundState round, TacticalAi ai, RoundDriver facing) {
        if (tick != frames.size()) throw new IllegalStateException("Noncontiguous audit ticks");
        var positions = new Position[10];
        var alive = new boolean[10];
        var sees = new boolean[10][10];
        var actions = new String[10];
        var zones = new String[10];
        var angles = new double[10];
        for (Player p : round.players()) {
            int i = p.id().value()-1;
            positions[i] = p.mover().position(); alive[i] = p.alive();
            var action = ai.currentActionFor(p.id());
            actions[i] = action == null ? "" : action.toString();
            var cell = scenario.map().gridPositionOf(positions[i]);
            var zone = scenario.map().cellAt(cell.x(),cell.y()).zoneId();
            zones[i] = zone == null ? "" : zone.value();
            angles[i] = facing.facingDegrees(p.id());
        }
        for (int a = 0; a < 10; a++) for (int b = 0; b < 10; b++) {
            if (a/5 == b/5 || !alive[a] || !alive[b]) continue;
            boolean los = LineOfSight.isVisible(scenario.map().gridPositionOf(positions[a]),
                    scenario.map().gridPositionOf(positions[b]), blockers);
            if (los && Double.isNaN(firstLos)) firstLos = tick*.1;
            sees[a][b] = simulator.canSee(new PlayerId(a+1), new PlayerId(b+1));
            if (sees[a][b] && Double.isNaN(firstDirected)) {
                firstDirected = tick*.1; firstObserver = a+1; firstTarget = b+1;
            }
        }
        for (int a = 0; a < 5; a++) for (int b = 5; b < 10; b++) {
            if (sees[a][b] && sees[b][a] && Double.isNaN(firstMutual)) firstMutual = tick*.1;
        }
        frames.add(new Frame(positions, alive, sees, actions, zones, angles));
    }

    /** Stable player-side mapping belongs to the existing five-plus-five scenario contract. */
    private Side side(int index) { return index < 5 ? scenario.aSide() : scenario.aSide() == Side.T ? Side.CT : Side.T; }

    /** Continuous distance uses game units, matching the engine geometry. */
    private static double distance(Position a, Position b) { return StrictMath.hypot(a.x()-b.x(), a.y()-b.y()); }

    /** Common CSV writer supports undefined times as blank, never artificial zeroes. */
    private static void row(Writer output, Object... values) throws IOException { output.write(Csv.row(Arrays.asList(values))); }

    /** Reduce existing event ordinals and observed frames, emitting raw diagnostic relationships. */
    void write(EventStream stream, Writer rounds, Writer deathsOut, Writer combat, Writer actions) throws IOException {
        int[] targets = new int[10]; Arrays.fill(targets, -1);
        boolean[] fired = new boolean[10], living = new boolean[10]; Arrays.fill(living, true);
        List<Death> deaths = new ArrayList<>();
        double firstAcquire = Double.NaN, firstFire = Double.NaN;
        CombatActivity lastFire = null;
        int ordinal = 0;
        for (Event event : stream.events()) {
            if (event instanceof CombatActivity activity) {
                int a = activity.player().value()-1, b = activity.target().value()-1;
                double time = activity.tickIndex()*.1+activity.offsetMs()/1000;
                Frame f = frames.get(Math.min(activity.tickIndex(),frames.size()-1));
                if (activity.kind() == CombatActivity.Kind.ACQUIRED) {
                    targets[a] = b; fired[a] = false;
                    if (Double.isNaN(firstAcquire)) firstAcquire = time;
                } else if (activity.kind() == CombatActivity.Kind.FIRED) {
                    fired[a] = true; lastFire = activity;
                    if (Double.isNaN(firstFire)) firstFire = time;
                } else { targets[a] = -1; fired[a] = false; }
                row(combat,seed,ordinal,activity.tickIndex(),time,activity.kind(),a+1,b+1,side(a),
                        distance(f.positions[a],f.positions[b]),f.actions[a],f.zones[a],f.zones[b],
                        f.positions[a].x(),f.positions[a].y(),f.positions[b].x(),f.positions[b].y(),
                        f.sees[b][a],f.facing[a],f.facing[b]);
            } else if (event instanceof Kill kill) {
                if (lastFire == null || !lastFire.player().equals(kill.killer()) || !lastFire.target().equals(kill.victim())
                        || lastFire.tickIndex() != kill.tickIndex()) throw new IllegalStateException("Kill has no matching firing quantum");
                int a = kill.killer().value()-1,b = kill.victim().value()-1;
                living[b] = false;
                Frame f = frames.get(kill.tickIndex());
                int exposed = 0, supporting = 0;
                double nearest = Double.POSITIVE_INFINITY;
                for (int p = 0; p < 10; p++) if (living[p] && p/5 == b/5) {
                    if (f.sees[p][a]) exposed++;
                    if (targets[p] == a) supporting++;
                    nearest = Math.min(nearest,distance(f.positions[p],f.positions[b]));
                }
                deaths.add(new Death(kill,kill.tickIndex()*.1+lastFire.offsetMs()/1000,f,targets.clone(),fired.clone(),
                        exposed,supporting,nearest,ordinal));
            }
            ordinal++;
        }
        for (int tick = 0; tick < frames.size(); tick++) {
            Frame f = frames.get(tick);
            for (int p = 0; p < 10; p++) if (f.alive[p] && (tick == 0 || !f.actions[p].equals(frames.get(tick-1).actions[p])))
                row(actions,seed,tick,p+1,side(p),f.actions[p],f.zones[p],f.positions[p].x(),f.positions[p].y());
        }
        for (Death death : deaths) {
            Kill k = death.event;
            int killer = k.killer().value()-1, victim = k.victim().value()-1;
            Death revenge = null;
            for (Death next : deaths) if (next.ordinal > death.ordinal && next.event.victim().equals(k.killer())
                    && (next.event.killer().value()-1)/5 == victim/5 && next.event.tickIndex()-k.tickIndex() <= 50) {
                revenge = next; break;
            }
            int trader = revenge == null ? -1 : revenge.event.killer().value()-1;
            int elapsedTicks = revenge == null ? Integer.MAX_VALUE : revenge.event.tickIndex()-k.tickIndex();
            boolean tradeAction = false;
            double visibleFraction = Double.NaN, moved = Double.NaN;
            if (revenge != null) {
                int exposedTicks = 0, observedTicks = 0;
                // Subsequent ticks only: the death's own pre-combat sample is not post-kill behavior.
                for (int tick = k.tickIndex()+1; tick <= revenge.event.tickIndex(); tick++) {
                    Frame f = frames.get(tick);
                    if (f.actions[trader].startsWith("Trade[")) tradeAction = true;
                    if (f.alive[killer]) {
                        observedTicks++;
                        for (int p = 0; p < 10; p++) if (f.alive[p] && p/5 == victim/5 && f.sees[p][killer]) { exposedTicks++; break; }
                    }
                }
                if (observedTicks > 0) visibleFraction = exposedTicks/(double)observedTicks;
                moved = distance(death.frame.positions[killer],revenge.frame.positions[killer]);
            }
            row(deathsOut,seed,death.ordinal,k.tickIndex(),death.seconds,k.killer().value(),side(killer),k.victim().value(),side(victim),
                    distance(death.frame.positions[killer],death.frame.positions[victim]),death.frame.actions[killer],death.frame.actions[victim],
                    death.exposed,death.supporting,death.nearestMate,elapsedTicks <= 20,elapsedTicks <= 30,elapsedTicks <= 50,
                    revenge == null ? null : trader+1,revenge == null ? null : elapsedTicks*.1,
                    revenge == null ? null : revenge.seconds-death.seconds,
                    revenge == null ? null : death.targets[trader] == killer,
                    revenge == null ? null : death.targets[trader] == killer && death.fired[trader],
                    revenge == null ? null : death.frame.actions[trader].startsWith("Trade["),tradeAction,
                    revenge == null ? null : death.frame.sees[trader][killer],
                    revenge == null ? null : distance(death.frame.positions[trader],death.frame.positions[victim]),
                    visibleFraction,moved,death.frame.positions[killer].x(),death.frame.positions[killer].y(),
                    death.frame.positions[victim].x(),death.frame.positions[victim].y());
        }
        var ended = (RoundEnded)stream.events().getLast();
        Death opening = deaths.isEmpty() ? null : deaths.getFirst();
        row(rounds,seed,stream.contentHash(),ended.outcome().winner(),ended.tickIndex()*.1,firstLos,firstDirected,firstMutual,
                firstObserver == 0 ? null : firstObserver, firstTarget == 0 ? null : firstTarget,
                firstAcquire,firstFire,opening == null ? null : opening.event.tickIndex()*.1,
                opening == null ? null : opening.seconds,opening == null ? null : opening.event.killer().value(),
                opening == null ? null : opening.event.victim().value());
    }
}
