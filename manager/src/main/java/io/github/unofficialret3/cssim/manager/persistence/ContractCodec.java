package io.github.unofficialret3.cssim.manager.persistence;
import io.github.unofficialret3.cssim.manager.contracts.*;
import io.github.unofficialret3.cssim.manager.world.*;
import java.util.*;
import static io.github.unofficialret3.cssim.manager.persistence.JsonCodec.*;
/** Lossless codec of player and coach contracts, active and ended, and of retirements. */
public final class ContractCodec {
    /** Statics only. */
    private ContractCodec() { }
    private static Map<String,Object> player(PlayerContract c) { return obj("id",c.id(),"player",c.player().value(),"club",c.club().value(),"start",c.startWeek(),"end",c.endWeek(),"weekly",c.weeklyCents()); }
    private static PlayerContract player(Object v) { var m=exact(v,"id","player","club","start","end","weekly");return new PlayerContract(str(m,"id"),new CareerPlayerId(str(m,"player")),new ClubId(str(m,"club")),integer(m,"start"),integer(m,"end"),lng(m,"weekly")); }
    private static Map<String,Object> coach(CoachContract c) { return obj("id",c.id(),"club",c.club().value(),"coach",c.coachId(),"start",c.startWeek(),"end",c.endWeek(),"weekly",c.weeklyCents()); }
    private static CoachContract coach(Object v) { var m=exact(v,"id","club","coach","start","end","weekly");return new CoachContract(str(m,"id"),new ClubId(str(m,"club")),str(m,"coach"),integer(m,"start"),integer(m,"end"),lng(m,"weekly")); }
    private static Map<String,Object> sponsor(SponsorContract c) { return obj("id",c.id(),"club",c.club().value(),"start",c.startWeek(),"end",c.endWeek(),"weekly",c.weeklyCents(),"rank",c.signedRankTenths()); }
    private static SponsorContract sponsor(Object v) { var m=exact(v,"id","club","start","end","weekly","rank");return new SponsorContract(str(m,"id"),new ClubId(str(m,"club")),integer(m,"start"),integer(m,"end"),lng(m,"weekly"),integer(m,"rank")); }
    /** Encodes all contracts.
     * @param s state
     * @return JSON-ready object
     */
    public static Map<String,Object> encode(ContractState s) {
        return obj("active",s.active().stream().map(ContractCodec::player).toList(),"ended",s.ended().stream().map(ContractCodec::player).toList(),"coaches",s.coaches().stream().map(ContractCodec::coach).toList(),"endedCoaches",s.endedCoaches().stream().map(ContractCodec::coach).toList(),
            "sponsors",s.sponsors().stream().map(ContractCodec::sponsor).toList(),"endedSponsors",s.endedSponsors().stream().map(ContractCodec::sponsor).toList());
    }
    /** Decodes and revalidates all contracts.
     * @param v parsed JSON
     * @return state
     * @throws IllegalArgumentException on shape or invariant violations such as overlapping employers
     */
    public static ContractState decode(Object v) {
        // Documents written before sponsors existed carry only the first four keys and load as careers without sponsors.
        var m=v instanceof Map<?,?> probe&&!probe.containsKey("sponsors")?exact(v,"active","ended","coaches","endedCoaches"):exact(v,"active","ended","coaches","endedCoaches","sponsors","endedSponsors");
        return new ContractState(list(m,"active").stream().map(ContractCodec::player).toList(),list(m,"ended").stream().map(ContractCodec::player).toList(),list(m,"coaches").stream().map(ContractCodec::coach).toList(),list(m,"endedCoaches").stream().map(ContractCodec::coach).toList(),
            m.containsKey("sponsors")?list(m,"sponsors").stream().map(ContractCodec::sponsor).toList():List.of(),m.containsKey("endedSponsors")?list(m,"endedSponsors").stream().map(ContractCodec::sponsor).toList():List.of());
    }
    /** Encodes retirements.
     * @param list retirements
     * @return JSON-ready array
     */
    public static List<Object> encodeRetirements(List<Retirement> list) { return list.stream().map(r->(Object)obj("player",r.player().value(),"week",r.week(),"reason",r.reason())).toList(); }
    /** Decodes retirements.
     * @param v parsed JSON array
     * @return retirements in stored order
     * @throws IllegalArgumentException on shape violations
     */
    public static List<Retirement> decodeRetirements(Object v) {
        if(!(v instanceof List<?> l))throw new IllegalArgumentException("Expected array");var out=new ArrayList<Retirement>();
        for(var o:l) { var m=exact(o,"player","week","reason");out.add(new Retirement(new CareerPlayerId(str(m,"player")),integer(m,"week"),str(m,"reason"))); }
        return out;
    }
}
