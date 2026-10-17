package io.github.unofficialret3.cssim.manager.career;
import io.github.unofficialret3.cssim.manager.data.*;
import io.github.unofficialret3.cssim.manager.finance.LedgerEntry;
import io.github.unofficialret3.cssim.manager.match.FastSeries;
import io.github.unofficialret3.cssim.manager.calendar.Tiers;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import java.util.*;
import java.util.concurrent.*;
/** On-demand calibration of the large-world economy (run with the environment variable {@code CALIBRATE=true}, optionally {@code SEASONS} and {@code SEEDS}); prints per-tier money after each season. It asserts nothing: its output is the evidence quoted in the acceptance notes. */
@EnabledIfEnvironmentVariable(named="CALIBRATE",matches="true")
class LargeEconomyCalibration {
    @Test void printEconomyByTier() throws Exception {
        int seasons=Integer.parseInt(System.getenv().getOrDefault("SEASONS","2"));int seeds=Integer.parseInt(System.getenv().getOrDefault("SEEDS","4"));
        var content=ScriptedMarket.shortInputs();var pool=Executors.newFixedThreadPool(Math.min(seeds,Runtime.getRuntime().availableProcessors()));
        var futures=new ArrayList<Future<String>>();
        int from=Integer.parseInt(System.getenv().getOrDefault("SEED_FROM","1"));
        for(int seed=from;seed<from+seeds;seed++) { final long sd=seed;futures.add(pool.submit(()->run(sd,seasons,content))); }
        for(var f:futures)System.out.println(f.get());pool.shutdown();
    }
    static String run(long seed,int seasons,io.github.unofficialret3.cssim.batch.MatchInputs content) throws Exception {
        var rules=PrototypeRulesJson.bundledWorld();var w=rules.world().orElseThrow();var sb=new StringBuilder("CAL seed "+seed+":");
        var r=CareerRunner.run(seed,rules,content,seasons,x->{},c->c,new FastSeries());
        var c=r.career();var s=c.season();
        long reboots=c.transfers().history().stream().filter(h->h.offerId().startsWith("reboot")).count();
        sb.append(" collapse=").append(r.report().collapse().map(x->x.season()+"/"+x.week()+" "+x.reason()).orElse("none")).append(" reboots=").append(reboots).append(" season=").append(s.seasonIndex()).append(" week=").append(s.week());
        for(int t=0;t<w.tiers();t++) {
            var clubs=Tiers.clubsOf(s.ranking(),w,t);var cash=clubs.stream().mapToLong(cl->s.finance().ledger(cl).cash()).sorted().toArray();
            long prize=0,wage=0,sponsor=0;for(var cl:clubs)for(var e:s.finance().ledger(cl).entries()) { if(e.kind()==LedgerEntry.Kind.PRIZE)prize+=e.amount();if(e.kind()==LedgerEntry.Kind.WAGE)wage+=e.amount();if(e.kind()==LedgerEntry.Kind.SPONSOR)sponsor+=e.amount(); }
            sb.append("\n   ").append(Tiers.name(t)).append(": median cash ").append(cash[cash.length/2]/100).append(" € min ").append(cash[0]/100).append(" | per club prizes ").append(prize/100/clubs.size()).append(" sponsors ").append(sponsor/100/clubs.size()).append(" wages ").append(wage/100/clubs.size());
        }
        return sb.toString();
    }
}
