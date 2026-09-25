package io.github.unofficialret3.cssim.batch;

import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.data.JsonWriter;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;

/** Full-series reports derived from existing events, not round-only metrics. */
public final class MatchExport {
    /** Static report consumer only. */
    private MatchExport() { }
    /** Returns a stable player/team lookup independent of current sides.
     * @param setup persistent roster definitions
     * @return roster-order lookup
     */
    public static Map<PlayerId,TeamId> roster(FullMatchSetup setup) {
        var result=new LinkedHashMap<PlayerId,TeamId>();
        for(var team:List.of(setup.teamA(),setup.teamB()))for(var id:team.players())result.put(id,team.id());return result;
    }
    /** Renders completed-round stats; safe during play because incomplete rounds are excluded.
     * @param session owning session
     * @return human-readable score/statistics report
     */
    public static String summary(MatchSession session) {
        var engine=session.engine();var inputs=session.inputs();
        var rounds=MatchStatistics.reduceRounds(engine.state().eventStream().events(),roster(inputs.setup()));
        var stats=rounds.isEmpty()?List.<MatchStatistics.PlayerMatchStats>of():MatchStatistics.aggregate(rounds,Optional.of(inputs.rating()));
        var text=new StringBuilder(engine.isFinished()?(engine.isAborted()?"Series aborted\n":"Series complete\n"):"Series in progress\n");
        text.append("Series score: ").append(engine.seriesScore().wins(inputs.setup().teamA().id())).append(" – ")
                .append(engine.seriesScore().wins(inputs.setup().teamB().id())).append('\n');
        for(var p:stats)text.append(String.format(Locale.ROOT,"%s player %d: %d/%d/%d  ADR %.1f  clutch %d/%d  rating %s%n",
                p.team().value(),p.id().value(),p.enemyKills(),p.deaths(),p.assists(),p.adr(),p.clutchWins(),p.clutchAttempts(),
                p.rating().map(v->String.format(Locale.ROOT,"%.2f",v)).orElse("N/A")));
        return text.toString();
    }
    /** Writes a finished series into a fresh directory, including replay and encounter samples.
     * @param directory new output directory
     * @param session finished live session
     * @throws IOException if output cannot be written
     * @throws IllegalArgumentException if output exists
     * @throws IllegalStateException if the session is unfinished
     */
    public static void write(Path directory,MatchSession session) throws IOException {
        if(!session.engine().isFinished())throw new IllegalStateException("Finish the series before exporting");
        if(Files.exists(directory))throw new IllegalArgumentException("Output already exists: "+directory);
        Files.createDirectories(directory);
        var engine=session.engine();var events=engine.state().eventStream().events();
        var rounds=MatchStatistics.reduceRounds(events,roster(session.inputs().setup()));
        var players=rounds.isEmpty()?List.<MatchStatistics.PlayerMatchStats>of():MatchStatistics.aggregate(rounds,Optional.of(session.inputs().rating()));
        var text=new StringBuilder("team,player,rounds,kills,team_kills,deaths,assists,adr,survived,traded_deaths,clutch_attempts,clutch_wins,rating\n");
        for(var p:players)text.append(String.format(Locale.ROOT,"%s,%d,%d,%d,%d,%d,%d,%.9f,%d,%d,%d,%d,%s%n",p.team().value(),p.id().value(),
                p.roundsPlayed(),p.enemyKills(),p.teamKills(),p.deaths(),p.assists(),p.adr(),p.survivedRounds(),p.tradedDeaths(),p.clutchAttempts(),p.clutchWins(),p.rating().map(Object::toString).orElse("")));
        Files.writeString(directory.resolve("players.csv"),text);
        text=new StringBuilder("team,player,spend,awards,end_balance\n");
        for(var p:MatchStatistics.reduceEconomy(events))text.append(p.team().value()).append(',').append(p.id().value()).append(',')
                .append(p.totalSpend()).append(',').append(p.totalAwards()).append(',').append(p.endBalance()).append('\n');
        Files.writeString(directory.resolve("economy.csv"),text);
        text=new StringBuilder("map_index,round_index,winner_side,reason\n");
        for(var r:rounds)text.append(r.context().mapIndex()).append(',').append(r.context().roundIndex()).append(',')
                .append(r.outcome().winner()).append(',').append(r.outcome().reason()).append('\n');
        Files.writeString(directory.resolve("rounds.csv"),text);
        Files.writeString(directory.resolve("encounters.csv"),encounters(events));
        Files.writeString(directory.resolve("summary.txt"),summary(session));
        if(!session.replaying()) Files.writeString(directory.resolve("replay.json"),session.saveReplay());
        var result=new LinkedHashMap<String,Object>();result.put("pool",session.inputs().name());result.put("diagnostic",session.inputs().diagnostic());
        result.put("aborted",engine.isAborted());result.put("winner",engine.seriesWinner().map(TeamId::value).orElse(""));
        result.put("completedRounds",rounds.size());result.put("eventHash",engine.state().eventStream().contentHash());
        result.put("limitations","ADR is firearm-only. Rating is project-defined. Encounter rows are dependent within maps/series. No professional or map-playability acceptance.");
        Files.writeString(directory.resolve("result.json"),JsonWriter.write(result));
    }
    /** Reports first actual acquisition/damage per completed round; blanks mean no event. */
    private static String encounters(List<Event> events) {
        var text=new StringBuilder("map_index,round_index,duration_s,first_contact_s,first_damage_s\n");
        RoundContext context=null;Integer contact=null,damage=null;
        for(var event:events) {
            if(event instanceof RoundLifecycle b && b.kind()==RoundLifecycle.Kind.STARTED) { context=b.context();contact=null;damage=null; }
            else if(context!=null && event instanceof CombatActivity c && c.kind()==CombatActivity.Kind.ACQUIRED && contact==null)contact=c.tickIndex();
            else if(context!=null && event instanceof Damage d && damage==null)damage=d.tickIndex();
            else if(context!=null && event instanceof RoundLifecycle b && b.kind()==RoundLifecycle.Kind.COMPLETED) {
                text.append(context.mapIndex()).append(',').append(context.roundIndex()).append(',').append((b.tickIndex()-context.startTick())*.1).append(',')
                        .append(contact==null?"":Double.toString((contact-context.startTick())*.1)).append(',')
                        .append(damage==null?"":Double.toString((damage-context.startTick())*.1)).append('\n');context=null;
            }
        }
        return text.toString();
    }
}
