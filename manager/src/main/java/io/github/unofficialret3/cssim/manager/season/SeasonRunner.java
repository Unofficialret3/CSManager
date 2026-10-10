package io.github.unofficialret3.cssim.manager.season;
import io.github.unofficialret3.cssim.manager.data.*;
import io.github.unofficialret3.cssim.manager.match.*;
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
     * @throws IllegalStateException if any series aborts; no official result is manufactured
     */
    public static SeasonReport run(long seed,PrototypeRules rules,MatchInputs content) { return run(seed,rules,content,ignored->{ }); }
    /** Runs a month with an observer invoked after each atomic official result.
     * @param seed world seed
     * @param rules frozen prototype rules
     * @param content loaded engine pool and rules
     * @param progress read-only result observer
     * @return completed report
     * @throws NullPointerException if input is null
     * @throws IllegalArgumentException if format disagrees with prototype rules
     * @throws IllegalStateException if an engine series aborts or exceeds its execution guard
     */
    public static SeasonReport run(long seed,PrototypeRules rules,MatchInputs content,Consumer<CompletedSeries> progress) {
        Objects.requireNonNull(progress);Objects.requireNonNull(content);Objects.requireNonNull(rules);
        if(content.setup().format().bestOf()!=rules.bestOf())throw new IllegalArgumentException("Content format differs from rules");
        var state=SeasonState.initial(seed,rules,Optional.empty());
        while(state.phase()!=SeasonPhase.SEASON_FINISHED) {
            if(state.phase()==SeasonPhase.TOURNAMENT_REPORT) { state=SeasonCoordinator.apply(state,new SeasonCommand.NextWeek("week-"+(state.week()+1),state.revision()));continue; }
            var fixture=state.nextFixture().orElseThrow();var prepared=ManagerMatchAdapter.prepare(state.world(),fixture,state.controlledClub(),content,state.revision());
            state=SeasonCoordinator.apply(state,new SeasonCommand.BeginMatch("begin-"+fixture.id().value(),state.revision(),prepared));
            var session=new MatchSession(prepared.inputs(),fixture.seed());int calls=0;
            while(!session.engine().isFinished()) { session.advance(1000,true);if(++calls>prepared.inputs().setup().format().maxTicksPerSeries()+100)throw new IllegalStateException("Series execution guard: "+fixture.id().value()); }
            if(session.engine().isAborted())throw new IllegalStateException("Official series aborted; no winner/ranking committed: "+fixture.id().value());
            var result=ManagerMatchAdapter.complete(prepared,session);state=MatchCompletion.apply(state,prepared,result);progress.accept(result);
        }
        return new SeasonReport(state);
    }
    /** CLI: --seed, --out, optional --rules and --config; active Map1-Map7 by default.
     * @param args paired option/value arguments
     * @throws IOException if rules/content/output are unavailable or output already exists
     * @throws IllegalArgumentException if options or values are invalid
     * @throws IllegalStateException if an official series aborts
     */
    public static void main(String[] args) throws IOException {
        var options=new LinkedHashMap<String,String>();
        for(int i=0;i<args.length;i+=2) {
            if(i+1>=args.length||!List.of("--seed","--out","--rules","--config").contains(args[i])||options.put(args[i],args[i+1])!=null)throw new IllegalArgumentException("Usage: --seed N --out DIRECTORY [--rules JSON] [--config POOL]");
        }
        if(!options.containsKey("--out"))throw new IllegalArgumentException("--out is required");
        Path output=Path.of(options.get("--out")).toAbsolutePath();if(Files.exists(output))throw new IOException("Output already exists: "+output);
        var rules=options.containsKey("--rules")?PrototypeRulesJson.read(Files.readString(Path.of(options.get("--rules")))):PrototypeRulesJson.bundled();
        long seed=Long.parseLong(options.getOrDefault("--seed","42"));long start=System.nanoTime();var inputs=MatchInputs.load(options.getOrDefault("--config",""),rules.bestOf());long loaded=System.nanoTime();
        int[] count={0};var report=run(seed,rules,inputs,r->System.out.println("Series "+(++count[0])+"/28: "+r.fixtureId().value()+" winner="+r.winner().value()+" maps="+r.scoreA()+":"+r.scoreB()));long simulated=System.nanoTime();report.write(output);long written=System.nanoTime();
        // Wall time is diagnostic only, outside engine and outside canonical artifacts.
        var timing=new LinkedHashMap<String,Object>();timing.put("java",System.getProperty("java.version"));timing.put("os",System.getProperty("os.name"));timing.put("arch",System.getProperty("os.arch"));timing.put("availableProcessors",Runtime.getRuntime().availableProcessors());timing.put("contentLoadSeconds",(loaded-start)/1e9);timing.put("simulationSeconds",(simulated-loaded)/1e9);timing.put("outputSeconds",(written-simulated)/1e9);
        Files.writeString(output.resolve("timing.json"),io.github.unofficialret3.cssim.engine.data.JsonWriter.write(timing)+"\n");System.out.println("Completed 28 official series; artifacts: "+output);
    }
}
