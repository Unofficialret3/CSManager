package io.github.unofficialret3.cssim.manager.career;
import io.github.unofficialret3.cssim.batch.*;
import io.github.unofficialret3.cssim.manager.data.*;
import io.github.unofficialret3.cssim.manager.development.DevelopmentRulesJson;
import io.github.unofficialret3.cssim.manager.match.*;
import io.github.unofficialret3.cssim.manager.season.*;
import io.github.unofficialret3.cssim.manager.transfer.AiRosterPlanner;
import io.github.unofficialret3.cssim.manager.world.*;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.function.Consumer;
/** Headless multi-season career with real engine series, AI market rounds and the same coordinator as the UI.
 * A world that cannot be financed ends with its reason; no money, players or results are invented. */
public final class CareerRunner {
    /** Why and when a career ended early.
     * @param season one-based season
     * @param week local week
     * @param reason the first unfinanceable or unplayable condition
     */
    public record Collapse(int season,int week,String reason) { }
    /** Outcome of a run.
     * @param career final state
     * @param report canonical evidence including finished seasons
     */
    public record Result(CareerState career,CareerReport report) { }
    /** Plays one prepared series and returns its terminal result; the product always uses {@link #engine()}. */
    @FunctionalInterface public interface SeriesPlayer {
        /** Plays a frozen series.
         * @param prepared frozen snapshot of the next official series
         * @return the official terminal result
         * @throws IllegalArgumentException if the series cannot be completed
         */
        CompletedSeries play(PreparedMatch prepared);
        /** Gives a player the chance to start simulating upcoming series ahead of time. It is called before every series and must never change a result:
         * whatever it prepares has to be used only if the series' snapshot turns out identical.
         * @param season current official season
         * @param content loaded engine content
         */
        default void prefetch(SeasonState season,MatchInputs content) { }
    }
    /** The real engine on several threads: series that are ready at the same time are simulated in parallel but consumed strictly in the canonical order, so the career is byte-identical to a sequential run.
     * @param threads simulation threads, at least one
     * @return a player that must be closed when the run is over
     */
    public static ParallelSeries parallel(int threads) { return new ParallelSeries(engine(),threads); }
    /** The real engine: every series is simulated tick by tick from its frozen snapshot and seed.
     * @return a player that runs the engine to the end of the series
     */
    public static SeriesPlayer engine() {
        return prepared->{
            var session=new MatchSession(prepared.inputs(),prepared.seed());int calls=0;
            while(!session.engine().isFinished()) { session.advance(1000,true);if(++calls>prepared.inputs().setup().format().maxTicksPerSeries()+100)throw new IllegalArgumentException("Series execution guard: "+prepared.fixtureId().value()); }
            if(session.engine().isAborted())throw new IllegalArgumentException("Official series aborted; no winner/ranking committed: "+prepared.fixtureId().value());
            return ManagerMatchAdapter.complete(prepared,session);
        };
    }
    /** Utility class. */
    private CareerRunner() { }
    /** Runs a headless career for a number of seasons.
     * @param seed world seed
     * @param rules frozen prototype rules, including the money card
     * @param content loaded engine pool; its format must match the rules
     * @param seasons number of seasons to play, at least one
     * @param progress read-only observer of every official result
     * @return final state and canonical report
     * @throws NullPointerException if an argument is null
     * @throws IllegalArgumentException if the format disagrees with the rules or seasons is below one
     * @throws IllegalStateException if bundled rules are unreadable or an engine series aborts
     */
    public static Result run(long seed,PrototypeRules rules,MatchInputs content,int seasons,Consumer<CompletedSeries> progress) { return run(seed,rules,content,seasons,progress,c->c); }
    /** Runs a headless career with a scripted market step at every transfer window, for acceptance scenarios.
     * The hook sees the career in the window before the AI round and returns it after its own legal career commands only.
     * @param seed world seed
     * @param rules frozen prototype rules, including the money card
     * @param content loaded engine pool; its format must match the rules
     * @param seasons number of seasons to play, at least one
     * @param progress read-only observer of every official result
     * @param windowHook scripted market actions applied through the career coordinator in each window
     * @return final state and canonical report
     * @throws NullPointerException if an argument is null
     * @throws IllegalArgumentException if the format disagrees with the rules or seasons is below one
     * @throws IllegalStateException if bundled rules are unreadable or an engine series aborts
     */
    public static Result run(long seed,PrototypeRules rules,MatchInputs content,int seasons,Consumer<CompletedSeries> progress,java.util.function.UnaryOperator<CareerState> windowHook) { return run(seed,rules,content,seasons,progress,windowHook,engine()); }
    /** Runs a headless career with a chosen series player; tests use a fast deterministic stand-in where the engine is not the subject.
     * @param seed world seed
     * @param rules frozen prototype rules, including the money card
     * @param content loaded engine pool; its format must match the rules
     * @param seasons number of seasons to play, at least one
     * @param progress read-only observer of every official result
     * @param windowHook scripted market actions applied through the career coordinator in each window
     * @param player plays each prepared series
     * @return final state and canonical report
     * @throws NullPointerException if an argument is null
     * @throws IllegalArgumentException if the format disagrees with the rules or seasons is below one
     * @throws IllegalStateException if bundled rules are unreadable or a series aborts
     */
    public static Result run(long seed,PrototypeRules rules,MatchInputs content,int seasons,Consumer<CompletedSeries> progress,java.util.function.UnaryOperator<CareerState> windowHook,SeriesPlayer player) {
        Objects.requireNonNull(progress);Objects.requireNonNull(player);Objects.requireNonNull(rules);Objects.requireNonNull(content);Objects.requireNonNull(windowHook);
        if(seasons<1||content.setup().format().bestOf()!=rules.bestOf())throw new IllegalArgumentException("Invalid seasons or content format");
        var maps=content.setup().mapPool().stream().map(m->m.map().mapId().value()).toList();CareerState career;
        try { career=CareerState.initial(seed,rules,Optional.empty(),DevelopmentRulesJson.bundled(),maps); } catch(IOException failure) { throw new IllegalStateException("Cannot read bundled development rules",failure); }
        return play(career,content,seasons,progress,windowHook,(label,c)->{ },false,player);
    }
    /** Receives the career at stable boundaries of a headless run, e.g. to save it. */
    @FunctionalInterface public interface Checkpoint {
        /** Called at a stable boundary.
         * @param label {@code series:<fixture>} after each official result, {@code window-start:<n>} when season n is over and the scripted window actions have not run,
         *              {@code window-after-hook:<n>} right after those actions and before the AI round
         * @param career stable career
         */
        void at(String label,CareerState career);
    }
    /** Continues a headless career from a stable state, e.g. one loaded from a savegame, exactly as an uninterrupted run would have gone on.
     * @param career stable career at a series boundary, a report boundary or in a transfer window
     * @param content loaded engine content it was played with
     * @param seasons last season to play (inclusive)
     * @param progress read-only observer of every official result played from now on
     * @param windowHook scripted market actions applied once in each window
     * @param checkpoint receives stable states while playing
     * @param windowHandled true if the career was saved in a window after the scripted actions already ran (label {@code window-after-hook})
     * @return final state and canonical report
     * @throws NullPointerException if an argument is null
     * @throws IllegalArgumentException if the content format disagrees with the career
     * @throws IllegalStateException if an engine series aborts
     */
    public static Result resume(CareerState career,MatchInputs content,int seasons,Consumer<CompletedSeries> progress,java.util.function.UnaryOperator<CareerState> windowHook,Checkpoint checkpoint,boolean windowHandled) {
        Objects.requireNonNull(career);Objects.requireNonNull(checkpoint);
        if(content.setup().format().bestOf()!=career.season().rules().bestOf())throw new IllegalArgumentException("Content format differs from the career's rules");
        return play(career,content,seasons,progress,windowHook,checkpoint,windowHandled,engine());
    }
    /** Continues a headless career like {@link #resume(CareerState,MatchInputs,int,Consumer,java.util.function.UnaryOperator,Checkpoint,boolean)} with a chosen series player.
     * @param career stable career at a series boundary, a report boundary or in a transfer window
     * @param content loaded engine content it was played with
     * @param seasons last season to play (inclusive)
     * @param progress read-only observer of every official result played from now on
     * @param windowHook scripted market actions applied once in each window
     * @param checkpoint receives stable states while playing
     * @param windowHandled true if the career was saved in a window after the scripted actions already ran
     * @param player plays each prepared series
     * @return final state and canonical report
     * @throws NullPointerException if an argument is null
     * @throws IllegalArgumentException if the content format disagrees with the career
     */
    public static Result resume(CareerState career,MatchInputs content,int seasons,Consumer<CompletedSeries> progress,java.util.function.UnaryOperator<CareerState> windowHook,Checkpoint checkpoint,boolean windowHandled,SeriesPlayer player) {
        Objects.requireNonNull(career);Objects.requireNonNull(checkpoint);Objects.requireNonNull(player);
        if(content.setup().format().bestOf()!=career.season().rules().bestOf())throw new IllegalArgumentException("Content format differs from the career's rules");
        return play(career,content,seasons,progress,windowHook,checkpoint,windowHandled,player);
    }
    /** Shared season loop of fresh and resumed runs. */
    private static Result play(CareerState career,MatchInputs content,int seasons,Consumer<CompletedSeries> progress,java.util.function.UnaryOperator<CareerState> windowHook,Checkpoint checkpoint,boolean windowHandled,SeriesPlayer player) {
        Optional<Collapse> collapse=Optional.empty();var finished=new ArrayList<SeasonReport>();
        try {
            for(int season=career.clock().seasonIndex();season<=seasons;season++) {
                while(career.phase()!=CareerPhase.TRANSFER_WINDOW&&career.phase()!=CareerPhase.GAME_OVER) {
                    var s=career.season();
                    if(s.phase()==SeasonPhase.TOURNAMENT_REPORT) {
                        career=AiRosterPlanner.round(career);
                        if(s.rules().largeWorld())career=AiRosterPlanner.settle(career);
                        career=CareerCoordinator.apply(career,new CareerCommand.ApplySeason("c-week-"+s.absoluteWeek(),career.revision(),new SeasonCommand.NextWeek("week-"+s.absoluteWeek(),career.season().revision())));
                    } else if(s.phase()==SeasonPhase.MATCH_PENDING) {
                        player.prefetch(career.season(),content);career=playNext(career,content,progress,player);
                        checkpoint.at("series:"+career.season().results().getLast().fixtureId().value(),career);
                    } else throw new IllegalStateException("Unexpected phase "+s.phase());
                }
                if(career.phase()==CareerPhase.GAME_OVER)throw new IllegalStateException("Game over: "+career.season().finance().gameOver().orElse("unknown"));
                if(!windowHandled) { checkpoint.at("window-start:"+season,career);career=windowHook.apply(career);checkpoint.at("window-after-hook:"+season,career); }
                windowHandled=false;
                if(season<seasons) {
                    career=AiRosterPlanner.round(career);
                    career=CareerCoordinator.apply(career,new CareerCommand.StartNextSeason("c-season-"+(season+1),career.revision()));
                    career=AiRosterPlanner.settle(career);
                }
            }
        } catch(IllegalStateException failure) {
            collapse=Optional.of(new Collapse(career.clock().seasonIndex(),career.clock().weekInSeason(),String.valueOf(failure.getMessage())));
        }
        finished.addAll(career.archive());
        if(career.season().phase()==SeasonPhase.SEASON_FINISHED)finished.add(new SeasonReport(career.season()));
        return new Result(career,new CareerReport(career,finished,collapse));
    }
    /** Plays the next official series through the real engine and publishes its single result. */
    private static CareerState playNext(CareerState career,MatchInputs content,Consumer<CompletedSeries> progress,SeriesPlayer player) {
        var s=career.season();var fixture=s.nextFixture().orElseThrow();
        for(var club:List.of(fixture.clubA().orElseThrow(),fixture.clubB().orElseThrow()))
            if(!career.rosterReady(club))throw new IllegalStateException("Club "+club.value()+" cannot field five entitled players in season "+career.clock().seasonIndex()+" week "+career.clock().weekInSeason());
        var prepared=ManagerMatchAdapter.prepare(s.world(),s.development(),fixture,s.controlledClub(),content,s.revision());
        career=CareerCoordinator.apply(career,new CareerCommand.ApplySeason("c-begin-"+fixture.id().value(),career.revision(),new SeasonCommand.BeginMatch("begin-"+fixture.id().value(),s.revision(),prepared)));
        var result=player.play(prepared);progress.accept(result);
        if(s.rules().largeWorld()&&s.controlledClub().filter(c->c.equals(prepared.clubA())||c.equals(prepared.clubB())).isEmpty())result=result.compact();
        return CareerCoordinator.apply(career,new CareerCommand.ApplySeason("c-finish-"+fixture.id().value(),career.revision(),new SeasonCommand.FinishMatch("finish-"+fixture.id().value(),career.season().revision(),result)));
    }
    /** Runs the career CLI used by {@code SeasonRunner --seasons N}.
     * @param seed world seed
     * @param seasons number of seasons
     * @param out fresh output directory
     * @param rules frozen prototype rules
     * @param content engine pool
     * @throws IOException if output cannot be written
     */
    public static void execute(long seed,int seasons,Path out,PrototypeRules rules,MatchInputs content) throws IOException {
        long start=System.nanoTime();int[] count={0};
        var result=run(seed,rules,content,seasons,r->System.out.println("Series "+(++count[0])+": "+r.fixtureId().value()+" winner="+r.winner().value()+" maps="+r.scoreA()+":"+r.scoreB()));
        result.report().write(out);long done=System.nanoTime();
        long peakHeap=0;for(var pool:java.lang.management.ManagementFactory.getMemoryPoolMXBeans())if(pool.getType()==java.lang.management.MemoryType.HEAP&&pool.getPeakUsage()!=null)peakHeap+=pool.getPeakUsage().getUsed();
        var timing=new LinkedHashMap<String,Object>();timing.put("java",System.getProperty("java.version"));timing.put("os",System.getProperty("os.name"));timing.put("simulationSeconds",(done-start)/1e9);timing.put("peakHeapBytesSumOfPools",peakHeap);
        timing.put("series",count[0]);timing.put("summaryBytes",Files.size(out.resolve("career-summary.json")));
        Files.writeString(out.resolve("timing.json"),io.github.unofficialret3.cssim.engine.data.JsonWriter.write(timing)+"\n");
        System.out.println(result.report().collapse().map(c->"Career ended early in season "+c.season()+" week "+c.week()+": "+c.reason()).orElse("Completed "+seasons+" seasons"));
    }
}
