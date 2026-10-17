package io.github.unofficialret3.cssim.manager.persistence;
import io.github.unofficialret3.cssim.batch.MatchInputs;
import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.manager.match.*;
import io.github.unofficialret3.cssim.manager.tournament.FixtureId;
import io.github.unofficialret3.cssim.manager.world.*;
import java.util.*;
import static io.github.unofficialret3.cssim.manager.persistence.JsonCodec.*;
/** Stores a frozen series snapshot as the career-dependent inputs it was built from and rebuilds it against loaded content,
 * verifying the portable snapshot hash. A changed attribute, caller style, knowledge value or content pool cannot load silently. */
public final class PreparedMatchCodec {
    /** Statics only. */
    private PreparedMatchCodec() { }
    /** Encodes the career-dependent inputs of a snapshot.
     * @param p snapshot
     * @return JSON-ready object
     */
    public static Map<String,Object> encode(PreparedMatch p) {
        var pool=p.inputs().setup().mapPool();var first=pool.getFirst();var order=new ArrayList<>(p.playerIds().keySet());
        var slots=new ArrayList<Object>();var callers=new ArrayList<String>();
        for(int i=0;i<10;i++) {
            var a=first.players().get(i);var career=p.playerIds().get(order.get(i));
            slots.add(obj("id",career.value(),"attributes",WorldCodec.encodeAttributes(a.attributes()),"disposition",WorldCodec.encodeDisposition(a.disposition())));
            if(a.isDesignatedIgl())callers.add(career.value());
        }
        boolean neutral=pool.stream().allMatch(r->r.mapKnowledge().equals(MapKnowledge.neutral(r.map().mapId(),r.players().stream().map(RoundSetup.PlayerSetup::id).toList())));
        Object knowledge=null;
        if(!neutral) { var byMap=new LinkedHashMap<String,Object>();for(var r:pool) { var values=new ArrayList<Double>();for(int i=0;i<10;i++)values.add(r.mapKnowledge().value(order.get(i)));byMap.put(r.map().mapId().value(),values); }knowledge=byMap; }
        var profiles=first.tactics().profiles();
        return obj("fixture",p.fixtureId().value(),"revision",p.revision(),"seed",Long.toString(p.seed()),"clubA",p.clubA().value(),"clubB",p.clubB().value(),"slots",slots,
            "callers",callers,"profileA",WorldCodec.encodeIgl(profiles.get(first.players().getFirst().side())),"profileB",WorldCodec.encodeIgl(profiles.get(first.players().get(5).side())),
            "knowledge",knowledge,"snapshotHash",p.snapshotHash(),"bestOf",p.inputs().setup().format().bestOf());
    }
    /** Rebuilds the snapshot against loaded content and verifies its hash.
     * @param v parsed JSON
     * @param base loaded content whose pool provides the round templates
     * @return the original snapshot
     * @throws IllegalArgumentException if shape is wrong or the rebuilt snapshot does not hash to the stored value
     */
    public static PreparedMatch decode(Object v,MatchInputs base) {
        var m=v instanceof Map<?,?> probe&&probe.containsKey("bestOf")?exact(v,"fixture","revision","seed","clubA","clubB","slots","callers","profileA","profileB","knowledge","snapshotHash","bestOf")
            :exact(v,"fixture","revision","seed","clubA","clubB","slots","callers","profileA","profileB","knowledge","snapshotHash");
        if(m.containsKey("bestOf"))base=ManagerMatchAdapter.withBestOf(base,integer(m,"bestOf"));
        var slots=new ArrayList<ManagerMatchAdapter.Slot>();
        for(var o:list(m,"slots")) { var x=exact(o,"id","attributes","disposition");slots.add(new ManagerMatchAdapter.Slot(new CareerPlayerId(str(x,"id")),WorldCodec.decodeAttributes(x.get("attributes")),WorldCodec.decodeDisposition(x.get("disposition")))); }
        var callers=strings(m,"callers");if(callers.size()!=2)throw new IllegalArgumentException("A series has two callers");
        ManagerMatchAdapter.KnowledgeSource knowledge=null;
        if(m.get("knowledge")!=null) {
            var byMap=new LinkedHashMap<String,List<Double>>();
            for(var e:((Map<?,?>)m.get("knowledge")).entrySet()) { var values=new ArrayList<Double>();for(var n:(List<?>)e.getValue()) { if(!(n instanceof Number num))throw new IllegalArgumentException("Expected number");values.add(num.doubleValue()); }byMap.put((String)e.getKey(),values); }
            knowledge=(mapId,slot)->{ var list=byMap.get(mapId);if(list==null)throw new IllegalArgumentException("No stored knowledge for "+mapId);return list.get(slot); };
        }
        return ManagerMatchAdapter.restore(new FixtureId(str(m,"fixture")),lngString(m,"seed"),new ClubId(str(m,"clubA")),new ClubId(str(m,"clubB")),slots,new CareerPlayerId(callers.get(0)),new CareerPlayerId(callers.get(1)),
            WorldCodec.decodeIgl(m.get("profileA")),WorldCodec.decodeIgl(m.get("profileB")),knowledge,base,lng(m,"revision"),str(m,"snapshotHash"));
    }
}
