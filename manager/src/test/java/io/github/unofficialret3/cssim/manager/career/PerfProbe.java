package io.github.unofficialret3.cssim.manager.career;
import io.github.unofficialret3.cssim.batch.MatchInputs;
import io.github.unofficialret3.cssim.manager.data.PrototypeRulesJson;
import io.github.unofficialret3.cssim.manager.match.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import java.util.*;
/** On-demand probe of the real engine cost of large-world series with the full-length format. */
@EnabledIfEnvironmentVariable(named="PERF",matches="true")
class PerfProbe {
    @Test void probe() throws Exception {
        var content=MatchInputs.load("diagnostic",3);var maps=content.setup().mapPool().stream().map(m->m.map().mapId().value()).toList();
        var c=CareerState.initial(1,ScriptedMarket.fundedWorld(40),Optional.empty(),io.github.unofficialret3.cssim.manager.development.DevelopmentRulesJson.bundled(),maps);
        c=nextWeek(c);c=nextWeek(c);c=nextWeek(c);var s=c.season();
        System.out.println("PERF format "+content.setup().format()+" due "+s.dueFixture().map(f->f.id().value()+" bo"+f.bestOf()));
        int threads=Integer.parseInt(System.getenv().getOrDefault("THREADS","1"));var player=threads>1?CareerRunner.parallel(threads):CareerRunner.engine();long engineTotal=0,managerTotal=0;int n=0;var byBo=new TreeMap<Integer,long[]>();long wall=System.nanoTime();
        while(c.season().phase()==io.github.unofficialret3.cssim.manager.season.SeasonPhase.MATCH_PENDING) {
            s=c.season();player.prefetch(s,content);var fixture=s.nextFixture().orElseThrow();
            long t0=System.nanoTime();var prepared=ManagerMatchAdapter.prepare(s.world(),s.development(),fixture,s.controlledClub(),content,s.revision());
            long prep=System.nanoTime()-t0;t0=System.nanoTime();var result=player.play(prepared);long engine=System.nanoTime()-t0;
            t0=System.nanoTime();
            c=CareerCoordinator.apply(c,new CareerCommand.ApplySeason("b"+n,c.revision(),new io.github.unofficialret3.cssim.manager.season.SeasonCommand.BeginMatch("begin"+n,s.revision(),prepared)));
            c=CareerCoordinator.apply(c,new CareerCommand.ApplySeason("f"+n,c.revision(),new io.github.unofficialret3.cssim.manager.season.SeasonCommand.FinishMatch("finish"+n,c.season().revision(),result.compact())));
            long mgr=prep+(System.nanoTime()-t0);engineTotal+=engine;managerTotal+=mgr;n++;
            var agg=byBo.computeIfAbsent(prepared.inputs().setup().format().bestOf(),k->new long[3]);agg[0]++;agg[1]+=engine;agg[2]+=mgr;
        }
        System.out.println("PERF threads "+threads+" week 4: "+n+" series, wall "+(System.nanoTime()-wall)/1_000_000+" ms, engine "+engineTotal/1_000_000+" ms, manager "+managerTotal/1_000_000+" ms");
        if(player instanceof ParallelSeries ps)System.out.println("PERF parallel: "+ps.statistics());
        byBo.forEach((bo,a2)->System.out.println("PERF   bo"+bo+": "+a2[0]+" series, engine avg "+a2[1]/a2[0]/1_000_000+" ms, manager avg "+a2[2]/a2[0]/1_000_000+" ms"));
    }
    static CareerState nextWeek(CareerState c) { return CareerCoordinator.apply(c,new CareerCommand.ApplySeason("w-"+c.season().absoluteWeek(),c.revision(),new io.github.unofficialret3.cssim.manager.season.SeasonCommand.NextWeek("week-"+c.season().absoluteWeek(),c.season().revision()))); }
    @Test void scaling() throws Exception {
        var content=MatchInputs.load("diagnostic",3);var maps=content.setup().mapPool().stream().map(m->m.map().mapId().value()).toList();
        var c=CareerState.initial(1,ScriptedMarket.fundedWorld(40),Optional.empty(),io.github.unofficialret3.cssim.manager.development.DevelopmentRulesJson.bundled(),maps);
        c=nextWeek(c);c=nextWeek(c);c=nextWeek(c);var s=c.season();var prepared=new ArrayList<PreparedMatch>();
        for(var f:s.dueFixtures())prepared.add(ManagerMatchAdapter.prepare(s.world(),s.development(),f,s.controlledClub(),content,s.revision()));
        System.out.println("PERF scaling: "+prepared.size()+" ready series");
        var player=CareerRunner.engine();
        for(int threads:new int[]{1,2,4,8}) {
            var pool=java.util.concurrent.Executors.newFixedThreadPool(threads);long t0=System.nanoTime();var fs=new ArrayList<java.util.concurrent.Future<?>>();
            for(var p:prepared)fs.add(pool.submit(()->player.play(p)));for(var f:fs)f.get();pool.shutdown();
            System.out.println("PERF scaling threads "+threads+": "+(System.nanoTime()-t0)/1_000_000+" ms");
        }
    }
    @Test void memory() throws Exception {
        var content=ScriptedMarket.shortInputs();var maps=content.setup().mapPool().stream().map(m->m.map().mapId().value()).toList();
        var start=CareerState.initial(1,ScriptedMarket.fundedWorld(40),Optional.empty(),io.github.unofficialret3.cssim.manager.development.DevelopmentRulesJson.bundled(),maps);
        var keep=new CareerState[1];
        CareerRunner.resume(start,content,4,x->{},c->c,(label,c)->{ keep[0]=c;if(label.startsWith("window-start:")) { System.gc();var rt=Runtime.getRuntime();System.out.println("PERF memory after season "+label.substring(13)+": "+(rt.totalMemory()-rt.freeMemory())/1_048_576+" MB used"); } },false,new io.github.unofficialret3.cssim.manager.match.FastSeries());
    }
}
