package io.github.unofficialret3.cssim.manager.persistence;
import io.github.unofficialret3.cssim.batch.MatchInputs;
import io.github.unofficialret3.cssim.engine.data.*;
import io.github.unofficialret3.cssim.manager.career.*;
import io.github.unofficialret3.cssim.manager.contracts.ContractState;
import io.github.unofficialret3.cssim.manager.data.*;
import io.github.unofficialret3.cssim.manager.development.*;
import io.github.unofficialret3.cssim.manager.finance.*;
import io.github.unofficialret3.cssim.manager.match.*;
import io.github.unofficialret3.cssim.manager.ranking.RankingRules;
import io.github.unofficialret3.cssim.manager.season.*;
import io.github.unofficialret3.cssim.manager.tournament.*;
import io.github.unofficialret3.cssim.manager.transfer.OfferOutcome;
import io.github.unofficialret3.cssim.manager.world.*;
import java.util.*;
import static io.github.unofficialret3.cssim.manager.persistence.JsonCodec.*;
/** Splits a career into a small hot document and append-only history rows, and joins them back, verifying every cross-link.
 * Only stable states can be stored: a running series is a runtime object and is refused.
 * The hot document holds the current and every archived season <em>without</em> their history; each season records how much
 * of the shared history (ledger, ranking, reports) and of its own journal and results belongs to it. */
public final class CareerCodec {
    /** Format version of the hot document. */
    public static final int VERSION=1;
    /** Statics only. */
    private CareerCodec() { }
    /** Splits a stable career into its storable image.
     * @param c career with no running series
     * @return image whose re-split after {@link #join} is identical
     * @throws NullPointerException if c is null
     * @throws IllegalArgumentException if a series is running
     * @throws IllegalStateException if an archived season is not a prefix of the current history, which would corrupt the shared history
     */
    public static CareerImage split(CareerState c) {
        var seasons=new ArrayList<SeasonState>();c.archive().forEach(r->seasons.add(r.state()));seasons.add(c.season());
        for(var s:seasons)if(s.activeMatch().isPresent())throw new IllegalArgumentException("A running series cannot be stored; save at a stable boundary");
        var last=c.season();var hotSeasons=new ArrayList<Object>();
        var ledger=new ArrayList<CareerImage.LedgerRow>();
        for(var l:last.finance().ledgers()) { int i=0;for(var e:l.entries())ledger.add(new CareerImage.LedgerRow(l.club().value(),e.id(),i++,e.week(),e.kind().name(),e.amount(),JsonWriter.write(FinanceCodec.encodeEntry(e)))); }
        var ranking=new ArrayList<CareerImage.RankingRow>();int rs=0;for(var r:last.ranking().history())ranking.add(new CareerImage.RankingRow(rs++,r.fixture().value(),JsonWriter.write(RankingCodec.encodeResult(r))));
        var reports=new ArrayList<CareerImage.ReportRow>();for(var r:last.development().reports()) { String p=JsonWriter.write(DevelopmentCodec.encodeReport(r));reports.add(new CareerImage.ReportRow(r.absoluteWeek(),r.inputDigest(),p,CareerReport.sha(p))); }
        var results=new ArrayList<CareerImage.ResultRow>();var journal=new ArrayList<CareerImage.JournalRow>();int seq=0;
        for(var s:seasons) {
            requirePrefix(s,last);
            for(var r:s.results()) { String p=JsonWriter.write(CompletedSeriesCodec.encode(r));results.add(new CareerImage.ResultRow(r.fixtureId().value(),seq++,s.seasonIndex(),r.winner().value(),r.eventHash(),p,CareerReport.sha(p))); }
            int j=0;for(var cmd:s.commands())journal.add(new CareerImage.JournalRow("season:"+s.seasonIndex(),j++,cmd.id(),JsonWriter.write(SeasonCommandCodec.encode(cmd))));
            hotSeasons.add(seasonHot(s));
        }
        var outcomes=new ArrayList<CareerImage.OutcomeRow>();int o=0;for(var h:c.transfers().history())outcomes.add(new CareerImage.OutcomeRow(o++,h.offerId(),h.accepted(),h.reason(),h.week()));
        var hot=obj("version",VERSION,"seasons",hotSeasons,"commands",c.commands().stream().map(CareerCommandCodec::encode).toList(),"transfers",TransferCodec.encode(c.transfers(),false));
        // Titles exist only in the large world; the key is written only then, so legacy documents stay byte-identical.
        if(!c.management().isInitial())hot.put("management",ManagementCodec.encode(c.management()));
        if(!c.trophies().isEmpty())hot.put("trophies",c.trophies().stream().map(t->obj("player",t.player().value(),"tournament",t.tournament().value(),"season",t.seasonIndex(),"points",t.points())).toList());
        return new CareerImage(JsonWriter.write(hot),ledger,results,ranking,reports,journal,outcomes);
    }
    /** Checks that a season's history is a prefix of the final history so the counts alone identify it. */
    private static void requirePrefix(SeasonState s,SeasonState last) {
        for(var l:s.finance().ledgers()) { var all=last.finance().ledger(l.club()).entries();if(l.entries().size()>all.size()||!all.subList(0,l.entries().size()).equals(l.entries()))throw new IllegalStateException("Season "+s.seasonIndex()+" ledger is not a prefix of the final ledger"); }
        var rh=last.ranking().history();if(s.ranking().history().size()>rh.size()||!rh.subList(0,s.ranking().history().size()).equals(s.ranking().history()))throw new IllegalStateException("Season "+s.seasonIndex()+" ranking history is not a prefix");
        var dr=last.development().reports();if(s.development().reports().size()>dr.size()||!dr.subList(0,s.development().reports().size()).equals(s.development().reports()))throw new IllegalStateException("Season "+s.seasonIndex()+" development history is not a prefix");
    }
    /** Encodes one season without the history that is stored apart. */
    private static Map<String,Object> seasonHot(SeasonState s) {
        var counts=new LinkedHashMap<String,Object>();for(var l:s.finance().ledgers())counts.put(l.club().value(),l.entries().size());
        return obj("seasonIndex",s.seasonIndex(),"world",WorldCodec.encode(s.world()),"seed",Long.toString(s.seed()),"rules",JsonParser.parse(PrototypeRulesJson.write(s.rules())),"controlled",s.controlledClub().map(ClubId::value).orElse(null),
            "week",s.week(),"phase",s.phase().name(),"revision",s.revision(),"tournaments",s.tournaments().stream().map(TournamentCodec::encode).toList(),"ranking",RankingCodec.encodeHot(s.ranking()),
            "finance",FinanceCodec.encode(s.finance(),false),"trainingPlans",s.trainingPlans().stream().map(TrainingCodec::encodePlan).toList(),"development",DevelopmentCodec.encodeHot(s.development()),
            "developmentRules",JsonParser.parse(DevelopmentRulesJson.write(s.developmentRules())),"mapIds",s.mapIds(),"trainingOrders",s.trainingOrders().stream().map(TrainingCodec::encodeOrder).toList(),
            "trainingWorld",s.trainingWorld().map(WorldCodec::encode).orElse(null),"trainingCoaches",s.trainingCoaches().stream().map(TrainingCodec::encodeCoach).toList(),"trainingFrozen",s.trainingFrozen(),
            "contracts",ContractCodec.encode(s.contracts()),"retirements",ContractCodec.encodeRetirements(s.retirements()),"economy",JsonParser.parse(s.economy().write()),
            "counts",obj("ledger",counts,"ranking",s.ranking().history().size(),"reports",s.development().reports().size(),"results",s.results().size(),"journal",s.commands().size()));
    }
    /** Joins an image back into a career, verifying hashes, counts and every record invariant.
     * @param image stored image
     * @param base loaded engine content whose pool provides round templates for the stored snapshots
     * @return the stored career; equal in everything but the identity of content objects
     * @throws NullPointerException if an argument is null
     * @throws IllegalArgumentException if the image is malformed, incomplete, altered or inconsistent with the content
     */
    public static CareerState join(CareerImage image,MatchInputs base) { return join(image,base,true); }
    /** Joins an image like {@link #join(CareerImage,MatchInputs)} but, if not strict, tolerates history that is newer than the document,
     * so that an older restore point can be read from a file that has moved on.
     * @param image stored image
     * @param base loaded engine content
     * @param strict whether history beyond the current season's counts is an error
     * @return the stored career
     * @throws NullPointerException if an argument is null
     * @throws IllegalArgumentException if the image is malformed, incomplete, altered or inconsistent with the content
     */
    public static CareerState join(CareerImage image,MatchInputs base,boolean strict) {
        Objects.requireNonNull(base);
        var probe=JsonParser.parse(image.hot());
        var keys=new ArrayList<>(List.of("version","seasons","commands","transfers"));
        if(probe instanceof Map<?,?> pm) { if(pm.containsKey("trophies"))keys.add("trophies");if(pm.containsKey("management"))keys.add("management"); }
        var m=exact(probe,keys.toArray(new String[0]));
        if(integer(m,"version")!=VERSION)throw new IllegalArgumentException("Unsupported career document version "+integer(m,"version"));
        verifyDigests(image);
        var seasons=new ArrayList<SeasonState>();var hotSeasons=list(m,"seasons");
        for(int i=0;i<hotSeasons.size();i++)seasons.add(joinSeason(hotSeasons.get(i),image,base,strict&&i==hotSeasons.size()-1));
        if(seasons.isEmpty())throw new IllegalArgumentException("A career has at least one season");
        var archive=new ArrayList<SeasonReport>();for(int i=0;i<seasons.size()-1;i++)archive.add(new SeasonReport(seasons.get(i)));
        var outcomes=image.outcomes().stream().map(r->new OfferOutcome(r.offerId(),r.accepted(),r.reason(),r.week())).toList();
        var transfers=TransferCodec.decode(m.get("transfers"),outcomes);
        var commands=list(m,"commands").stream().map(CareerCommandCodec::decode).toList();
        var trophies=new ArrayList<Trophy>();
        if(m.containsKey("trophies"))for(var t:list(m,"trophies")) { var x=exact(t,"player","tournament","season","points");trophies.add(new Trophy(new CareerPlayerId(str(x,"player")),new TournamentId(str(x,"tournament")),integer(x,"season"),integer(x,"points"))); }
        return new CareerState(seasons.getLast(),archive,commands,transfers,trophies,ManagementCodec.decode(m.get("management")));
    }
    /** Rejects any history payload whose stored digest no longer matches. */
    private static void verifyDigests(CareerImage image) {
        for(var r:image.results())if(!CareerReport.sha(r.payload()).equals(r.sha256()))throw new IllegalArgumentException("Stored result digest mismatch for "+r.fixtureId());
        for(var r:image.reports())if(!CareerReport.sha(r.payload()).equals(r.sha256()))throw new IllegalArgumentException("Stored report digest mismatch for week "+r.week());
    }
    /** Rebuilds one season from its hot part and the prefix of the shared history that belongs to it. */
    private static SeasonState joinSeason(Object value,CareerImage image,MatchInputs base,boolean current) {
        var probe=(value instanceof Map<?,?> raw)?raw:Map.of();
        // Documents written before the income rules existed lack "economy" and load with the bundled card.
        var m=probe.containsKey("economy")?exact(value,"seasonIndex","world","seed","rules","controlled","week","phase","revision","tournaments","ranking","finance","trainingPlans","development","developmentRules","mapIds","trainingOrders","trainingWorld","trainingCoaches","trainingFrozen","contracts","retirements","economy","counts")
            :exact(value,"seasonIndex","world","seed","rules","controlled","week","phase","revision","tournaments","ranking","finance","trainingPlans","development","developmentRules","mapIds","trainingOrders","trainingWorld","trainingCoaches","trainingFrozen","contracts","retirements","counts");
        var counts=exact(m.get("counts"),"ledger","ranking","reports","results","journal");int index=integer(m,"seasonIndex");
        var rules=PrototypeRulesJson.read(JsonWriter.write(m.get("rules")));var developmentRules=DevelopmentRulesJson.read(JsonWriter.write(m.get("developmentRules")));
        // Ledger entries: the first n of each club, in booking order.
        var entries=new LinkedHashMap<ClubId,List<LedgerEntry>>();var ledgerCounts=(Map<?,?>)counts.get("ledger");
        for(var e:ledgerCounts.entrySet()) {
            var club=new ClubId((String)e.getKey());int n=((Number)e.getValue()).intValue();var rows=image.ledger().stream().filter(r->r.club().equals(club.value())).sorted(Comparator.comparingInt(CareerImage.LedgerRow::seq)).toList();
            if(rows.size()<n||current&&rows.size()!=n)throw new IllegalArgumentException("Ledger of "+club.value()+" is incomplete or has foreign entries");
            for(int i=0;i<n;i++)if(rows.get(i).seq()!=i)throw new IllegalArgumentException("Ledger of "+club.value()+" has a gap");
            entries.put(club,rows.subList(0,n).stream().map(r->FinanceCodec.decodeEntry(JsonParser.parse(r.payload()))).toList());
        }
        var finance=FinanceCodec.decode(m.get("finance"),entries);
        int rankingCount=integer(counts,"ranking");var rankingRows=image.ranking().stream().sorted(Comparator.comparingInt(CareerImage.RankingRow::seq)).toList();
        if(rankingRows.size()<rankingCount||current&&rankingRows.size()!=rankingCount)throw new IllegalArgumentException("Ranking history is incomplete");
        var ranking=RankingCodec.decode(m.get("ranking"),RankingRules.of(rules),rankingRows.subList(0,rankingCount).stream().map(r->JsonParser.parse(r.payload())).toList());
        int reportCount=integer(counts,"reports");var reportRows=image.reports().stream().sorted(Comparator.comparingInt(CareerImage.ReportRow::week)).toList();
        if(reportRows.size()<reportCount||current&&reportRows.size()!=reportCount)throw new IllegalArgumentException("Development history is incomplete");
        var development=DevelopmentCodec.decode(m.get("development"),reportRows.subList(0,reportCount).stream().map(r->DevelopmentCodec.decodeReport(JsonParser.parse(r.payload()))).toList());
        // Journal: snapshots first, because results and finish commands refer to them.
        String scope="season:"+index;int journalCount=integer(counts,"journal");
        var journalRows=image.journal().stream().filter(r->r.scope().equals(scope)).sorted(Comparator.comparingInt(CareerImage.JournalRow::seq)).toList();
        if(journalRows.size()!=journalCount)throw new IllegalArgumentException("Journal of season "+index+" is incomplete");
        var prepared=new LinkedHashMap<FixtureId,PreparedMatch>();
        // Each snapshot is rebuilt and hash-verified once, in parallel across series (independent pure rebuilds; the order of the result is the journal order).
        var begins=journalRows.parallelStream().map(r-> { var parsed=JsonParser.parse(r.payload());return parsed instanceof Map<?,?> pm&&"BeginMatch".equals(pm.get("type"))?(SeasonCommand.BeginMatch)SeasonCommandCodec.decode(parsed,base,Map.of()):null; }).toList();
        for(var bm:begins)if(bm!=null)prepared.put(bm.match().fixtureId(),bm.match());
        var resultRows=image.results().stream().filter(r->r.season()==index).sorted(Comparator.comparingInt(CareerImage.ResultRow::seq)).toList();
        if(resultRows.size()!=integer(counts,"results"))throw new IllegalArgumentException("Results of season "+index+" are incomplete");
        var results=new LinkedHashMap<FixtureId,CompletedSeries>();
        for(var r:resultRows) { var p=prepared.get(new FixtureId(r.fixtureId()));if(p==null)throw new IllegalArgumentException("Result without stored snapshot: "+r.fixtureId());results.put(p.fixtureId(),CompletedSeriesCodec.decode(JsonParser.parse(r.payload()),p)); }
        var commands=new ArrayList<SeasonCommand>();for(var r:journalRows)commands.add(SeasonCommandCodec.decode(JsonParser.parse(r.payload()),base,results,prepared));
        var phase=SeasonPhase.valueOf(str(m,"phase"));
        return new SeasonState(WorldCodec.decode(m.get("world")),lngString(m,"seed"),rules,optStr(m,"controlled").map(ClubId::new),integer(m,"week"),phase,lng(m,"revision"),
            list(m,"tournaments").stream().map(TournamentCodec::decode).toList(),ranking,Optional.empty(),new ArrayList<>(results.values()),commands,finance,list(m,"trainingPlans").stream().map(TrainingCodec::decodePlan).toList(),
            development,developmentRules,strings(m,"mapIds"),list(m,"trainingOrders").stream().map(TrainingCodec::decodeOrder).toList(),
            m.get("trainingWorld")==null?Optional.empty():Optional.of(WorldCodec.decode(m.get("trainingWorld"))),list(m,"trainingCoaches").stream().map(TrainingCodec::decodeCoach).toList(),bool(m,"trainingFrozen"),
            index,ContractCodec.decode(m.get("contracts")),ContractCodec.decodeRetirements(m.get("retirements")),m.containsKey("economy")?io.github.unofficialret3.cssim.manager.contracts.EconomyRules.read(JsonWriter.write(m.get("economy"))):io.github.unofficialret3.cssim.manager.contracts.EconomyRules.none());
    }
}
