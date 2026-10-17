package io.github.unofficialret3.cssim.manager.persistence;
import io.github.unofficialret3.cssim.batch.MatchSession;
import io.github.unofficialret3.cssim.engine.data.*;
import io.github.unofficialret3.cssim.manager.career.ScriptedMarket;
import io.github.unofficialret3.cssim.manager.match.*;
import io.github.unofficialret3.cssim.manager.season.SeasonCommand;
import io.github.unofficialret3.cssim.manager.tournament.FixtureId;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
class SeriesCodecsTest {
    static Object wire(Object v) { return JsonParser.parse(JsonWriter.write(v)); }
    static List<SeasonCommand.BeginMatch> begins() throws Exception { return CodecFixtures.windows().getLast().archive().getFirst().state().commands().stream().filter(c->c instanceof SeasonCommand.BeginMatch).map(c->(SeasonCommand.BeginMatch)c).toList(); }
    @Test void everyFrozenSnapshotOfASeasonIsRebuiltWithItsExactHash() throws Exception {
        var base=ScriptedMarket.shortInputs();var list=begins();assertEquals(28,list.size());
        for(var b:list) {
            var back=PreparedMatchCodec.decode(wire(PreparedMatchCodec.encode(b.match())),base);
            assertEquals(b.match().snapshotHash(),back.snapshotHash());assertEquals(b.match().playerIds(),back.playerIds());            // Map objects have identity equality across separately loaded content, so compare everything the career decides.
            var x=b.match().inputs().setup();var y=back.inputs().setup();assertEquals(x.teamA(),y.teamA());assertEquals(x.teamB(),y.teamB());assertEquals(x.format(),y.format());
            for(int i=0;i<x.mapPool().size();i++) { var r=x.mapPool().get(i);var q=y.mapPool().get(i);assertEquals(r.players(),q.players());assertEquals(r.mapKnowledge(),q.mapKnowledge());assertEquals(r.tactics(),q.tactics());assertEquals(r.map().mapId(),q.map().mapId()); }
            assertEquals(JsonWriter.write(PreparedMatchCodec.encode(b.match())),JsonWriter.write(PreparedMatchCodec.encode(back)),"re-encoding is byte-identical");
        }
    }
    @Test void aTamperedSnapshotInputOrAChangedContentPoolIsRejected() throws Exception {
        var base=ScriptedMarket.shortInputs();var p=begins().get(10).match();var json=JsonWriter.write(PreparedMatchCodec.encode(p));
        assertThrows(IllegalArgumentException.class,()->PreparedMatchCodec.decode(JsonParser.parse(json.replaceFirst("\"aim\":(\\d+\\.?\\d*)","\"aim\":99.5")),base));
        assertThrows(IllegalArgumentException.class,()->PreparedMatchCodec.decode(JsonParser.parse(json.replaceFirst("\"risk\":(-?\\d+\\.?\\d*)","\"risk\":0.123456")),base),"caller style is part of the identity");
        var m=(Map<String,Object>)new LinkedHashMap<>((Map<String,Object>)JsonParser.parse(json));m.put("snapshotHash","0".repeat(64));
        assertThrows(IllegalArgumentException.class,()->PreparedMatchCodec.decode(wire(m),base));
        var other=base.withSetup(new io.github.unofficialret3.cssim.engine.core.FullMatchSetup(base.setup().teamA(),base.setup().teamB(),base.setup().mapPool(),new io.github.unofficialret3.cssim.engine.core.MatchFormat(3,1,1,60,500_000)));
        assertThrows(IllegalArgumentException.class,()->PreparedMatchCodec.decode(wire(PreparedMatchCodec.encode(p)),other),"a different match format changes the identity");
    }
    @Test void resultsRoundTripAndTheStoredReplayStillPlaysToTheStoredEventHash() throws Exception {
        var base=ScriptedMarket.shortInputs();var season=CodecFixtures.windows().getLast().archive().getFirst().state();
        for(var r:season.results()) {
            var prepared=season.preparedFor(r.fixtureId()).orElseThrow();var rebuilt=PreparedMatchCodec.decode(wire(PreparedMatchCodec.encode(prepared)),base);
            assertEquals(r,CompletedSeriesCodec.decode(wire(CompletedSeriesCodec.encode(r)),rebuilt));
        }
        var first=season.results().getFirst();var prepared=PreparedMatchCodec.decode(wire(PreparedMatchCodec.encode(season.preparedFor(first.fixtureId()).orElseThrow())),base);
        var loaded=CompletedSeriesCodec.decode(wire(CompletedSeriesCodec.encode(first)),prepared);
        var replay=MatchSession.replay(prepared.inputs(),loaded.replayJson());while(!replay.engine().isFinished())replay.advance(1000,true);
        assertEquals(loaded.eventHash(),replay.engine().state().eventStream().contentHash());
    }
    @Test void aResultThatDisagreesWithItsSnapshotIsRefused() throws Exception {
        var base=ScriptedMarket.shortInputs();var season=CodecFixtures.windows().getLast().archive().getFirst().state();var r=season.results().getFirst();
        var prepared=season.preparedFor(r.fixtureId()).orElseThrow();var json=JsonWriter.write(CompletedSeriesCodec.encode(r));
        var swapped=r.winner().equals(prepared.clubA())?prepared.clubB().value():prepared.clubA().value();
        assertThrows(IllegalArgumentException.class,()->CompletedSeriesCodec.decode(JsonParser.parse(json.replaceFirst("\"winner\":\"[^\"]+\"","\"winner\":\""+swapped+"\"")),prepared));
        var other=season.preparedFor(season.results().get(1).fixtureId()).orElseThrow();
        assertThrows(IllegalArgumentException.class,()->CompletedSeriesCodec.decode(JsonParser.parse(json),other),"wrong snapshot");
        assertThrows(IllegalArgumentException.class,()->CompletedSeriesCodec.decode(JsonParser.parse(json.replaceFirst("\"career\":\"([^\"]+)\"","\"career\":\"intruder\"")),prepared));
    }
    @Test void everyCommandKindOfTheJournalsRoundTripsAndNewKindsForceANewCodecBranch() throws Exception {
        var base=ScriptedMarket.shortInputs();var kinds=new HashSet<String>();
        for(var c:CodecFixtures.windows()) for(var cmd:c.season().commands()) kinds.add(cmd.getClass().getSimpleName());
        for(var report:CodecFixtures.windows().getLast().archive()) {
            var results=new HashMap<FixtureId,CompletedSeries>();
            for(var r:report.state().results()) {
                var prepared=PreparedMatchCodec.decode(wire(PreparedMatchCodec.encode(report.state().preparedFor(r.fixtureId()).orElseThrow())),base);
                results.put(r.fixtureId(),CompletedSeriesCodec.decode(wire(CompletedSeriesCodec.encode(r)),prepared));
            }
            for(var cmd:report.state().commands()) {
                var back=SeasonCommandCodec.decode(wire(SeasonCommandCodec.encode(cmd)),base,results);
                assertEquals(cmd.id(),back.id());assertEquals(cmd.revision(),back.revision());assertEquals(cmd.getClass(),back.getClass());
                assertEquals(JsonWriter.write(SeasonCommandCodec.encode(cmd)),JsonWriter.write(SeasonCommandCodec.encode(back)));
            }
        }
        assertTrue(kinds.containsAll(List.of("BeginMatch","FinishMatch","NextWeek")));
        assertEquals(11,SeasonCommand.class.getPermittedSubclasses().length,"adding a command must extend SeasonCommandCodec and this test");
        // The remaining kinds are covered by direct construction.
        var club=new io.github.unofficialret3.cssim.manager.world.ClubId("club-01");
        for(SeasonCommand cmd:List.of(new SeasonCommand.Reallocate("r",1,club,new io.github.unofficialret3.cssim.manager.finance.BudgetAllocation(1,2,3)),new SeasonCommand.AcceptLoan("a",2,"o"),new SeasonCommand.DeclineInvitation("i",9,club,new io.github.unofficialret3.cssim.manager.tournament.TournamentId("s1/w04-std-t2")),new SeasonCommand.DeclineLoan("d",3,"o"),new SeasonCommand.DevGrant("g",4,club,5),
                new SeasonCommand.SetTraining("t",5,io.github.unofficialret3.cssim.manager.training.TrainingPlan.empty(2)),new SeasonCommand.SetLineup("l",6,club,List.of(new io.github.unofficialret3.cssim.manager.world.CareerPlayerId("a")),new io.github.unofficialret3.cssim.manager.world.CareerPlayerId("a")))) {
            assertEquals(cmd,SeasonCommandCodec.decode(wire(SeasonCommandCodec.encode(cmd)),base,Map.of()));
        }
    }
}
