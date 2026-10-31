package io.github.unofficialret3.cssim.manager.career;
import io.github.unofficialret3.cssim.batch.MatchInputs;
import io.github.unofficialret3.cssim.manager.match.*;
import io.github.unofficialret3.cssim.manager.season.*;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
/** Parallel simulation must give exactly the career of a sequential run. */
class ParallelSeriesTest {
    static CareerState start(long seed,Optional<io.github.unofficialret3.cssim.manager.world.ClubId> human,MatchInputs content) throws Exception {
        var maps=content.setup().mapPool().stream().map(m->m.map().mapId().value()).toList();
        return CareerState.initial(seed,ScriptedMarket.fundedWorld(40),human,false,io.github.unofficialret3.cssim.manager.development.DevelopmentRulesJson.bundled(),maps);
    }
    /** Plays up to n series of the current week through the coordinator, the way the runner does. */
    static CareerState play(CareerState c,MatchInputs content,CareerRunner.SeriesPlayer player,int n) {
        for(int i=0;i<n&&c.season().phase()==SeasonPhase.MATCH_PENDING;i++) {
            var s=c.season();player.prefetch(s,content);var f=s.nextFixture().orElseThrow();
            var prepared=ManagerMatchAdapter.prepare(s.world(),s.development(),f,s.controlledClub(),content,s.revision());
            c=CareerCoordinator.apply(c,new CareerCommand.ApplySeason("c-begin-"+f.id().value(),c.revision(),new SeasonCommand.BeginMatch("begin-"+f.id().value(),s.revision(),prepared)));
            var result=player.play(prepared).compact();
            c=CareerCoordinator.apply(c,new CareerCommand.ApplySeason("c-finish-"+f.id().value(),c.revision(),new SeasonCommand.FinishMatch("finish-"+f.id().value(),c.season().revision(),result)));
        }
        return c;
    }
    static CareerState toWeekFour(CareerState c) { for(int i=0;i<3;i++)c=LargeWorldCareerTest.nextWeek(c);return c; }
    @Test void aWholeSeasonOnTheStandInIsIdenticalSequentiallyAndOnFourThreads() throws Exception {
        var content=ScriptedMarket.shortInputs();var rules=ScriptedMarket.fundedWorld(40);
        var sequential=CareerRunner.run(5,rules,content,1,x->{},c->c,new FastSeries());
        try(var parallel=new ParallelSeries(new FastSeries(),4)) {
            var fast=CareerRunner.run(5,rules,content,1,x->{},c->c,parallel);
            assertEquals(sequential.career().revision(),fast.career().revision());
            assertEquals(CareerReport.sha(sequential.report().canonicalJson()),CareerReport.sha(fast.report().canonicalJson()),"one season, same evidence");
            assertEquals(sequential.career().season().ranking(),fast.career().season().ranking());
        }
    }
    @Test void twentyFourRealEngineSeriesOfWeekFourAreIdenticalSequentiallyAndOnFourThreads() throws Exception {
        var content=ScriptedMarket.shortInputs();
        var seq=play(toWeekFour(start(2,Optional.empty(),content)),content,CareerRunner.engine(),24);
        try(var parallel=CareerRunner.parallel(4)) {
            var par=play(toWeekFour(start(2,Optional.empty(),content)),content,parallel,24);
            assertEquals(24,par.season().results().size());
            for(int i=0;i<24;i++) { var a=seq.season().results().get(i);var b=par.season().results().get(i);
                assertEquals(a.fixtureId(),b.fixtureId());assertEquals(a.eventHash(),b.eventHash(),"event stream of "+a.fixtureId().value());assertEquals(a.winner(),b.winner());assertEquals(a.players(),b.players()); }
            assertEquals(seq.season().ranking(),par.season().ranking());assertEquals(seq.revision(),par.revision());assertEquals(seq.season().tournaments(),par.season().tournaments());
        }
    }
    @Test void aResultSimulatedAheadForAnotherSnapshotIsNeverUsed() throws Exception {
        var content=ScriptedMarket.shortInputs();var c=toWeekFour(start(3,Optional.empty(),content));var s=c.season();
        try(var parallel=new ParallelSeries(new FastSeries(),2)) {
            parallel.prefetch(s,content);var f=s.nextFixture().orElseThrow();
            // Change a lineup order after the prefetch: the rebuilt snapshot has another hash, so the series must be simulated again.
            var club=s.world().club(f.clubA().orElseThrow());var order=new ArrayList<>(club.activeRoster());Collections.reverse(order);
            var changed=s.world().withClub(new io.github.unofficialret3.cssim.manager.world.Club(club.id(),club.name(),order,club.designatedIgl(),club.registeredRoster()));
            var prepared=ManagerMatchAdapter.prepare(changed,s.development(),f,s.controlledClub(),content,s.revision());
            var direct=new FastSeries().play(prepared);var viaPool=parallel.play(prepared);
            assertEquals(direct,viaPool,"the stale prefetch was discarded and the current snapshot was simulated");
        }
    }
    @Test void theHumansSeriesAreNeverPrefetched() throws Exception {
        var content=ScriptedMarket.shortInputs();var probe=toWeekFour(start(4,Optional.empty(),content));
        var human=probe.season().dueFixtures().getFirst().clubA().orElseThrow();
        var c=toWeekFour(start(4,Optional.of(human),content));var s=c.season();
        var simulated=java.util.Collections.synchronizedList(new ArrayList<PreparedMatch>());
        CareerRunner.SeriesPlayer counting=p-> { simulated.add(p);return new FastSeries().play(p); };
        try(var parallel=new ParallelSeries(counting,4)) {
            parallel.prefetch(s,content);
            long due=s.dueFixtures().stream().filter(f->!f.clubA().equals(Optional.of(human))&&!f.clubB().equals(Optional.of(human))).count();
            long end=System.nanoTime()+10_000_000_000L;while(simulated.size()<Math.min(due,4)&&System.nanoTime()<end)Thread.sleep(20);
            assertTrue(simulated.size()>=1&&simulated.size()<=due,"series were simulated ahead: "+simulated.size()+" of "+due);
            for(var p:List.copyOf(simulated))assertTrue(!p.clubA().equals(human)&&!p.clubB().equals(human),"the human club's series "+p.fixtureId().value()+" must not be simulated ahead");
        }
    }
    @Test void waitingForASlowSeriesNeverLeavesDuplicateEntriesBehind() throws Exception {
        var content=ScriptedMarket.shortInputs();var c=toWeekFour(start(6,Optional.empty(),content));
        CareerRunner.SeriesPlayer slow=prepared-> { try { Thread.sleep(220); } catch(InterruptedException e) { Thread.currentThread().interrupt(); }return new FastSeries().play(prepared); };
        try(var parallel=new ParallelSeries(slow,4)) {
            var done=play(c,content,parallel,24);
            assertEquals(24,done.season().results().size());
            var played=done.season().results().stream().map(r->r.fixtureId()).collect(java.util.stream.Collectors.toSet());
            assertTrue(parallel.pendingIds().stream().noneMatch(played::contains),"a series that was already played is not left in the pool: "+parallel.pendingIds());
        }
    }
}
