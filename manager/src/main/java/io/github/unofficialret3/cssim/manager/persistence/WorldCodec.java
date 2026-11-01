package io.github.unofficialret3.cssim.manager.persistence;
import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.igl.IglProfile;
import io.github.unofficialret3.cssim.engine.tactics.TacticArchetype;
import io.github.unofficialret3.cssim.manager.world.*;
import java.util.*;
import static io.github.unofficialret3.cssim.manager.persistence.JsonCodec.*;
/** Lossless codec of the world: clubs with active and registered rosters, and the central player register. */
public final class WorldCodec {
    /** Statics only. */
    private WorldCodec() { }
    /** Encodes the world with explicit field order.
     * @param world world to store
     * @return JSON-ready object
     */
    public static Map<String,Object> encode(WorldState world) {
        return obj("clubs",world.clubs().stream().map(WorldCodec::encodeClub).toList(),"players",world.players().stream().map(WorldCodec::encodePlayer).toList());
    }
    /** Decodes and revalidates a world through the record invariants.
     * @param value parsed JSON
     * @return equal world
     * @throws IllegalArgumentException if shape, types or invariants are violated
     */
    public static WorldState decode(Object value) {
        var m=exact(value,"clubs","players");var clubs=new ArrayList<Club>();var players=new ArrayList<CareerPlayer>();
        for(var c:list(m,"clubs"))clubs.add(decodeClub(c));
        for(var p:list(m,"players"))players.add(decodePlayer(p));
        return new WorldState(clubs,players);
    }
    private static Map<String,Object> encodeClub(Club c) {
        return obj("id",c.id().value(),"name",c.name(),"active",c.activeRoster().stream().map(CareerPlayerId::value).toList(),"igl",c.designatedIgl().value(),"registered",c.registeredRoster().stream().map(CareerPlayerId::value).toList());
    }
    private static Club decodeClub(Object value) {
        var m=exact(value,"id","name","active","igl","registered");
        return new Club(new ClubId(str(m,"id")),str(m,"name"),strings(m,"active").stream().map(CareerPlayerId::new).toList(),new CareerPlayerId(str(m,"igl")),strings(m,"registered").stream().map(CareerPlayerId::new).toList());
    }
    /** Encodes match attributes.
     * @param a attributes
     * @return JSON-ready object
     */
    public static Map<String,Object> encodeAttributes(Attributes a) { return obj("aim",a.aim(),"rifling",a.rifling(),"awping",a.awping(),"reaction",a.reaction(),"gameSense",a.gameSense(),"consistency",a.consistency(),"communication",a.communication(),"discipline",a.discipline(),"leadership",a.leadership(),"composure",a.composure()); }
    /** Decodes match attributes.
     * @param v parsed JSON
     * @return attributes
     * @throws IllegalArgumentException on shape or range violations
     */
    public static Attributes decodeAttributes(Object v) { var a=exact(v,"aim","rifling","awping","reaction","gameSense","consistency","communication","discipline","leadership","composure");return new Attributes(dbl(a,"aim"),dbl(a,"rifling"),dbl(a,"awping"),dbl(a,"reaction"),dbl(a,"gameSense"),dbl(a,"consistency"),dbl(a,"communication"),dbl(a,"discipline"),dbl(a,"leadership"),dbl(a,"composure")); }
    /** Encodes a disposition.
     * @param d disposition
     * @return JSON-ready object
     */
    public static Map<String,Object> encodeDisposition(Disposition d) { return obj("aggression",d.aggression(),"independence",d.independence(),"utilityFocus",d.utilityFocus()); }
    /** Decodes a disposition.
     * @param v parsed JSON
     * @return disposition
     * @throws IllegalArgumentException on shape or range violations
     */
    public static Disposition decodeDisposition(Object v) { var d=exact(v,"aggression","independence","utilityFocus");return new Disposition(dbl(d,"aggression"),dbl(d,"independence"),dbl(d,"utilityFocus")); }
    /** Encodes a caller style.
     * @param i profile
     * @return JSON-ready object
     */
    public static Map<String,Object> encodeIgl(IglProfile i) { return obj("tags",i.tagPreferenceOrder().stream().map(Enum::name).toList(),"risk",i.riskTolerance(),"adaptability",i.adaptability(),"patience",i.patience()); }
    /** Decodes a caller style.
     * @param v parsed JSON
     * @return profile
     * @throws IllegalArgumentException on shape or range violations
     */
    public static IglProfile decodeIgl(Object v) { var i=exact(v,"tags","risk","adaptability","patience");var tags=new ArrayList<TacticArchetype>();for(var t:strings(i,"tags"))tags.add(TacticArchetype.valueOf(t));return new IglProfile(tags,dbl(i,"risk"),dbl(i,"adaptability"),dbl(i,"patience")); }
    /** Encodes one career.
     * @param p player
     * @return JSON-ready object
     */
    public static Map<String,Object> encodePlayer(CareerPlayer p) {
        var a=p.attributes();var d=p.disposition();var q=p.personality();var i=p.iglProfile();
        var out=obj("id",p.id().value(),"name",p.name(),"age",p.age(),
            "attributes",obj("aim",a.aim(),"rifling",a.rifling(),"awping",a.awping(),"reaction",a.reaction(),"gameSense",a.gameSense(),"consistency",a.consistency(),"communication",a.communication(),"discipline",a.discipline(),"leadership",a.leadership(),"composure",a.composure()),
            "disposition",obj("aggression",d.aggression(),"independence",d.independence(),"utilityFocus",d.utilityFocus()),
            "personality",obj("determination",q.determination(),"professionalism",q.professionalism(),"ambition",q.ambition()),
            "iglProfile",obj("tags",i.tagPreferenceOrder().stream().map(Enum::name).toList(),"risk",i.riskTolerance(),"adaptability",i.adaptability(),"patience",i.patience()));
        if(!p.firstName().isBlank())out.put("first",p.firstName());if(!p.lastName().isBlank())out.put("last",p.lastName());
        return out;
    }
    /** Decodes one career.
     * @param value parsed JSON
     * @return equal player
     * @throws IllegalArgumentException if shape, types or invariants are violated
     */
    public static CareerPlayer decodePlayer(Object value) {
        var allowed=new ArrayList<>(List.of("id","name","age","attributes","disposition","personality","iglProfile"));if(value instanceof Map<?,?> raw){ if(raw.containsKey("first"))allowed.add("first");if(raw.containsKey("last"))allowed.add("last"); }
        var m=exact(value,allowed.toArray(String[]::new));
        var a=exact(m.get("attributes"),"aim","rifling","awping","reaction","gameSense","consistency","communication","discipline","leadership","composure");
        var d=exact(m.get("disposition"),"aggression","independence","utilityFocus");var q=exact(m.get("personality"),"determination","professionalism","ambition");
        var i=exact(m.get("iglProfile"),"tags","risk","adaptability","patience");
        var tags=new ArrayList<TacticArchetype>();for(var t:strings(i,"tags"))tags.add(TacticArchetype.valueOf(t));
        return new CareerPlayer(new CareerPlayerId(str(m,"id")),str(m,"name"),integer(m,"age"),
            new Attributes(dbl(a,"aim"),dbl(a,"rifling"),dbl(a,"awping"),dbl(a,"reaction"),dbl(a,"gameSense"),dbl(a,"consistency"),dbl(a,"communication"),dbl(a,"discipline"),dbl(a,"leadership"),dbl(a,"composure")),
            new Disposition(dbl(d,"aggression"),dbl(d,"independence"),dbl(d,"utilityFocus")),new Personality(dbl(q,"determination"),dbl(q,"professionalism"),dbl(q,"ambition")),
            new IglProfile(tags,dbl(i,"risk"),dbl(i,"adaptability"),dbl(i,"patience")),m.containsKey("first")?str(m,"first"):"",m.containsKey("last")?str(m,"last"):"");
    }
}
