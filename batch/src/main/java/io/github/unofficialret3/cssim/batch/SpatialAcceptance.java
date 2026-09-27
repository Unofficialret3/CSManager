package io.github.unofficialret3.cssim.batch;

import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.data.JsonWriter;
import java.lang.management.ManagementFactory;
import java.nio.file.*;
import java.util.*;

/** Fixed full-match spatial benchmark. Timing and retained evidence stay outside engine. */
public final class SpatialAcceptance {
    /** Command entry point only. */
    private SpatialAcceptance() { }

    /** Measures cold content loading, then warm full BO1s on each map and one BO3.
     * Each fixture is warmed once and repeated with identical setup/seed. Run under
     * {@code /usr/bin/time -l} on macOS (or {@code -v} on Linux) to retain process peak RSS.
     * Timing excludes evidence serialization; CPU is process CPU, including GC workers.
     * @param args fresh output directory and optional repeat count (default three)
     * @throws Exception if content/output is invalid or a fixture aborts/diverges
     */
    public static void main(String[] args) throws Exception {
        if (args.length < 1 || args.length > 2) throw new IllegalArgumentException("OUT [REPEATS]");
        Path out = Path.of(args[0]);
        int repeats = args.length == 2 ? Integer.parseInt(args[1]) : 3;
        if (repeats < 1 || repeats > 20 || Files.exists(out)) throw new IllegalArgumentException("Fresh OUT and 1..20 repeats required");
        Files.createDirectories(out);
        long wall = System.nanoTime(), cpu = cpu();
        var inputs = MatchInputs.load("", 1);
        var protocol = new TreeMap<String,Object>();
        protocol.put("schemaVersion", 1); protocol.put("coldLoadWallNanos", System.nanoTime()-wall);
        protocol.put("coldLoadCpuNanos", cpu()-cpu); protocol.put("repeats", repeats);
        protocol.put("warmupsPerFixture", 1); protocol.put("firstSeed", 210100);
        protocol.put("java", System.getProperty("java.runtime.version"));
        protocol.put("os", System.getProperty("os.name")+" "+System.getProperty("os.arch"));
        protocol.put("jvmArguments", ManagementFactory.getRuntimeMXBean().getInputArguments());
        protocol.put("rss", "Use retained external time output; heap peak is not RSS");
        Files.writeString(out.resolve("protocol.json"), JsonWriter.write(protocol)+"\n");
        var rows = new ArrayList<Map<String,Object>>();
        for (int index = 0; index < 8; index++) {
            long seed = 210100L+index;
            String name = index < 7 ? "Map"+(index+1)+"-BO1" : "active-BO3";
            var warmup = fixture(inputs,index,seed); finish(warmup);
            String expected = warmup.engine().state().eventStream().contentHash();
            for (int repeat = 0; repeat < repeats; repeat++) {
                wall = System.nanoTime(); cpu = cpu();
                var session = fixture(inputs,index,seed); finish(session);
                long cpuNanos = cpu()-cpu, wallNanos = System.nanoTime()-wall;
                var engine = session.engine();
                String hash = engine.state().eventStream().contentHash();
                var row = new TreeMap<String,Object>();
                row.put("fixture",name); row.put("seed",seed); row.put("repeat",repeat);
                row.put("wallNanos",wallNanos); row.put("cpuNanos",cpuNanos);
                row.put("ticks",engine.state().tickIndex());
                row.put("rounds",engine.state().eventStream().events().stream().filter(e->e instanceof RoundEnded).count());
                row.put("eventHash",hash); row.put("completed",engine.isFinished()&&!engine.isAborted());
                row.put("maps",engine.seriesMapOrder().stream().map(m->m.value()).toList());
                row.put("heapPoolPeakBytes",ManagementFactory.getMemoryPoolMXBeans().stream()
                        .filter(p->p.getType()==java.lang.management.MemoryType.HEAP).mapToLong(p->p.getPeakUsage().getUsed()).sum());
                rows.add(row);
                Files.writeString(out.resolve("measurements.json"),JsonWriter.write(rows)+"\n");
                if (!expected.equals(hash)) throw new IllegalStateException("Warm repeat diverged: "+name);
                if (repeat==0) Files.writeString(out.resolve(name+".replay.json"),session.saveReplay()+"\n");
                System.out.println(name+" repeat="+repeat+" ticks="+engine.state().tickIndex()+" wallMs="+wallNanos/1_000_000+" hash="+hash);
                if (engine.isAborted()) throw new IllegalStateException("Safety abort: "+name);
            }
        }
    }

    /** Declared shared preference retains the named map through BO1 bans. Package
     * visibility lets contract tests exercise the exact benchmark fixture.
     */
    static MatchSession fixture(MatchInputs inputs, int index, long seed) {
        if (index < 0 || index > 7) throw new IllegalArgumentException("Fixture index must be 0..7");
        if (index == 7) {
            var s=inputs.setup(); var f=s.format();
            inputs=inputs.withSetup(new FullMatchSetup(s.teamA(),s.teamB(),s.mapPool(),
                    new MatchFormat(3,f.regulationRoundsPerHalf(),f.overtimeRoundsPerHalf(),f.maxRoundsPerMap(),f.maxTicksPerSeries())));
            return new MatchSession(inputs,seed);
        }
        var map=inputs.setup().mapPool().get(index).map().mapId();
        return new MatchSession(inputs,seed,Map.of(inputs.setup().teamA().id(),List.of(map),inputs.setup().teamB().id(),List.of(map)));
    }

    /** Background benchmarks retain only engine events required for canonical replay. */
    private static void finish(MatchSession session) {
        while (!session.engine().isFinished()) session.advance(2000,true);
    }

    /** Unsupported process CPU reporting fails explicitly instead of reporting invented zeroes. */
    private static long cpu() {
        long value=((com.sun.management.OperatingSystemMXBean)ManagementFactory.getOperatingSystemMXBean()).getProcessCpuTime();
        if(value<0) throw new IllegalStateException("Process CPU time unavailable");
        return value;
    }
}
