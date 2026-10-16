package io.github.unofficialret3.cssim.manager.persistence;
import io.github.unofficialret3.cssim.manager.ranking.*;
import io.github.unofficialret3.cssim.manager.tournament.FixtureId;
import io.github.unofficialret3.cssim.manager.world.ClubId;
import java.util.*;
import static io.github.unofficialret3.cssim.manager.persistence.JsonCodec.*;
/** Codec of the ranking: the table is rebuilt by replaying the stored results, which verifies every stored delta. */
public final class RankingCodec {
    /** Statics only. */
    private RankingCodec() { }
    /** Encodes the hot part: current ratings, which must equal the replay of the history.
     * @param t table
     * @return JSON-ready object
     */
    public static Map<String,Object> encodeHot(RankingTable t) { return obj("entries",t.entries().stream().map(e->obj("club",e.club().value(),"rating",e.rating())).toList()); }
    /** Encodes one result of the append-only history.
     * @param r result
     * @return JSON-ready object
     */
    public static Map<String,Object> encodeResult(RankingTable.Result r) { return obj("fixture",r.fixture().value(),"winner",r.winner().value(),"loser",r.loser().value(),"delta",r.delta()); }
    /** Rebuilds the table from its rules and results and checks it against the stored ratings.
     * @param hot stored current ratings
     * @param rules rating parameters of the career
     * @param history results in completion order
     * @return table equal to the stored one
     * @throws IllegalArgumentException if a delta or the final ratings disagree with the stored values
     */
    public static RankingTable decode(Object hot,RankingRules rules,List<?> history) {
        var m=exact(hot,"entries");var clubs=new ArrayList<ClubId>();for(var e:list(m,"entries"))clubs.add(new ClubId(str(exact(e,"club","rating"),"club")));
        var table=RankingTable.initial(clubs,rules);
        for(var r:history) {
            var x=exact(r,"fixture","winner","loser","delta");var update=table.apply(new FixtureId(str(x,"fixture")),new ClubId(str(x,"winner")),new ClubId(str(x,"loser")));
            if(update.winnerAfter()-update.winnerBefore()!=integer(x,"delta"))throw new IllegalArgumentException("Stored ranking delta disagrees for "+str(x,"fixture"));
            table=update.table();
        }
        for(var e:list(m,"entries")) { var x=exact(e,"club","rating");if(table.rating(new ClubId(str(x,"club")))!=integer(x,"rating"))throw new IllegalArgumentException("Stored rating disagrees with the replayed history"); }
        return table;
    }
}
