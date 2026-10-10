package io.github.unofficialret3.cssim.manager.season;
import io.github.unofficialret3.cssim.manager.data.*;
import io.github.unofficialret3.cssim.manager.world.*;
import io.github.unofficialret3.cssim.manager.match.*;
import io.github.unofficialret3.cssim.engine.data.*;
import io.github.unofficialret3.cssim.engine.core.Attributes;
import java.util.*;
import java.nio.file.*;
import java.io.IOException;
/** Canonical month evidence, distinct from a full persistent savegame.
 * @param state completed official month
 */
public record SeasonReport(SeasonState state) {
    /** Requires a fully finished four-week month.
     * @throws NullPointerException if state is null
     * @throws IllegalArgumentException if month is not finished
     */
    public SeasonReport { Objects.requireNonNull(state);if(state.phase()!=SeasonPhase.SEASON_FINISHED||state.results().size()!=28)throw new IllegalArgumentException("Month not complete"); }
    /** Produces reproducible rules, world, brackets, ranking and outcome evidence.
     * @return canonical JSON without wall-clock measurements
     */
    public String canonicalJson() {
        return JsonWriter.write(object("schemaVersion",1,"worldSeed",Long.toString(state.seed()),"rules",JsonParser.parse(PrototypeRulesJson.write(state.rules())),"world",worldObject(),
            "phase",state.phase().name(),"revision",state.revision(),"ranking",state.ranking().ordered().stream().map(e->object("club",e.club().value(),"rating",e.rating())).toList(),
            "rankingHistory",state.ranking().history().stream().map(r->object("fixture",r.fixture().value(),"winner",r.winner().value(),"loser",r.loser().value(),"delta",r.delta())).toList(),
            "tournaments",state.tournaments().stream().map(t->object("id",t.id().value(),"week",t.week(),"major",t.major(),"seeding",t.seeding().stream().map(ClubId::value).toList(),"champion",t.champion().orElseThrow().value(),
                "fixtures",t.fixtures().stream().map(f->object("id",f.id().value(),"seed",Long.toString(f.seed()),"clubA",f.clubA().orElseThrow().value(),"clubB",f.clubB().orElseThrow().value(),"winner",f.winner().orElseThrow().value())).toList())).toList(),
            "series",state.results().stream().map(this::resultObject).toList(),"finance",financeObject()));
    }
    /** Cent ledgers, loans and open debt; every list keeps its booking order. */
    private Object financeObject() {
        var f=state.finance();
        return object("devMode",f.devMode(),"gameOver",f.gameOver().orElse(null),
            "clubs",f.ledgers().stream().map(l->object("club",l.club().value(),"cash",l.cash(),"allocation",List.of(l.allocation().transfers(),l.allocation().salaries(),l.allocation().operations()),
                "entries",l.entries().stream().map(e->object("id",e.id(),"week",e.week(),"kind",e.kind().name(),"amount",e.amount())).toList())).toList(),
            "loans",f.loans().stream().map(l->object("id",l.id(),"club",l.club().value(),"payout",l.payout(),"repayment",l.repayment(),"takenWeek",l.takenWeek(),"dueWeek",l.dueWeek(),"repaid",l.repaid())).toList());
    }
    /** Stable generated world content; roster and skill order is explicit. */
    private Object worldObject() {
        return object("clubs",state.world().clubs().stream().map(c->object("id",c.id().value(),"name",c.name(),"roster",c.activeRoster().stream().map(CareerPlayerId::value).toList(),"igl",c.designatedIgl().value())).toList(),
            "players",state.world().players().stream().map(p->object("id",p.id().value(),"name",p.name(),"age",p.age(),"attributes",attributes(p.attributes()),
                "disposition",List.of(p.disposition().aggression(),p.disposition().independence(),p.disposition().utilityFocus()),"personality",List.of(p.personality().determination(),p.personality().professionalism(),p.personality().ambition()),
                "iglProfile",object("tags",p.iglProfile().tagPreferenceOrder().stream().map(Enum::name).toList(),"risk",p.iglProfile().riskTolerance(),"adaptability",p.iglProfile().adaptability(),"patience",p.iglProfile().patience()))).toList());
    }
    /** Named skill fields avoid future ambiguity about record component order. */
    private static Object attributes(Attributes a) {
        return object("aim",a.aim(),"rifling",a.rifling(),"awping",a.awping(),"reaction",a.reaction(),"gameSense",a.gameSense(),"consistency",a.consistency(),"communication",a.communication(),"discipline",a.discipline(),"leadership",a.leadership(),"composure",a.composure());
    }
    /** Serializes every observed statline and its career association. */
    private Object resultObject(CompletedSeries r) {
        var start=state.commands().stream().filter(c->c instanceof SeasonCommand.BeginMatch b&&b.match().fixtureId().equals(r.fixtureId())).map(c->((SeasonCommand.BeginMatch)c).match()).findFirst().orElseThrow();
        return object("teamAClub",start.clubA().value(),"teamBClub",start.clubB().value(),"fixture",r.fixtureId().value(),"snapshotHash",r.snapshotHash(),"winner",r.winner().value(),"scoreA",r.scoreA(),"scoreB",r.scoreB(),"eventHash",r.eventHash(),"replay", "series/"+r.fixtureId().value()+"/replay.json",
            "players",r.players().stream().map(p->{var s=p.stats();var histogram=new LinkedHashMap<String,Object>();s.multiKillHistogram().entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(e->histogram.put(Integer.toString(e.getKey()),e.getValue()));
                return object("careerId",p.careerId().value(),"localId",s.id().value(),"localTeam",s.team().value(),"rounds",s.roundsPlayed(),"enemyKills",s.enemyKills(),"teamKills",s.teamKills(),"deaths",s.deaths(),"assists",s.assists(),"firearmDamage",s.enemyFirearmDamage(),"survivedRounds",s.survivedRounds(),"tradedDeaths",s.tradedDeaths(),"multiKills",histogram,"clutchAttempts",s.clutchAttempts(),"clutchWins",s.clutchWins(),"projectRating",s.rating().orElse(null));}).toList());
    }
    /** Writes a fresh artifact tree; existing output is never overwritten.
     * @param directory fresh output directory
     * @throws IOException if directory exists or a write fails
     * @throws NullPointerException if directory is null
     */
    public void write(Path directory) throws IOException {
        Objects.requireNonNull(directory);if(Files.exists(directory))throw new IOException("Output already exists: "+directory);
        var parent=directory.toAbsolutePath().getParent();Files.createDirectories(parent);Files.createDirectory(directory);
        Files.writeString(directory.resolve("summary.json"),canonicalJson()+"\n");Files.writeString(directory.resolve("rules.json"),PrototypeRulesJson.write(state.rules())+"\n");Files.writeString(directory.resolve("world.json"),JsonWriter.write(worldObject())+"\n");
        for(var result:state.results()) {
            Path series=directory.resolve("series").resolve(result.fixtureId().value());Files.createDirectories(series);Files.writeString(series.resolve("replay.json"),result.replayJson()+"\n");Files.writeString(series.resolve("result.json"),JsonWriter.write(resultObject(result))+"\n");
        }
    }
    /** Explicit field order makes serialization independent of lookup iteration. */
    private static Map<String,Object> object(Object... pairs) { var result=new LinkedHashMap<String,Object>();for(int i=0;i<pairs.length;i+=2)result.put((String)pairs[i],pairs[i+1]);return result; }
}
