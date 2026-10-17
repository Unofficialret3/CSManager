package io.github.unofficialret3.cssim.manager.persistence;
import io.github.unofficialret3.cssim.manager.tournament.*;
import io.github.unofficialret3.cssim.manager.world.ClubId;
import java.util.*;
import static io.github.unofficialret3.cssim.manager.persistence.JsonCodec.*;
/** Lossless codec of tournaments; seeds are decimal strings. The legacy eight-team bracket keeps its original shape, so older saves still decode. */
public final class TournamentCodec {
    /** Statics only. */
    private TournamentCodec() { }
    /** Encodes a tournament.
     * @param t tournament
     * @return JSON-ready object
     */
    public static Map<String,Object> encode(TournamentState t) {
        if(t.kind().legacy())return obj("id",t.id().value(),"week",t.week(),"major",t.major(),"seeding",t.seeding().stream().map(ClubId::value).toList(),
            "fixtures",t.fixtures().stream().map(f->obj("id",f.id().value(),"seed",Long.toString(f.seed()),"clubA",f.clubA().map(ClubId::value).orElse(null),"clubB",f.clubB().map(ClubId::value).orElse(null),"winner",f.winner().map(ClubId::value).orElse(null))).toList());
        return obj("id",t.id().value(),"week",t.week(),"kind",t.kind().name(),"tier",t.tier(),"block",t.block(),"planningSeed",Long.toString(t.planningSeed()),"seeding",t.seeding().stream().map(ClubId::value).toList(),
            "declined",t.declined().stream().map(ClubId::value).toList(),
            "fixtures",t.fixtures().stream().map(f->obj("id",f.id().value(),"seed",Long.toString(f.seed()),"clubA",f.clubA().map(ClubId::value).orElse(null),"clubB",f.clubB().map(ClubId::value).orElse(null),"winner",f.winner().map(ClubId::value).orElse(null),"stage",f.stage(),"bestOf",f.bestOf())).toList());
    }
    /** Decodes and revalidates a tournament; the result of a large-world format is rebuilt from its results and must equal the stored fixtures.
     * @param v parsed JSON
     * @return tournament
     * @throws IllegalArgumentException on shape or invariant violations
     */
    public static TournamentState decode(Object v) {
        if(v instanceof Map<?,?> probe&&probe.containsKey("kind"))return decodeLarge(v);
        var m=exact(v,"id","week","major","seeding","fixtures");var fixtures=new ArrayList<Fixture>();
        for(var f:list(m,"fixtures")) { var x=exact(f,"id","seed","clubA","clubB","winner");
            fixtures.add(new Fixture(new FixtureId(str(x,"id")),lngString(x,"seed"),optStr(x,"clubA").map(ClubId::new),optStr(x,"clubB").map(ClubId::new),optStr(x,"winner").map(ClubId::new))); }
        return new TournamentState(new TournamentId(str(m,"id")),integer(m,"week"),bool(m,"major"),strings(m,"seeding").stream().map(ClubId::new).toList(),fixtures);
    }
    /** Decodes a large-world tournament and verifies that replaying its results reproduces the stored series exactly. */
    private static TournamentState decodeLarge(Object v) {
        var m=exact(v,"id","week","kind","tier","block","planningSeed","seeding","declined","fixtures");var fixtures=new ArrayList<Fixture>();
        for(var f:list(m,"fixtures")) { var x=exact(f,"id","seed","clubA","clubB","winner","stage","bestOf");
            fixtures.add(new Fixture(new FixtureId(str(x,"id")),lngString(x,"seed"),optStr(x,"clubA").map(ClubId::new),optStr(x,"clubB").map(ClubId::new),optStr(x,"winner").map(ClubId::new),str(x,"stage"),integer(x,"bestOf"))); }
        var stored=new TournamentState(new TournamentId(str(m,"id")),integer(m,"week"),TournamentState.Kind.valueOf(str(m,"kind")),integer(m,"tier"),integer(m,"block"),lngString(m,"planningSeed"),
            strings(m,"seeding").stream().map(ClubId::new).toList(),fixtures,strings(m,"declined").stream().map(ClubId::new).toList());
        var replay=TournamentFormats.open(stored.kind(),stored.id(),stored.week(),stored.tier(),stored.block(),stored.planningSeed(),stored.seeding(),stored.declined());
        boolean progressed=true;
        while(progressed) {
            progressed=false;
            for(var f:stored.fixtures()) {
                if(f.winner().isEmpty())continue;
                var current=replay.fixture(f.id());
                if(current.winner().isPresent()||!current.ready()||!current.clubA().equals(f.clubA())||!current.clubB().equals(f.clubB()))continue;
                replay=replay.recordWinner(f.id(),f.winner().get());progressed=true;
            }
        }
        if(!replay.equals(stored))throw new IllegalArgumentException("Stored tournament differs from its replay");
        return stored;
    }
}
