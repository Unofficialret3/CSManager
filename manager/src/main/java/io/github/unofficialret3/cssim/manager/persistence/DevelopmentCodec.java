package io.github.unofficialret3.cssim.manager.persistence;
import io.github.unofficialret3.cssim.manager.development.*;
import io.github.unofficialret3.cssim.manager.training.TrainingTarget.AttributeKey;
import io.github.unofficialret3.cssim.manager.world.CareerPlayerId;
import java.util.*;
import static io.github.unofficialret3.cssim.manager.persistence.JsonCodec.*;
/** Lossless codec of the development state; the weekly reports are stored one by one in the append-only history. */
public final class DevelopmentCodec {
    /** Statics only. */
    private DevelopmentCodec() { }
    private static Map<String,Object> reference(PlayerDevelopment p) { return obj("id",p.id().value(),"startAge",p.startAge(),"startWeek",p.startWeek(),"targets",p.targets(),"mapKnowledge",p.mapKnowledge(),"load",p.load(),"morale",p.morale()); }
    private static List<Double> doubles(Map<?,?> m,String key) { var out=new ArrayList<Double>();for(var o:list(m,key)) { if(!(o instanceof Number n))throw new IllegalArgumentException("Expected number element: "+key);out.add(n.doubleValue()); }return out; }
    private static PlayerDevelopment reference(Object v) {
        var m=exact(v,"id","startAge","startWeek","targets","mapKnowledge","load","morale");
        return new PlayerDevelopment(new CareerPlayerId(str(m,"id")),integer(m,"startAge"),integer(m,"startWeek"),doubles(m,"targets"),doubles(m,"mapKnowledge"),dbl(m,"load"),dbl(m,"morale"));
    }
    /** Encodes the state without its reports.
     * @param d state
     * @return JSON-ready object
     */
    public static Map<String,Object> encodeHot(DevelopmentState d) {
        return obj("schemaVersion",d.schemaVersion(),"rulesHash",d.rulesHash(),"worldSeed",Long.toString(d.worldSeed()),"mapIds",d.mapIds(),"players",d.players().stream().map(DevelopmentCodec::reference).toList());
    }
    /** Encodes one weekly report.
     * @param r report
     * @return JSON-ready object
     */
    public static Map<String,Object> encodeReport(DevelopmentReport r) {
        return obj("absoluteWeek",r.absoluteWeek(),"worldSeed",Long.toString(r.worldSeed()),"ruleVersion",r.ruleVersion(),"rulesHash",r.rulesHash(),"inputDigest",r.inputDigest(),
            "orders",r.orders().stream().map(TrainingCodec::encodeOrder).toList(),"coaches",r.coaches().stream().map(TrainingCodec::encodeCoach).toList(),
            "players",r.players().stream().map(p->obj("player",p.player().value(),"before",WorldCodec.encodePlayer(p.before()),"after",WorldCodec.encodePlayer(p.after()),"developmentBefore",reference(p.developmentBefore()),"developmentAfter",reference(p.developmentAfter()),
                "order",TrainingCodec.encodeOrder(p.order()),"attributes",p.attributes().stream().map(a->obj("attribute",a.attribute().name(),"before",a.before(),"training",a.training(),"practice",a.practice(),"decline",a.decline(),"after",a.after())).toList(),
                "seriesPlayed",p.seriesPlayed(),"wins",p.wins(),"losses",p.losses(),"dispositionZeroProgress",p.dispositionZeroProgress())).toList());
    }
    /** Decodes one weekly report.
     * @param v parsed JSON
     * @return report
     * @throws IllegalArgumentException on shape or invariant violations
     */
    public static DevelopmentReport decodeReport(Object v) {
        var m=exact(v,"absoluteWeek","worldSeed","ruleVersion","rulesHash","inputDigest","orders","coaches","players");
        var players=new ArrayList<DevelopmentReport.PlayerReport>();
        for(var o:list(m,"players")) {
            var x=exact(o,"player","before","after","developmentBefore","developmentAfter","order","attributes","seriesPlayed","wins","losses","dispositionZeroProgress");var changes=new ArrayList<AttributeChange>();
            for(var a:list(x,"attributes")) { var y=exact(a,"attribute","before","training","practice","decline","after");changes.add(new AttributeChange(AttributeKey.valueOf(str(y,"attribute")),dbl(y,"before"),dbl(y,"training"),dbl(y,"practice"),dbl(y,"decline"),dbl(y,"after"))); }
            players.add(new DevelopmentReport.PlayerReport(new CareerPlayerId(str(x,"player")),WorldCodec.decodePlayer(x.get("before")),WorldCodec.decodePlayer(x.get("after")),reference(x.get("developmentBefore")),reference(x.get("developmentAfter")),
                TrainingCodec.decodeOrder(x.get("order")),changes,integer(x,"seriesPlayed"),integer(x,"wins"),integer(x,"losses"),bool(x,"dispositionZeroProgress")));
        }
        return new DevelopmentReport(integer(m,"absoluteWeek"),lngString(m,"worldSeed"),integer(m,"ruleVersion"),str(m,"rulesHash"),str(m,"inputDigest"),
            list(m,"orders").stream().map(TrainingCodec::decodeOrder).toList(),list(m,"coaches").stream().map(TrainingCodec::decodeCoach).toList(),players);
    }
    /** Decodes the state from its hot part and its reports.
     * @param hot parsed hot JSON
     * @param reports reports in ascending week order
     * @return state
     * @throws IllegalArgumentException on shape or invariant violations
     */
    public static DevelopmentState decode(Object hot,List<DevelopmentReport> reports) {
        var m=exact(hot,"schemaVersion","rulesHash","worldSeed","mapIds","players");
        return new DevelopmentState(integer(m,"schemaVersion"),str(m,"rulesHash"),lngString(m,"worldSeed"),strings(m,"mapIds"),list(m,"players").stream().map(DevelopmentCodec::reference).toList(),reports);
    }
}
