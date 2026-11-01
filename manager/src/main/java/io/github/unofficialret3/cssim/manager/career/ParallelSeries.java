package io.github.unofficialret3.cssim.manager.career;
import io.github.unofficialret3.cssim.batch.MatchInputs;
import io.github.unofficialret3.cssim.manager.match.*;
import io.github.unofficialret3.cssim.manager.season.SeasonState;
import io.github.unofficialret3.cssim.manager.tournament.FixtureId;
import java.util.*;
import java.util.concurrent.*;
/** Simulates the series of a week on several threads without changing what a career looks like.
 * <p>Series that are ready at the same time are independent: each is a pure function of its frozen snapshot and its seed (the determinism rules allow parallelism across matches).
 * Before every series the caller offers the season; the ready series without the human club are prepared and handed to the pool, at most {@code window} (the larger of 32 and six per thread) of them at once.
 * The career still takes the results one by one in the canonical order. A result is used only if the snapshot of the series, rebuilt at the moment it is begun, has the same hash as the one that was simulated;
 * otherwise the series is simulated again on the spot. So a parallel run and a sequential run give the same revisions, the same journal and the same ranking.</p>
 * Not thread-safe for callers: one thread drives the career and calls {@link #prefetch} and {@link #play}. */
public final class ParallelSeries implements CareerRunner.SeriesPlayer,AutoCloseable {
    private record Pending(String snapshotHash,Future<CompletedSeries> result) { }
    private final CareerRunner.SeriesPlayer delegate;
    private final ExecutorService pool;
    private final int window;
    private final Map<FixtureId,Pending> pending=new LinkedHashMap<>();
    /** Series already handed to the runner; they are never simulated ahead again while the runner waits for them. */
    private final Set<FixtureId> taken=new LinkedHashSet<>();    private int hits,misses,stale;
    private SeasonState lastSeason;
    private MatchInputs lastContent;
    /** Creates the player.
     * @param delegate plays one series (normally the engine)
     * @param threads simulation threads, at least one
     * @throws NullPointerException if delegate is null
     * @throws IllegalArgumentException if threads is below one
     */
    public ParallelSeries(CareerRunner.SeriesPlayer delegate,int threads) {
        this.delegate=Objects.requireNonNull(delegate);if(threads<1)throw new IllegalArgumentException("At least one thread");
        this.window=Math.max(32,6*threads);
        this.pool=Executors.newFixedThreadPool(threads,r-> { var t=new Thread(r,"series-sim");t.setDaemon(true);t.setPriority(Thread.NORM_PRIORITY-2);return t; });
    }
    /** Starts simulating ready series ahead of time, up to the window; the human club's series are never prefetched because a person steers them.
     * Tournaments are independent of each other, so the next round of a tournament is found on a private copy of the tournament that already contains the results simulated so far;
     * the real season never sees those copies, and a series found this way is used later only if its snapshot hash agrees.
     * @param season current official season
     * @param content loaded engine content
     * @throws NullPointerException if an argument is null
     */
    @Override public void prefetch(SeasonState season,MatchInputs content) {
        lastSeason=season;lastContent=content;
        var human=season.controlledClub();
        for(var real:season.tournaments()) {
            if(real.isFinished()||real.week()>season.week()||season.week()>real.endWeek())continue;
            var shadow=real;boolean progressed=true;
            while(progressed) {
                progressed=false;
                for(var f:shadow.fixtures()) {
                    if(!f.ready()||shadow.weekOf(f)>season.week())continue;
                    if(human.isPresent()&&(f.clubA().equals(human)||f.clubB().equals(human)))continue;
                    if(taken.contains(f.id()))continue;
                    var ahead=pending.get(f.id());
                    if(ahead==null) {
                        if(pending.size()>=window)continue;
                        PreparedMatch prepared;
                        // A club that cannot field five registered players has no snapshot; the real run reports it as a collapse when that series is reached.
                        try { prepared=ManagerMatchAdapter.prepare(season.world(),season.development(),f,human,content,season.revision()); } catch(IllegalArgumentException notReady) { continue; }
                        pending.put(f.id(),new Pending(prepared.snapshotHash(),pool.submit(()->delegate.play(prepared))));
                    } else if(ahead.result().isDone()&&!ahead.result().isCancelled()) {
                        try { shadow=shadow.recordWinner(f.id(),ahead.result().get().winner());progressed=true;break; }
                        catch(ExecutionException | InterruptedException | IllegalArgumentException failed) { /* the failure surfaces when the series is played for real */ }
                    }
                }
            }
        }
    }
    /** Returns the result of a series: the one simulated ahead of time if its snapshot is identical, otherwise a fresh simulation.
     * @param prepared snapshot of the series that is being played now
     * @return official terminal result
     * @throws IllegalArgumentException if the simulation of the series failed
     */
    @Override public CompletedSeries play(PreparedMatch prepared) {
        var ahead=pending.remove(prepared.fixtureId());taken.add(prepared.fixtureId());
        if(ahead!=null&&ahead.snapshotHash().equals(prepared.snapshotHash())) {
            hits++;
            try {
                // While the series that is needed next is still running, keep the other threads busy: look for rounds that finished series have just made ready.
                while(true) {
                    try { return ahead.result().get(100,TimeUnit.MILLISECONDS); }
                    catch(TimeoutException stillRunning) { if(lastSeason!=null)prefetch(lastSeason,lastContent); }
                }
            }
            catch(InterruptedException e) { Thread.currentThread().interrupt();throw new IllegalStateException("Interrupted while waiting for a series",e); }
            catch(ExecutionException e) { if(e.getCause() instanceof RuntimeException r)throw r;throw new IllegalStateException(e.getCause()); }
        }
        if(ahead!=null) { stale++;ahead.result().cancel(true); } else misses++;
        return delegate.play(prepared);
    }
    /** Number of series currently simulated or waiting ahead of the runner; a test hook for the pool bound.
     * @return pending entries
     */
    int pendingSize() { return pending.size(); }
    /** The fixtures currently simulated or waiting ahead of the runner; a test hook.
     * @return copy of the pending fixture ids
     */
    Set<FixtureId> pendingIds() { return new LinkedHashSet<>(pending.keySet()); }
    /** Reports how the series were obtained so far.
     * @return text with the number of series taken from the pool, simulated on the spot because nothing was prepared, and discarded because the snapshot changed
     */
    public String statistics() { return hits+" simulated ahead, "+misses+" simulated on the spot, "+stale+" discarded as stale"; }
    /** Forgets and cancels everything that was simulated ahead, e.g. when a background run is stopped. */
    public void cancelPending() { pending.values().forEach(p->p.result().cancel(true));pending.clear();taken.clear(); }
    /** Stops the pool and drops unused results. */
    @Override public void close() { cancelPending();pool.shutdownNow(); }
}
