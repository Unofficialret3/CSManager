package io.github.unofficialret3.cssim.manager.persistence;
import io.github.unofficialret3.cssim.engine.data.*;
import io.github.unofficialret3.cssim.manager.finance.*;
import io.github.unofficialret3.cssim.manager.ranking.RankingRules;
import io.github.unofficialret3.cssim.manager.world.ClubId;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
class StateCodecsTest {
    /** Passes a value through the real JSON writer and parser, as the database will. */
    static Object wire(Object value) { return JsonParser.parse(JsonWriter.write(value)); }
    @Test void financeRoundTripsWithAndWithoutEntriesAndInDebtAndGameOver() throws Exception {
        var states=new ArrayList<FinanceState>();for(var c:CodecFixtures.windows())states.add(c.season().finance());
        states.add(CodecFixtures.inDebt().season().finance());states.add(CodecFixtures.gameOver().season().finance());
        for(var f:states) {
            assertEquals(f,FinanceCodec.decode(wire(FinanceCodec.encode(f)),Map.of()));
            var entries=new LinkedHashMap<ClubId,List<LedgerEntry>>();for(var l:f.ledgers())entries.put(l.club(),l.entries());
            assertEquals(f,FinanceCodec.decode(wire(FinanceCodec.encode(f,false)),entries),"hot part plus stored history");
            assertEquals(JsonWriter.write(FinanceCodec.encode(f)),JsonWriter.write(FinanceCodec.encode(FinanceCodec.decode(wire(FinanceCodec.encode(f)),Map.of()))));
        }
        assertTrue(states.stream().anyMatch(f->f.debt().isPresent()));assertTrue(states.stream().anyMatch(f->f.gameOver().isPresent()));
        var json=JsonWriter.write(FinanceCodec.encode(states.getFirst()));
        assertThrows(IllegalArgumentException.class,()->FinanceCodec.decode(JsonParser.parse(json.replaceFirst("\"kind\":\"WAGE\",\"amount\":-","\"kind\":\"WAGE\",\"amount\":")),Map.of()),"a wage must stay an outflow");
        assertThrows(IllegalArgumentException.class,()->FinanceCodec.decode(JsonParser.parse(json.replaceFirst("\\{","{\"x\":1,")),Map.of()));
    }
    @Test void contractsAndRetirementsRoundTripAndKeepTheirInvariants() throws Exception {
        for(var c:CodecFixtures.windows()) {
            var s=c.season();assertEquals(s.contracts(),ContractCodec.decode(wire(ContractCodec.encode(s.contracts()))));
            assertEquals(s.retirements(),io.github.unofficialret3.cssim.manager.persistence.ContractCodec.decodeRetirements(wire(io.github.unofficialret3.cssim.manager.persistence.ContractCodec.encodeRetirements(s.retirements()))));
        }
        var last=CodecFixtures.windows().getLast().season().contracts();assertFalse(last.ended().isEmpty());assertFalse(last.coaches().isEmpty()&&last.endedCoaches().isEmpty());
        var json=JsonWriter.write(ContractCodec.encode(last));
        var active=last.active().getFirst();
        // Two overlapping employers for one player are rejected by the record invariant, not by the codec.
        var twin=json.replaceFirst("\"active\":\\[","\"active\":[{\"id\":\"twin\",\"player\":\""+active.player().value()+"\",\"club\":\"club-08x\",\"start\":"+active.startWeek()+",\"end\":"+active.endWeek()+",\"weekly\":1},");
        assertThrows(IllegalArgumentException.class,()->ContractCodec.decode(JsonParser.parse(twin)));
    }
    @Test void marketRoundTripsAndRejectsATamperedRuleCard() throws Exception {
        for(var c:CodecFixtures.windows()) {
            var t=c.transfers();assertEquals(t,TransferCodec.decode(wire(TransferCodec.encode(t,true)),List.of()));
            assertEquals(t,TransferCodec.decode(wire(TransferCodec.encode(t,false)),t.history()),"hot part plus stored decisions");
        }
        var t=CodecFixtures.windows().getLast().transfers();assertFalse(t.history().isEmpty());
        var json=JsonWriter.write(TransferCodec.encode(t,true));
        assertThrows(IllegalArgumentException.class,()->TransferCodec.decode(JsonParser.parse(json.replace("\"minimumWageBase\":50000","\"minimumWageBase\":50001")),List.of()));
    }
    @Test void rankingIsRebuiltFromItsHistoryAndEveryDeltaIsChecked() throws Exception {
        for(var c:CodecFixtures.windows()) {
            var s=c.season();var rules=new RankingRules(s.rules().initialRating(),s.rules().rankingK(),s.rules().rankingScale());
            var history=s.ranking().history().stream().map(RankingCodec::encodeResult).toList();
            assertEquals(s.ranking(),RankingCodec.decode(wire(RankingCodec.encodeHot(s.ranking())),rules,(List<?>)wire(history)));
            var bad=new ArrayList<Object>((List<?>)wire(history));var first=new LinkedHashMap<String,Object>((Map<String,Object>)bad.getFirst());first.put("delta",((Number)first.get("delta")).intValue()+1);bad.set(0,first);
            assertThrows(IllegalArgumentException.class,()->RankingCodec.decode(wire(RankingCodec.encodeHot(s.ranking())),rules,bad));
            var shifted=new LinkedHashMap<String,Object>(RankingCodec.encodeHot(s.ranking()));
            assertEquals(s.ranking(),RankingCodec.decode(wire(shifted),rules,(List<?>)wire(history)));
        }
    }
    @Test void tournamentsAndTrainingRoundTrip() throws Exception {
        for(var c:CodecFixtures.windows()) {
            var s=c.season();for(var t:s.tournaments())assertEquals(t,TournamentCodec.decode(wire(TournamentCodec.encode(t))));
            for(var o:s.trainingOrders())assertEquals(o,TrainingCodec.decodeOrder(wire(TrainingCodec.encodeOrder(o))));
            for(var p:s.trainingPlans())assertEquals(p,TrainingCodec.decodePlan(wire(TrainingCodec.encodePlan(p))));
        }
        assertFalse(CodecFixtures.windows().getLast().season().trainingOrders().isEmpty());
    }
    @Test void developmentIsSplitIntoHotStateAndReportsAndRebuiltExactly() throws Exception {
        for(var c:CodecFixtures.windows()) {
            var d=c.season().development();var reports=new ArrayList<io.github.unofficialret3.cssim.manager.development.DevelopmentReport>();
            for(var r:d.reports()) { var back=DevelopmentCodec.decodeReport(wire(DevelopmentCodec.encodeReport(r)));assertEquals(r,back);reports.add(back); }
            assertEquals(d,DevelopmentCodec.decode(wire(DevelopmentCodec.encodeHot(d)),reports));
            assertFalse(JsonWriter.write(DevelopmentCodec.encodeHot(d)).contains("inputDigest"),"the hot part holds no reports");
        }
        assertEquals(java.util.stream.IntStream.rangeClosed(1,8).boxed().toList(),CodecFixtures.windows().getLast().season().development().completedWeeks());
    }
    @Test void everyJournaledCareerCommandRoundTripsAndNewKindsForceANewCodecBranch() {
        var club=new io.github.unofficialret3.cssim.manager.world.ClubId("club-01");var p=new io.github.unofficialret3.cssim.manager.world.CareerPlayerId("player-001");
        var offer=new io.github.unofficialret3.cssim.manager.transfer.ContractOffer("o",club,p,1,8,Optional.empty(),0,1,2,0);
        var all=List.<io.github.unofficialret3.cssim.manager.career.CareerCommand>of(new io.github.unofficialret3.cssim.manager.career.CareerCommand.StartNextSeason("a",1),
            new io.github.unofficialret3.cssim.manager.career.CareerCommand.SetActiveRoster("b",2,club,List.of(p),p),new io.github.unofficialret3.cssim.manager.career.CareerCommand.SubmitOffer("c",3,offer),
            new io.github.unofficialret3.cssim.manager.career.CareerCommand.WithdrawOffer("d",4,"o"),new io.github.unofficialret3.cssim.manager.career.CareerCommand.ResolveOffers("e",5),
            new io.github.unofficialret3.cssim.manager.career.CareerCommand.AcceptSale("f",6,"o"),new io.github.unofficialret3.cssim.manager.career.CareerCommand.AcceptPlayerTerms("g",7,"o"),
            new io.github.unofficialret3.cssim.manager.career.CareerCommand.CompleteTransfer("h",8,"o"),new io.github.unofficialret3.cssim.manager.career.CareerCommand.SignCoach("i",9,club,"coach-1",50_000,8),
            new io.github.unofficialret3.cssim.manager.career.CareerCommand.ReleaseCoach("j",10,club),new io.github.unofficialret3.cssim.manager.career.CareerCommand.ReleasePlayer("k",11,club,p),new io.github.unofficialret3.cssim.manager.career.CareerCommand.RebootClub("l",12,club),
            new io.github.unofficialret3.cssim.manager.career.CareerCommand.SetVetoPreferences("q",17,List.of("Map1"),List.of("Map2")),new io.github.unofficialret3.cssim.manager.career.CareerCommand.UpgradeHq("p",16),new io.github.unofficialret3.cssim.manager.career.CareerCommand.UpgradeScouting("m",13),new io.github.unofficialret3.cssim.manager.career.CareerCommand.OrderScouting("n",14,p),new io.github.unofficialret3.cssim.manager.career.CareerCommand.CancelScouting("o",15,p));
        for(var c:all)assertEquals(c,CareerCommandCodec.decode(wire(CareerCommandCodec.encode(c))));
        assertEquals(all.size()+1,io.github.unofficialret3.cssim.manager.career.CareerCommand.class.getPermittedSubclasses().length,"ApplySeason is journaled by its season; every other kind needs a codec branch and a line here");
    }
}
