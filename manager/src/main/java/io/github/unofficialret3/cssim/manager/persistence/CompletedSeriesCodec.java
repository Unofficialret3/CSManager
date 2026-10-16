package io.github.unofficialret3.cssim.manager.persistence;
import io.github.unofficialret3.cssim.batch.MatchStatistics.PlayerMatchStats;
import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.manager.match.*;
import io.github.unofficialret3.cssim.manager.world.*;
import java.util.*;
import static io.github.unofficialret3.cssim.manager.persistence.JsonCodec.*;
/** Stores an official result with its statlines, event hash and replay journal, and restores it against its snapshot. */
public final class CompletedSeriesCodec {
    /** Statics only. */
    private CompletedSeriesCodec() { }
    /** Encodes an official result.
     * @param r result
     * @return JSON-ready object
     */
    public static Map<String,Object> encode(CompletedSeries r) {
        return obj("fixture",r.fixtureId().value(),"snapshotHash",r.snapshotHash(),"winner",r.winner().value(),"scoreA",r.scoreA(),"scoreB",r.scoreB(),"eventHash",r.eventHash(),"replay",r.replayJson(),
            "players",r.players().stream().map(p->{ var s=p.stats();var histogram=new LinkedHashMap<String,Object>();s.multiKillHistogram().entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(e->histogram.put(Integer.toString(e.getKey()),e.getValue()));
                return obj("career",p.careerId().value(),"local",s.id().value(),"team",s.team().value(),"rounds",s.roundsPlayed(),"kills",s.enemyKills(),"teamKills",s.teamKills(),"deaths",s.deaths(),"assists",s.assists(),"damage",s.enemyFirearmDamage(),
                    "survived",s.survivedRounds(),"traded",s.tradedDeaths(),"multi",histogram,"clutchAttempts",s.clutchAttempts(),"clutchWins",s.clutchWins(),"rating",s.rating().orElse(null)); }).toList());
    }
    /** Restores the result and checks it against its snapshot.
     * @param v parsed JSON
     * @param prepared the snapshot the result belongs to
     * @return the stored result
     * @throws IllegalArgumentException if shape is wrong or the result disagrees with the snapshot
     */
    public static CompletedSeries decode(Object v,PreparedMatch prepared) {
        var m=exact(v,"fixture","snapshotHash","winner","scoreA","scoreB","eventHash","replay","players");
        if(!prepared.fixtureId().value().equals(str(m,"fixture"))||!prepared.snapshotHash().equals(str(m,"snapshotHash")))throw new IllegalArgumentException("Result does not belong to this snapshot");
        var players=new ArrayList<CompletedSeries.PlayerResult>();
        for(var o:list(m,"players")) {
            var x=exact(o,"career","local","team","rounds","kills","teamKills","deaths","assists","damage","survived","traded","multi","clutchAttempts","clutchWins","rating");var histogram=new LinkedHashMap<Integer,Integer>();
            for(var e:((Map<?,?>)x.get("multi")).entrySet()) { if(!(e.getValue() instanceof Number n))throw new IllegalArgumentException("Expected number");histogram.put(Integer.parseInt((String)e.getKey()),n.intValue()); }
            Optional<Double> rating=x.get("rating")==null?Optional.empty():Optional.of(dbl(x,"rating"));
            players.add(new CompletedSeries.PlayerResult(new CareerPlayerId(str(x,"career")),new PlayerMatchStats(new PlayerId(integer(x,"local")),new TeamId(str(x,"team")),integer(x,"rounds"),integer(x,"kills"),integer(x,"teamKills"),integer(x,"deaths"),integer(x,"assists"),dbl(x,"damage"),
                integer(x,"survived"),integer(x,"traded"),histogram,integer(x,"clutchAttempts"),integer(x,"clutchWins"),rating)));
        }
        return CompletedSeries.restore(prepared,new ClubId(str(m,"winner")),integer(m,"scoreA"),integer(m,"scoreB"),players,str(m,"eventHash"),str(m,"replay"));
    }
}
