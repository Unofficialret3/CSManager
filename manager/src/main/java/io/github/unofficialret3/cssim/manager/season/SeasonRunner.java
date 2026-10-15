package io.github.unofficialret3.cssim.manager.season;
import io.github.unofficialret3.cssim.manager.data.*;
import io.github.unofficialret3.cssim.manager.match.*;
import io.github.unofficialret3.cssim.manager.development.*;
import io.github.unofficialret3.cssim.batch.*;
import java.nio.file.*;
import java.io.IOException;
import java.util.*;
import java.util.function.Consumer;
/** Headless official month runner using one real engine series per fixture. */
public final class SeasonRunner {
    /** CLI/utility only; instances have no state. */
    private SeasonRunner() { }
    /** Runs all four tournaments serially using real match recommendations.
     * @param seed world seed
     * @param rules frozen prototype rules
     * @param content loaded engine pool and rules
     * @return complete canonical report
     * @throws NullPointerException if input is null
     * @throws IllegalArgumentException if format disagrees with prototype rules
     * @throws IllegalStateException if bundled development rules are unavailable or any series aborts; no official result is manufactured
     */
    public static SeasonReport run(long seed,PrototypeRules rules,MatchInputs content) { return run(seed,rules,content,ignored->{ }); }
    /** Wall-clock diagnostics of one run, measured here in the manager and never inside the engine or the canonical output. */
    public static final class Timing {
        /** Creates an empty collector. */
        public Timing() { }
        /** Wall nanoseconds of each series' engine simulation in completion order. */
        public final List<Long> engineSeriesNanos=new ArrayList<>();
        /** Wall nanoseconds spent outside the engine loop: snapshot preparation, coordinator, finance, ranking, completion. */
        public long worldLogicNanos;
    }
    /** Runs a month with an observer invoked after each atomic official result.
     * @param seed world seed
     * @param rules frozen prototype rules
     * @param content loaded engine pool and rules
     * @param progress read-only result observer
     * @return completed report
     * @throws NullPointerException if input is null
     * @throws IllegalArgumentException if format disagrees with prototype rules
     * @throws IllegalStateException if bundled development rules are unavailable, or an engine series aborts or exceeds its execution guard
     */
    public static SeasonReport run(long seed,PrototypeRules rules,MatchInputs content,Consumer<CompletedSeries> progress) { return run(seed,rules,content,progress,new Timing()); }
    /** Runs a month and records engine versus world-logic wall time.
     * @param seed world seed
     * @param rules frozen prototype rules
     * @param content loaded engine pool and rules
     * @param progress read-only result observer
     * @param timing diagnostic collector
     * @return completed report
     * @throws NullPointerException if input is null
     * @throws IllegalArgumentException if format disagrees with prototype rules
     * @throws IllegalStateException if bundled development rules are unavailable, or an engine series aborts or exceeds its execution guard
     */
    public static SeasonReport run(long seed,PrototypeRules rules,MatchInputs content,Consumer<CompletedSeries> progress,Timing timing) {
        Objects.requireNonNull(progress);Objects.requireNonNull(timing);Objects.requireNonNull(content);Objects.requireNonNull(rules);
        if(content.setup().format().bestOf()!=rules.bestOf())throw new IllegalArgumentException("Content format differs from rules");
        DevelopmentRules developmentRules;
        try {developmentRules=DevelopmentRulesJson.bundled();}catch(IOException failure){throw new IllegalStateException("Cannot read bundled development rules",failure);}
        var maps=content.setup().mapPool().stream().map(m->m.map().mapId().value()).toList();
        var state=SeasonState.initial(seed,rules,Optional.empty(),false,developmentRules,maps);
        while(state.phase()!=SeasonPhase.SEASON_FINISHED) {
            long iterationStart=System.nanoTime();
            if(state.phase()==SeasonPhase.TOURNAMENT_REPORT) { state=SeasonCoordinator.apply(state,new SeasonCommand.NextWeek("week-"+(state.week()+1),state.revision()));timing.worldLogicNanos+=System.nanoTime()-iterationStart;continue; }
            var fixture=state.nextFixture().orElseThrow();var prepared=ManagerMatchAdapter.prepare(state.world(),state.development(),fixture,state.controlledClub(),content,state.revision());
            state=SeasonCoordinator.apply(state,new SeasonCommand.BeginMatch("begin-"+fixture.id().value(),state.revision(),prepared));
            long engineStart=System.nanoTime();var session=new MatchSession(prepared.inputs(),fixture.seed());int calls=0;
            while(!session.engine().isFinished()) { session.advance(1000,true);if(++calls>prepared.inputs().setup().format().maxTicksPerSeries()+100)throw new IllegalStateException("Series execution guard: "+fixture.id().value()); }
            long engineNanos=System.nanoTime()-engineStart;timing.engineSeriesNanos.add(engineNanos);
            if(session.engine().isAborted())throw new IllegalStateException("Official series aborted; no winner/ranking committed: "+fixture.id().value());
            var result=ManagerMatchAdapter.complete(prepared,session);state=MatchCompletion.apply(state,prepared,result);progress.accept(result);timing.worldLogicNanos+=System.nanoTime()-iterationStart-engineNanos;
        }
        return new SeasonReport(state);
    }
    /** Replays the retained first and last official series against their original frozen inputs.
     * Reads files written by {@link SeasonReport#write(Path)} and verifies their unchanged bytes,
     * final event identities and series scores. Playback never settles another official result.
     * @param report original completed month, retaining its BeginMatch snapshots
     * @param directory retained month artifact directory
     * @return immutable fixture IDs verified in first/last order
     * @throws NullPointerException if an argument is null
     * @throws IOException if a retained replay cannot be read
     * @throws IllegalArgumentException if replay bytes, content or terminal identities differ
     * @throws IllegalStateException if an original snapshot is absent or playback exceeds its guard
     */
    public static List<String> verifyBoundaryReplays(SeasonReport report,Path directory) throws IOException {
        Objects.requireNonNull(report);Objects.requireNonNull(directory);var verified=new ArrayList<String>();
        for(var result:List.of(report.state().results().getFirst(),report.state().results().getLast())) {
            var prepared=report.state().commands().stream().filter(c->c instanceof SeasonCommand.BeginMatch b&&b.match().fixtureId().equals(result.fixtureId()))
                    .map(c->((SeasonCommand.BeginMatch)c).match()).findFirst().orElseThrow(()->new IllegalStateException("Missing original frozen input"));
            String retained=Files.readString(directory.resolve("series").resolve(result.fixtureId().value()).resolve("replay.json"));
            if(!retained.equals(result.replayJson()+"\n"))throw new IllegalArgumentException("Retained replay bytes differ: "+result.fixtureId().value());
            var replay=MatchSession.replay(prepared.inputs(),retained);int calls=0;
            while(!replay.engine().isFinished()) {replay.advance(1000,true);if(++calls>prepared.inputs().setup().format().maxTicksPerSeries()+100)throw new IllegalStateException("Replay execution guard");}
            var engine=replay.engine();
            if(engine.isAborted()||!engine.state().eventStream().contentHash().equals(result.eventHash())
                    ||engine.seriesScore().wins(prepared.inputs().setup().teamA().id())!=result.scoreA()
                    ||engine.seriesScore().wins(prepared.inputs().setup().teamB().id())!=result.scoreB())
                throw new IllegalArgumentException("Retained replay terminal identity differs: "+result.fixtureId().value());
            verified.add(result.fixtureId().value());System.out.println("Retained replay verified: "+result.fixtureId().value()+" eventHash="+result.eventHash());
        }
        return List.copyOf(verified);
    }
    /** CLI: --seed, --out, optional --rules, --config, --verify-replays true and --seasons N (multi-season career); active Map1-Map7 by default.
     * @param args paired option/value arguments
     * @throws IOException if rules/content/output are unavailable or output already exists
     * @throws IllegalArgumentException if options or values are invalid
     * @throws IllegalStateException if an official series aborts
     */
    public static void main(String[] args) throws IOException {
        var options=new LinkedHashMap<String,String>();
        for(int i=0;i<args.length;i+=2) {
            if(i+1>=args.length||!List.of("--seed","--out","--rules","--config","--verify-replays","--seasons").contains(args[i])||options.put(args[i],args[i+1])!=null)throw new IllegalArgumentException("Usage: --seed N --out DIRECTORY [--rules JSON] [--config POOL] [--verify-replays true] [--seasons N]");
        }
        if(!options.containsKey("--out"))throw new IllegalArgumentException("--out is required");
        if(options.containsKey("--verify-replays")&&!List.of("true","false").contains(options.get("--verify-replays")))throw new IllegalArgumentException("--verify-replays expects true or false");
        Path output=Path.of(options.get("--out")).toAbsolutePath();if(Files.exists(output))throw new IOException("Output already exists: "+output);
        var rules=options.containsKey("--rules")?PrototypeRulesJson.read(Files.readString(Path.of(options.get("--rules")))):PrototypeRulesJson.bundled();
        if(options.containsKey("--seasons")) {
            int seasons=Integer.parseInt(options.get("--seasons"));if(seasons<1)throw new IllegalArgumentException("--seasons must be at least 1");
            if(options.containsKey("--verify-replays"))throw new IllegalArgumentException("--verify-replays applies to a single month");
            io.github.unofficialret3.cssim.manager.career.CareerRunner.execute(Long.parseLong(options.getOrDefault("--seed","42")),seasons,output,rules,MatchInputs.load(options.getOrDefault("--config",""),rules.bestOf()));return;
        }
        long seed=Long.parseLong(options.getOrDefault("--seed","42"));long start=System.nanoTime();var inputs=MatchInputs.load(options.getOrDefault("--config",""),rules.bestOf());long loaded=System.nanoTime();
        int[] count={0};var measured=new Timing();var report=run(seed,rules,inputs,r->System.out.println("Series "+(++count[0])+"/28: "+r.fixtureId().value()+" winner="+r.winner().value()+" maps="+r.scoreA()+":"+r.scoreB()),measured);long simulated=System.nanoTime();report.write(output);long written=System.nanoTime();
        // Wall time is diagnostic only, outside engine and outside canonical artifacts.
        var timing=new LinkedHashMap<String,Object>();timing.put("java",System.getProperty("java.version"));timing.put("os",System.getProperty("os.name"));timing.put("arch",System.getProperty("os.arch"));timing.put("availableProcessors",Runtime.getRuntime().availableProcessors());timing.put("contentLoadSeconds",(loaded-start)/1e9);timing.put("simulationSeconds",(simulated-loaded)/1e9);timing.put("outputSeconds",(written-simulated)/1e9);
        var sorted=measured.engineSeriesNanos.stream().sorted().toList();long engineTotal=sorted.stream().mapToLong(Long::longValue).sum();
        timing.put("engineSeriesSeconds",measured.engineSeriesNanos.stream().map(n->n/1e9).toList());timing.put("engineSecondsTotal",engineTotal/1e9);timing.put("seriesSecondsMin",sorted.getFirst()/1e9);timing.put("seriesSecondsMedian",sorted.get(sorted.size()/2)/1e9);timing.put("seriesSecondsMax",sorted.getLast()/1e9);
        timing.put("worldLogicSeconds",measured.worldLogicNanos/1e9);
        long peakHeap=0;for(var pool:java.lang.management.ManagementFactory.getMemoryPoolMXBeans())if(pool.getType()==java.lang.management.MemoryType.HEAP&&pool.getPeakUsage()!=null)peakHeap+=pool.getPeakUsage().getUsed();
        timing.put("peakHeapBytesSumOfPools",peakHeap);
        if(Boolean.parseBoolean(options.getOrDefault("--verify-replays","false"))) {
            long replayStart=System.nanoTime();var verified=verifyBoundaryReplays(report,output);timing.put("boundaryReplaySeconds",(System.nanoTime()-replayStart)/1e9);
            var checks=new LinkedHashMap<String,Object>();checks.put("kind","retained first/last replay playback; no official settlement");checks.put("fixtures",verified);
            checks.put("eventHashes",List.of(report.state().results().getFirst().eventHash(),report.state().results().getLast().eventHash()));
            Files.writeString(output.resolve("replay-checks.json"),io.github.unofficialret3.cssim.engine.data.JsonWriter.write(checks)+"\n");
        }
        Files.writeString(output.resolve("timing.json"),io.github.unofficialret3.cssim.engine.data.JsonWriter.write(timing)+"\n");System.out.println("Completed 28 official series; artifacts: "+output);
    }
}
