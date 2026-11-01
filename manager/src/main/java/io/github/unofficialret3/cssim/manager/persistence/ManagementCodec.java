package io.github.unofficialret3.cssim.manager.persistence;
import io.github.unofficialret3.cssim.manager.management.ManagementState;
import io.github.unofficialret3.cssim.manager.world.CareerPlayerId;
import io.github.unofficialret3.cssim.engine.data.*;
import java.util.*;
import static io.github.unofficialret3.cssim.manager.persistence.JsonCodec.*;
/** Lossless codec of the human club's scouting knowledge. A career that never scouted has no entry in its document, so documents of earlier versions and of the legacy world stay unchanged. */
public final class ManagementCodec {
    /** Statics only. */
    private ManagementCodec() { }
    /** Encodes the state.
     * @param m state
     * @return JSON-ready object
     */
    public static Map<String,Object> encode(ManagementState m) {
        var out=obj("level",m.level(),"orders",m.orders().stream().map(o->obj("player",o.player().value(),"startWeek",o.startWeek(),"weeksDone",o.weeksDone())).toList(),
            "reports",m.reports().stream().map(r->obj("player",r.player().value(),"margin",r.margin(),"week",r.week(),"complete",r.complete())).toList());
        if(m.hqLevel()>0)out.put("hqLevel",m.hqLevel());
        if(m.frozen()!=null)out.put("rules",JsonParser.parse(m.frozen().write()));
        if(m.veto()!=null)out.put("veto",obj("bans",m.veto().bans(),"picks",m.veto().picks()));
        return out;
    }
    /** Decodes the state; a missing value is the initial state.
     * @param v parsed JSON or null
     * @return state
     * @throws IllegalArgumentException on shape violations
     */
    public static ManagementState decode(Object v) {
        if(v==null)return ManagementState.initial();
        if(!(v instanceof Map<?,?> raw))throw new IllegalArgumentException("Expected object");
        var allowed=new LinkedHashSet<>(List.of("level","orders","reports"));if(raw.containsKey("hqLevel"))allowed.add("hqLevel");if(raw.containsKey("rules"))allowed.add("rules");if(raw.containsKey("veto"))allowed.add("veto");
        var m=exact(v,allowed.toArray(String[]::new));var orders=new ArrayList<ManagementState.Order>();var reports=new ArrayList<ManagementState.Report>();
        for(var o:list(m,"orders")) { var x=exact(o,"player","startWeek","weeksDone");orders.add(new ManagementState.Order(new CareerPlayerId(str(x,"player")),integer(x,"startWeek"),integer(x,"weeksDone"))); }
        for(var r:list(m,"reports")) { var x=exact(r,"player","margin","week","complete");reports.add(new ManagementState.Report(new CareerPlayerId(str(x,"player")),integer(x,"margin"),integer(x,"week"),bool(x,"complete"))); }
        return new ManagementState(integer(m,"level"),orders,reports,m.containsKey("hqLevel")?integer(m,"hqLevel"):0,m.containsKey("rules")?io.github.unofficialret3.cssim.manager.management.ManagementRules.read(JsonWriter.write(m.get("rules"))):null,
            m.containsKey("veto")?vetoOf(m.get("veto")):null);
    }
    private static ManagementState.VetoPreferences vetoOf(Object v) { var m=exact(v,"bans","picks");return new ManagementState.VetoPreferences(strings(m,"bans"),strings(m,"picks")); }
}
