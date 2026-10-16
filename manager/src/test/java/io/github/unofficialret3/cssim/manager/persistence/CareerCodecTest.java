package io.github.unofficialret3.cssim.manager.persistence;
import io.github.unofficialret3.cssim.manager.career.*;
import io.github.unofficialret3.cssim.manager.match.ManagerMatchAdapter;
import io.github.unofficialret3.cssim.manager.season.*;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
class CareerCodecTest {
    static List<CareerState> states() throws Exception {
        var list=new ArrayList<CareerState>();
        list.add(CodecFixtures.fresh(Optional.empty()));list.add(CodecFixtures.fresh(Optional.of(new io.github.unofficialret3.cssim.manager.world.ClubId("club-01"))));
        list.addAll(CodecFixtures.windows());list.add(CodecFixtures.inDebt());list.add(CodecFixtures.gameOver());
        var w=CodecFixtures.windows().getFirst();
        list.add(CareerCoordinator.apply(w,new CareerCommand.StartNextSeason("next",w.revision())));
        return list;
    }
    static String evidence(CareerState c) { var all=new ArrayList<SeasonReport>(c.archive());if(c.season().phase()==SeasonPhase.SEASON_FINISHED)all.add(new SeasonReport(c.season()));return new CareerReport(c,all,Optional.empty()).canonicalJson(); }
    @Test void everyStableStateRoundTripsWithByteIdenticalReEncoding() throws Exception {
        var base=io.github.unofficialret3.cssim.manager.career.ScriptedMarket.shortInputs();
        for(var c:states()) {
            var image=CareerCodec.split(c);var joined=CareerCodec.join(image,base);
            assertEquals(image,CareerCodec.split(joined),"re-encoding is byte-identical");
            assertEquals(c.revision(),joined.revision());assertEquals(c.clock(),joined.clock());assertEquals(c.phase(),joined.phase());assertEquals(c.transfers(),joined.transfers());assertEquals(c.commands(),joined.commands());
            var a=c.season();var b=joined.season();
            assertEquals(a.world(),b.world());assertEquals(a.finance(),b.finance());assertEquals(a.contracts(),b.contracts());assertEquals(a.ranking(),b.ranking());assertEquals(a.development(),b.development());assertEquals(a.tournaments(),b.tournaments());
            assertEquals(a.results(),b.results());assertEquals(a.retirements(),b.retirements());assertEquals(a.trainingOrders(),b.trainingOrders());assertEquals(a.phase(),b.phase());assertEquals(a.rules(),b.rules());assertEquals(a.commands().size(),b.commands().size());
            assertEquals(c.archive().size(),joined.archive().size());
            for(int i=0;i<c.archive().size();i++)assertEquals(c.archive().get(i).canonicalJson(),joined.archive().get(i).canonicalJson(),"archived season "+(i+1));
            assertEquals(evidence(c),evidence(joined),"the canonical evidence is identical");
        }
    }
    @Test void theHotDocumentDoesNotGrowWithHistory() throws Exception {
        var w2=CareerCodec.split(CodecFixtures.windows().getLast());var w1=CareerCodec.split(CodecFixtures.windows().getFirst());
        long history=w2.results().stream().mapToLong(r->r.payload().length()).sum()+w2.reports().stream().mapToLong(r->r.payload().length()).sum()+w2.ledger().stream().mapToLong(r->r.payload().length()).sum();
        System.out.println("CODEC-SIZES hot1="+w1.hot().length()+" hot2="+w2.hot().length()+" history2="+history);
        assertTrue(w2.hot().length()<history/4,"hot "+w2.hot().length()+" vs history "+history);
        assertFalse(w2.hot().contains("\"inputDigest\""));assertFalse(w2.hot().contains("\"replay\""));
        assertEquals(56,w2.results().size());assertEquals(2,w2.results().stream().map(r->r.season()).distinct().count());
    }
    @Test void aRunningSeriesCannotBeStored() throws Exception {
        var base=ScriptedMarket.shortInputs();var c=CareerState.initial(42,ScriptedMarket.fundedCard(),Optional.empty(),io.github.unofficialret3.cssim.manager.development.DevelopmentRulesJson.bundled(),base.setup().mapPool().stream().map(x->x.map().mapId().value()).toList());var s=c.season();var f=s.nextFixture().orElseThrow();
        var p=ManagerMatchAdapter.prepare(s.world(),s.development(),f,s.controlledClub(),base,s.revision());
        var running=CareerCoordinator.apply(c,new CareerCommand.ApplySeason("b",c.revision(),new SeasonCommand.BeginMatch("begin",s.revision(),p)));
        assertThrows(IllegalArgumentException.class,()->CareerCodec.split(running));
    }
    @Test void missingOrAlteredHistoryIsDetected() throws Exception {
        var base=ScriptedMarket.shortInputs();var image=CareerCodec.split(CodecFixtures.windows().getLast());
        var fewerLedger=new CareerImage(image.hot(),image.ledger().subList(0,image.ledger().size()-1),image.results(),image.ranking(),image.reports(),image.journal(),image.outcomes());
        assertThrows(IllegalArgumentException.class,()->CareerCodec.join(fewerLedger,base));
        var fewerResults=new CareerImage(image.hot(),image.ledger(),image.results().subList(1,image.results().size()),image.ranking(),image.reports(),image.journal(),image.outcomes());
        assertThrows(IllegalArgumentException.class,()->CareerCodec.join(fewerResults,base));
        var r0=image.results().getFirst();var tampered=new ArrayList<>(image.results());tampered.set(0,new CareerImage.ResultRow(r0.fixtureId(),r0.seq(),r0.season(),r0.winner(),r0.eventHash(),r0.payload().replace("\"scoreA\":2","\"scoreA\":0"),r0.sha256()));
        var bad=new CareerImage(image.hot(),image.ledger(),tampered,image.ranking(),image.reports(),image.journal(),image.outcomes());
        assertThrows(IllegalArgumentException.class,()->CareerCodec.join(bad,base),"the stored digest no longer matches");
        var shortReports=new CareerImage(image.hot(),image.ledger(),image.results(),image.ranking(),image.reports().subList(0,3),image.journal(),image.outcomes());
        assertThrows(IllegalArgumentException.class,()->CareerCodec.join(shortReports,base));
    }
}
