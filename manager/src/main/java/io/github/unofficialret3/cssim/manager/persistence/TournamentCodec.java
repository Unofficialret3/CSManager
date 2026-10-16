package io.github.unofficialret3.cssim.manager.persistence;
import io.github.unofficialret3.cssim.manager.tournament.*;
import io.github.unofficialret3.cssim.manager.world.ClubId;
import java.util.*;
import static io.github.unofficialret3.cssim.manager.persistence.JsonCodec.*;
/** Lossless codec of tournament brackets; seeds are decimal strings. */
public final class TournamentCodec {
    /** Statics only. */
    private TournamentCodec() { }
    /** Encodes a bracket.
     * @param t tournament
     * @return JSON-ready object
     */
    public static Map<String,Object> encode(TournamentState t) {
        return obj("id",t.id().value(),"week",t.week(),"major",t.major(),"seeding",t.seeding().stream().map(ClubId::value).toList(),
            "fixtures",t.fixtures().stream().map(f->obj("id",f.id().value(),"seed",Long.toString(f.seed()),"clubA",f.clubA().map(ClubId::value).orElse(null),"clubB",f.clubB().map(ClubId::value).orElse(null),"winner",f.winner().map(ClubId::value).orElse(null))).toList());
    }
    /** Decodes and revalidates a bracket.
     * @param v parsed JSON
     * @return tournament
     * @throws IllegalArgumentException on shape or invariant violations
     */
    public static TournamentState decode(Object v) {
        var m=exact(v,"id","week","major","seeding","fixtures");var fixtures=new ArrayList<Fixture>();
        for(var f:list(m,"fixtures")) { var x=exact(f,"id","seed","clubA","clubB","winner");
            fixtures.add(new Fixture(new FixtureId(str(x,"id")),lngString(x,"seed"),optStr(x,"clubA").map(ClubId::new),optStr(x,"clubB").map(ClubId::new),optStr(x,"winner").map(ClubId::new))); }
        return new TournamentState(new TournamentId(str(m,"id")),integer(m,"week"),bool(m,"major"),strings(m,"seeding").stream().map(ClubId::new).toList(),fixtures);
    }
}
