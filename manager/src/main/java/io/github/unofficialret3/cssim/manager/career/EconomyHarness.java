package io.github.unofficialret3.cssim.manager.career;
import io.github.unofficialret3.cssim.batch.MatchInputs;
import io.github.unofficialret3.cssim.engine.data.JsonWriter;
import io.github.unofficialret3.cssim.manager.data.PrototypeRules;
import io.github.unofficialret3.cssim.manager.development.DevelopmentRulesJson;
import io.github.unofficialret3.cssim.manager.finance.LedgerEntry;
import io.github.unofficialret3.cssim.manager.transfer.TransferRules;
import java.io.IOException;
import java.util.*;
import java.util.stream.Collectors;
/** Calibration harness for the money rules: plays many complete AI careers through the real coordinator and the real engine (callers choose a cheap series format)
 * and reports survival and cash per season. Nothing is simulated by a stand-in: only the cost of a series is reduced by the caller.
 * Careers run in parallel <em>across seeds</em> only; each career is single-threaded and deterministic, so a report is identical for any parallelism. */
public final class EconomyHarness {
    private EconomyHarness() { }
    /** One rule set under test.
     * @param name label used in reports
     * @param rules prototype rules including the money card
     * @param transfers market rule card including the minimum-wage formula
     * @param economy income rules; {@code none()} means no sponsors
     */
    public record Variant(String name,PrototypeRules rules,TransferRules transfers,io.github.unofficialret3.cssim.manager.contracts.EconomyRules economy) {
        /** Creates a sponsor-free variant, the money model before the income rules.
         * @param name label
         * @param rules prototype rules
         * @param transfers market rules
         */
        public Variant(String name,PrototypeRules rules,TransferRules transfers) { this(name,rules,transfers,io.github.unofficialret3.cssim.manager.contracts.EconomyRules.none()); }
    }
    /** Money of one finished season, over all eight clubs.
     * @param season one-based season
     * @param medianCash median club cash at the end of the season in cents
     * @param minCash lowest club cash in cents
     * @param prizes prize money paid out in the season
     * @param wages wages paid in the season (positive cents)
     * @param loanPayouts loan money received in the season
     * @param clubsBelowZero clubs with negative cash at the end
     */
    public record SeasonMoney(int season,long medianCash,long minCash,long prizes,long wages,long loanPayouts,int clubsBelowZero) { }
    /** What happened to one seed.
     * @param seed world seed
     * @param seasonsCompleted seasons played to the end of their last week
     * @param collapse early end with its reason, if any
     * @param seasons money per completed season
     * @param reboots AI clubs that were dissolved and restarted with a cash injection during the career
     */
    public record SeedOutcome(long seed,int seasonsCompleted,Optional<CareerRunner.Collapse> collapse,List<SeasonMoney> seasons,int reboots) { }
    /** Result for one variant.
     * @param variant label
     * @param seasonsRequested seasons each career was asked to play
     * @param outcomes one entry per seed, ascending by seed
     */
    public record HarnessReport(String variant,int seasonsRequested,List<SeedOutcome> outcomes) {
        /** Counts careers that played every requested season.
         * @return number of survivors
         */
        public int survivors() { return (int)outcomes.stream().filter(o->o.collapse().isEmpty()&&o.seasonsCompleted()>=seasonsRequested).count(); }
        /** Produces canonical JSON without timing.
         * @return JSON text
         */
        public String canonicalJson() {
            return JsonWriter.write(obj("variant",variant,"seasonsRequested",seasonsRequested,"seeds",outcomes.size(),"survivors",survivors(),
                "outcomes",outcomes.stream().map(o->obj("seed",Long.toString(o.seed()),"seasonsCompleted",o.seasonsCompleted(),"reboots",o.reboots(),
                    "collapse",o.collapse().map(c->obj("season",c.season(),"week",c.week(),"reason",c.reason())).orElse(null),
                    "seasons",o.seasons().stream().map(s->obj("season",s.season(),"medianCash",s.medianCash(),"minCash",s.minCash(),"prizes",s.prizes(),"wages",s.wages(),"loanPayouts",s.loanPayouts(),"clubsBelowZero",s.clubsBelowZero())).toList())).toList()));
        }
    }
    private static Map<String,Object> obj(Object... pairs) { var m=new LinkedHashMap<String,Object>();for(int i=0;i<pairs.length;i+=2)m.put((String)pairs[i],pairs[i+1]);return m; }
    /** Plays one career per seed and reports the money of every completed season.
     * @param variant rules under test
     * @param seeds world seeds, each played independently
     * @param content loaded engine content; shortened series are the caller's choice and are named in the evidence
     * @param seasons seasons to play per seed
     * @param parallelism number of careers played at the same time
     * @return report whose outcomes are sorted by seed
     * @throws NullPointerException if an argument is null
     * @throws IllegalArgumentException if seasons or parallelism is below one
     * @throws IllegalStateException if bundled development rules are unreadable or an engine series aborts
     */
    public static HarnessReport run(Variant variant,Collection<Long> seeds,MatchInputs content,int seasons,int parallelism) {
        Objects.requireNonNull(variant);Objects.requireNonNull(content);
        if(seasons<1||parallelism<1)throw new IllegalArgumentException("seasons and parallelism must be positive");
        var sorted=seeds.stream().sorted().distinct().toList();
        var pool=new java.util.concurrent.ForkJoinPool(parallelism);
        try {
            var outcomes=pool.submit(()->sorted.parallelStream().map(seed->play(variant,seed,content,seasons)).collect(Collectors.toList())).get();
            outcomes.sort(Comparator.comparingLong(SeedOutcome::seed));
            return new HarnessReport(variant.name(),seasons,List.copyOf(outcomes));
        } catch(InterruptedException | java.util.concurrent.ExecutionException failure) {
            if(failure.getCause() instanceof RuntimeException r)throw r;
            throw new IllegalStateException("Harness failed",failure);
        } finally { pool.shutdown(); }
    }
    private static SeedOutcome play(Variant v,long seed,MatchInputs content,int seasons) {
        var maps=content.setup().mapPool().stream().map(m->m.map().mapId().value()).toList();CareerState start;
        try { start=CareerState.initial(seed,v.rules(),Optional.empty(),DevelopmentRulesJson.bundled(),maps,v.transfers(),v.economy()); } catch(IOException failure) { throw new IllegalStateException(failure); }
        var money=new ArrayList<SeasonMoney>();
        var result=CareerRunner.resume(start,content,seasons,r->{ },c->c,(label,career)-> { if(label.startsWith("window-start:"))money.add(measure(career)); },false);
        return new SeedOutcome(seed,money.size(),result.report().collapse(),List.copyOf(money),(int)result.career().transfers().history().stream().filter(h->h.offerId().startsWith("reboot-")).count());
    }
    /** Summarises the season that just ended from the club ledgers. */
    private static SeasonMoney measure(CareerState career) {
        int season=career.clock().seasonIndex();int from=4*(season-1)+1,to=4*season;var cash=new ArrayList<Long>();long prizes=0,wages=0,loans=0;
        for(var l:career.season().finance().ledgers()) {
            cash.add(l.cash());
            for(var e:l.entries()) { if(e.week()<from||e.week()>to)continue;
                if(e.kind()==LedgerEntry.Kind.PRIZE)prizes+=e.amount();else if(e.kind()==LedgerEntry.Kind.WAGE)wages-=e.amount();else if(e.kind()==LedgerEntry.Kind.LOAN_PAYOUT)loans+=e.amount(); }
        }
        Collections.sort(cash);return new SeasonMoney(season,(cash.get(cash.size()/2-1)+cash.get(cash.size()/2))/2,cash.getFirst(),prizes,wages,loans,(int)cash.stream().filter(c->c<0).count());
    }

    /** The named rule sets of the calibration study; all derive from the bundled cards and change only money numbers.
     * @return variants by name in a stable order
     * @throws IOException if a bundled card cannot be read
     */
    public static LinkedHashMap<String,Variant> catalog() throws IOException {
        var base=io.github.unofficialret3.cssim.manager.data.PrototypeRulesJson.bundled();var t=io.github.unofficialret3.cssim.manager.transfer.TransferRulesJson.bundled();
        var out=new LinkedHashMap<String,Variant>();
        out.put("baseline",new Variant("baseline",base,t));
        out.put("sponsors",new Variant("sponsors",base,t,io.github.unofficialret3.cssim.manager.contracts.EconomyRules.bundled()));
        out.put("cash-x3",new Variant("cash-x3",withFinance(base,f->scale(f,3,1,1)),t));
        out.put("prize-x4",new Variant("prize-x4",withFinance(base,f->scale(f,1,4,1)),t));
        out.put("prize-x4-wage-70",new Variant("prize-x4-wage-70",withFinance(base,f->scale(f,1,4,1)),withWage(t,70)));
        out.put("prize-x8-wage-70",new Variant("prize-x8-wage-70",withFinance(base,f->scale(f,1,8,1)),withWage(t,70)));
        out.put("wage-30",new Variant("wage-30",base,withWage(t,30)));
        out.put("prize-x4-wage-30",new Variant("prize-x4-wage-30",withFinance(base,f->scale(f,1,4,1)),withWage(t,30)));
        return out;
    }
    private static PrototypeRules withFinance(PrototypeRules b,java.util.function.UnaryOperator<io.github.unofficialret3.cssim.manager.finance.FinanceRules> change) {
        return new PrototypeRules(b.schemaVersion(),b.generatorVersion(),b.teams(),b.weeks(),b.bestOf(),b.initialRating(),b.rankingK(),b.rankingScale(),change.apply(b.finance()));
    }
    /** Scales the start cash (cash factor) and every prize (prize factor); pots keep their proportions. */
    private static io.github.unofficialret3.cssim.manager.finance.FinanceRules scale(io.github.unofficialret3.cssim.manager.finance.FinanceRules f,long cash,long prize,long wage) {
        return new io.github.unofficialret3.cssim.manager.finance.FinanceRules(f.startCash()*cash,f.weeklyWage()*wage,f.regularWinner()*prize,f.regularFinalist()*prize,f.regularSemifinalist()*prize,f.majorWinner()*prize,f.majorFinalist()*prize,f.majorSemifinalist()*prize,
            f.allocTransfers()*cash,f.allocSalaries()*cash,f.allocOperations()*cash,f.loanPayout(),f.loanMaxOutstanding(),f.loanFeeBasisPoints(),f.loanTermWeeks());
    }
    /** Scales the minimum-wage formula to the given percentage of its proposed value. */
    private static TransferRules withWage(TransferRules t,int percent) {
        return new TransferRules(t.schemaVersion(),t.defaultDurationWeeks(),t.minDurationWeeks(),t.maxDurationWeeks(),t.reserveHorizonWeeks(),t.freeAgentPool(),t.prospectsPerWindow(),
            t.minimumWageBase()*percent/100,t.minimumWagePerSkill()*percent/100,t.minimumWagePerAmbition()*percent/100,t.maxRegistered(),t.offerValidityWeeks());
    }
    /** Calibration CLI: {@code --variants a,b --seeds N --from FIRST --seasons N --parallel N --out FILE}. Series use the shortened diagnostic format; the engine itself is unchanged.
     * @param args paired options
     * @throws Exception if content or output cannot be handled
     */
    public static void main(String[] args) throws Exception {
        var o=new LinkedHashMap<String,String>();for(int i=0;i+1<args.length;i+=2)o.put(args[i],args[i+1]);
        var base=MatchInputs.load("diagnostic",3);var setup=base.setup();
        var content=base.withSetup(new io.github.unofficialret3.cssim.engine.core.FullMatchSetup(setup.teamA(),setup.teamB(),setup.mapPool(),new io.github.unofficialret3.cssim.engine.core.MatchFormat(3,1,1,120,500_000)));
        var all=catalog();var names=o.containsKey("--variants")?List.of(o.get("--variants").split(",")):new ArrayList<>(all.keySet());
        int n=Integer.parseInt(o.getOrDefault("--seeds","8"));long from=Long.parseLong(o.getOrDefault("--from","1"));var seeds=new ArrayList<Long>();for(long s=from;s<from+n;s++)seeds.add(s);
        var reports=new ArrayList<Object>();
        for(var name:names) {
            var v=all.get(name);if(v==null)throw new IllegalArgumentException("Unknown variant "+name+", known: "+all.keySet());
            var r=run(v,seeds,content,Integer.parseInt(o.getOrDefault("--seasons","3")),Integer.parseInt(o.getOrDefault("--parallel","4")));
            System.out.println(name+": "+r.survivors()+"/"+r.outcomes().size()+" careers played "+r.seasonsRequested()+" seasons");reports.add(io.github.unofficialret3.cssim.engine.data.JsonParser.parse(r.canonicalJson()));
        }
        if(o.containsKey("--out"))java.nio.file.Files.writeString(java.nio.file.Path.of(o.get("--out")),JsonWriter.write(reports)+"\n");
    }
}
