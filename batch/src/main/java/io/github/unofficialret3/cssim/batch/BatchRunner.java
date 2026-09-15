package io.github.unofficialret3.cssim.batch;

import io.github.unofficialret3.cssim.engine.ai.AiWeights;
import io.github.unofficialret3.cssim.engine.ai.TacticalAi;
import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.map.*;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;
import java.util.function.IntConsumer;
import java.util.stream.IntStream;

/** Runs fresh independent 5v5 rounds; parallelism exists only across seeds. */
public final class BatchRunner {
    /** User-adjustable batch ceiling; interactive default is ten, not this maximum. */
    public static final int MAX_ROUNDS = 100_000;
    private BatchRunner() { }

    /**
     * Runs a batch without progress/cancellation callbacks.
     * @param scenario read-only setup
     * @param count number of independent rounds, 1–100000
     * @param seed first seed; subsequent seeds are seed+i
     * @param parallel whether to parallelize across rounds
     * @return report ordered by sample index
     * @throws IllegalArgumentException if count is invalid or the seed range overflows
     * @throws NullPointerException if scenario is null
     */
    public static BatchReport run(Scenario scenario, int count, long seed, boolean parallel) {
        return run(scenario, count, seed, parallel, ignored -> { }, () -> false);
    }

    /**
     * Runs with cooperative cancellation between rounds; each worker owns its engine/RNG.
     * @param scenario immutable input
     * @param count number of rounds
     * @param seed first seed
     * @param parallel whether to use parallelStream over seed indices
     * @param progress completed count callback, possibly called on multiple worker threads
     * @param cancelled thread-safe cancellation predicate
     * @return ordered results and deterministic sequential aggregates
     * @throws IllegalArgumentException if count is invalid or seed range overflows
     * @throws CancellationException when cancellation is requested
     * @throws NullPointerException if an argument is null
     */
    public static BatchReport run(Scenario scenario, int count, long seed, boolean parallel, IntConsumer progress, BooleanSupplier cancelled) {
        if (count < 1 || count > MAX_ROUNDS) throw new IllegalArgumentException("n must be in [1, " + MAX_ROUNDS + "]");
        if (seed > Long.MAX_VALUE - (count - 1L)) throw new IllegalArgumentException("Seed range overflows long");
        List<Integer> indices = IntStream.range(0, count).boxed().toList();
        AtomicInteger completed = new AtomicInteger();
        var stream = parallel ? indices.parallelStream() : indices.stream();
        List<RoundSample> samples = stream.map(index -> {
            if (cancelled.getAsBoolean()) throw new CancellationException("Batch cancelled");
            RoundSample sample = simulate(scenario, index, seed+index);
            progress.accept(completed.incrementAndGet());
            return sample;
        }).toList();
        if (cancelled.getAsBoolean()) throw new CancellationException("Batch cancelled");
        return Statistics.summarize(samples);
    }

    /**
     * Sweeps one skill for all team A players while holding B, positions and seeds fixed.
     * @param scenario baseline setup
     * @param skill varied skill
     * @param from first value in [0,100]
     * @param to inclusive last value in [from,100] (included even for a shorter final step)
     * @param step positive increment
     * @param count rounds per point
     * @param seed shared first seed
     * @param parallel parallelize rounds within each point
     * @param progress total completed rounds callback
     * @param cancelled cancellation predicate
     * @return sweep points in ascending attribute order
     * @throws IllegalArgumentException for invalid bounds, count or seed range
     * @throws CancellationException if cancelled
     */
    public static List<SweepPoint> sweep(Scenario scenario, Skill skill, double from, double to, double step, int count, long seed,
                                         boolean parallel, IntConsumer progress, BooleanSupplier cancelled) {
        List<SweepPoint> points = new ArrayList<>();
        for (double value : sweepValues(from, to, step)) {
            int offset = points.size()*count;
            points.add(new SweepPoint(skill, value, run(scenario.varying(skill, value), count, seed, parallel,
                    done -> progress.accept(offset+done), cancelled)));
        }
        return List.copyOf(points);
    }

    /**
     * Builds a decimal sweep without accumulated floating-point drift, including both endpoints.
     * @param from first finite value in [0,100]
     * @param to last finite value in [from,100]
     * @param step finite positive increment, at most 100
     * @return ascending values, at most 10001 points
     * @throws IllegalArgumentException if bounds are invalid or more than 10001 points are requested
     */
    public static List<Double> sweepValues(double from, double to, double step) {
        if (!Double.isFinite(from) || !Double.isFinite(to) || !Double.isFinite(step)
                || from < 0 || to > 100 || from > to || step <= 0 || step > 100)
            throw new IllegalArgumentException("Sweep needs 0 <= from <= to <= 100 and 0 < step <= 100");
        var last = java.math.BigDecimal.valueOf(to);
        var increment = java.math.BigDecimal.valueOf(step);
        List<Double> values = new ArrayList<>();
        for (var value = java.math.BigDecimal.valueOf(from); value.compareTo(last) < 0; value = value.add(increment)) {
            if (values.size() >= 10000) throw new IllegalArgumentException("Sweep exceeds 10001 points");
            values.add(value.doubleValue());
        }
        values.add(to);
        return List.copyOf(values);
    }

    /**
     * Compares two variants using the same ordered seed range and fresh RNGs in each arm.
     * @param baseline reference scenario
     * @param variant changed scenario; team A remains the comparison subject
     * @param count number of seed pairs (twice this many rounds)
     * @param seed first seed in both arms
     * @param parallel whether rounds within each arm run concurrently
     * @return paired outcomes, with differences defined as variant minus baseline
     * @throws IllegalArgumentException if count or seed range is invalid
     * @throws NullPointerException if a scenario is null
     */
    public static ComparisonReport compare(Scenario baseline, Scenario variant, int count, long seed, boolean parallel) {
        java.util.Objects.requireNonNull(baseline);
        java.util.Objects.requireNonNull(variant);
        return new ComparisonReport(run(baseline,count,seed,parallel),run(variant,count,seed,parallel));
    }

    /**
     * Runs a serial batch that hands every finished round's raw events to a sink before
     * reducing it (roadmap D6). Serial on purpose: streaming events out keeps at most one
     * round's stream alive, whereas collecting streams from parallel workers would have to
     * buffer all of them. Rounds are independent and seeds are identical, so the returned
     * report equals {@link #run(Scenario, int, long, boolean)} for the same inputs.
     *
     * @param scenario read-only setup
     * @param count number of independent rounds, 1-100000
     * @param seed first seed; subsequent seeds are seed+i
     * @param sink receives each finished round's events in index order
     * @return report ordered by sample index
     * @throws IllegalArgumentException if count is invalid or the seed range overflows
     * @throws IOException if the sink fails to persist a round
     * @throws NullPointerException if an argument is null
     */
    public static BatchReport runWithEvents(Scenario scenario, int count, long seed, RoundEventSink sink) throws IOException {
        java.util.Objects.requireNonNull(scenario);
        java.util.Objects.requireNonNull(sink);
        if (count < 1 || count > MAX_ROUNDS) throw new IllegalArgumentException("n must be in [1, " + MAX_ROUNDS + "]");
        if (seed > Long.MAX_VALUE - (count - 1L)) throw new IllegalArgumentException("Seed range overflows long");
        List<RoundSample> samples = new ArrayList<>();
        for (int index = 0; index < count; index++) {
            long actual = seed + index;
            var stream = play(scenario, actual);
            sink.accept(index, actual, stream);
            samples.add(Statistics.analyze(index, actual, scenario, stream));
        }
        return Statistics.summarize(samples);
    }

    private static RoundSample simulate(Scenario scenario, int index, long seed) {
        return Statistics.analyze(index, seed, scenario, play(scenario, seed));
    }

    private static io.github.unofficialret3.cssim.engine.core.EventStream play(Scenario scenario, long seed) {
        return play(scenario, seed, null);
    }

    /** Optional package-local observer reuses exactly the production setup and simulation path. */
    static EventStream play(Scenario scenario, long seed, EncounterTrace trace) {
        GridMap map = scenario.map();
        List<Player> players = new ArrayList<>();
        for (int team = 0; team < 2; team++) {
            Side side = team == 0 ? scenario.aSide() : (scenario.aSide() == Side.T ? Side.CT : Side.T);
            var cells = Scenario.zoneCells(map, side == Side.T ? "T_SPAWN" : "CT_SPAWN");
            Roster roster = team == 0 ? scenario.a() : scenario.b();
            for (int slot = 0; slot < 5; slot++) {
                GridPosition position = cells.get(slot*(cells.size()-1)/4);
                players.add(new Player(new PlayerId(team*5+slot+1), side, new Mover(map, map.cellCenter(position), 200), roster.players().get(slot).attributes(), roster.players().get(slot).disposition()));
            }
        }
        var engine = new Engine(new MatchSetup(map.mapId()), seed);
        engine.submit(new DummyController().decide(engine.advanceToNextDecisionPoint()));
        var rules = new RoundRules(RoundRules.DEFAULT_ROUND_TIME_TICKS, RoundRules.DEFAULT_PLANT_TICKS,
                RoundRules.DEFAULT_DEFUSE_TICKS, RoundRules.DEFAULT_BOMB_FUSE_TICKS, List.of(new ZoneId("A_SITE"), new ZoneId("B_SITE")));
        var carrier = players.stream().filter(player -> player.side() == Side.T).findFirst().orElseThrow().id();
        var round = new RoundState(rules, map, players, carrier);
        // Side-first command assignment preserves tactics when A/B labels are swapped.
        var aiPlayers = java.util.stream.Stream.concat(players.stream().filter(p -> p.side() == Side.T),
                players.stream().filter(p -> p.side() == Side.CT)).toList();
        var assignments = new java.util.LinkedHashMap<PlayerId, io.github.unofficialret3.cssim.engine.ai.RoleAssignment>();
        var catalog = Inputs.roles();
        for (int team = 0; team < 2; team++) {
            var members = (team == 0 ? scenario.a() : scenario.b()).players();
            for (int slot = 0; slot < 5; slot++) {
                var member = members.get(slot);
                if (!member.role().isBlank()) assignments.put(new PlayerId(team*5+slot+1),
                        new io.github.unofficialret3.cssim.engine.ai.RoleAssignment(catalog.require(member.role()),
                                member.zone().isBlank() ? java.util.Optional.empty() : java.util.Optional.of(new ZoneId(member.zone()))));
            }
        }
        var tactical = new TacticalAi(map, aiPlayers, new ZoneId("A_SITE"), new ZoneId("B_SITE"), scenario.aiWeights(), engine.state().rng(), assignments);
        var look = new KnowledgeBasedFacing(tactical, map, aiPlayers);
        RoundDriver driver = look;
        if (trace != null) driver = new RoundDriver() {
            @Override public void advanceOneTick(RoundState state) {
                look.advanceOneTick(state);
                trace.sample(engine.state().tickIndex(), state, tactical, look);
            }
            @Override public double facingDegrees(PlayerId id) { return look.facingDegrees(id); }
            @Override public java.util.Optional<ZoneId> attentionZone(PlayerId id) { return look.attentionZone(id); }
        };
        var simulator = new RoundSimulator(engine, round, map, List.of(new StaticSightBlocker(map)), scenario.weapons().require(scenario.weaponId()), driver);
        if (trace != null) trace.attach(simulator);
        look.attachSimulator(simulator);
        tactical.attachSimulator(simulator);
        simulator.runToCompletion();
        return engine.state().eventStream();
    }
}
