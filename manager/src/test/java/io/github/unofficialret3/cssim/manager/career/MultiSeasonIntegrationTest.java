package io.github.unofficialret3.cssim.manager.career;
import io.github.unofficialret3.cssim.batch.MatchSession;
import io.github.unofficialret3.cssim.manager.data.PrototypeRulesJson;
import io.github.unofficialret3.cssim.manager.finance.LedgerEntry;
import io.github.unofficialret3.cssim.manager.season.*;
import io.github.unofficialret3.cssim.manager.world.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
/** Acceptance on the FUNDED test card with the real engine (shortened series, never fabricated results). It proves invariants, not economic stability of the normal map. */
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class MultiSeasonIntegrationTest {
    private static CareerRunner.Result funded;
    static synchronized CareerRunner.Result funded() throws Exception {
        if(funded==null)funded=CareerRunner.run(42,ScriptedMarket.fundedCard(),ScriptedMarket.shortInputs(),3,r->{ },ScriptedMarket::firstWindow);
        return funded;
    }
    @Test @Order(1) void threeFundedSeasonsPlayEightyFourRealSeriesUnderOneCoordinator() throws Exception {
        var r=funded();var c=r.career();
        assertTrue(r.report().collapse().isEmpty(),()->r.report().collapse().toString());
        assertEquals(CareerPhase.TRANSFER_WINDOW,c.phase());assertEquals(CareerClock.of(3,4),c.clock());assertEquals(2,c.archive().size());
        var seasons=r.report().seasons();assertEquals(3,seasons.size());
        assertTrue(seasons.stream().allMatch(s->s.state().results().size()==28),"28 real series per season");
        var fixtures=new ArrayList<String>();seasons.forEach(s->s.state().results().forEach(x->fixtures.add(x.fixtureId().value())));
        assertEquals(84,fixtures.size());assertEquals(84,new HashSet<>(fixtures).size(),"fixture identities are globally unique");
        assertEquals(12,seasons.stream().mapToInt(s->s.state().tournaments().size()).sum(),"twelve weekly tournaments");
        assertEquals(java.util.stream.IntStream.rangeClosed(1,12).boxed().toList(),c.season().development().completedWeeks(),"twelve development weeks");
        assertEquals(84,c.season().ranking().history().size());
    }
    @Test @Order(2) void theScriptedMarketCoversExpiryRenewalFreeAgentCoachAndClubTransfer() throws Exception {
        var c=funded().career();var contracts=c.season().contracts();
        assertTrue(contracts.ended().stream().anyMatch(x->x.id().startsWith("legacy-")),"the original month contracts expired");
        assertTrue(contracts.active().stream().anyMatch(x->x.id().contains("ai-renew")),"AI renewals before expiry");
        assertTrue(Stream(contracts).anyMatch(id->id.equals("contract-hook-renew")),"scripted renewal");
        assertTrue(Stream(contracts).anyMatch(id->id.equals("contract-hook-fa-buyer")),"free-agent signing");
        assertTrue(contracts.coaches().stream().anyMatch(x->x.coachId().equals("coach-2")&&x.club().value().equals("club-01"))||contracts.endedCoaches().stream().anyMatch(x->x.coachId().equals("coach-2")),"coach contract");
        var sold=Stream(contracts).filter(id->id.equals("contract-hook-transfer")).findFirst();assertTrue(sold.isPresent(),"club transfer contract");
        var transfers=c.season().finance().ledgers().stream().flatMap(l->l.entries().stream()).filter(e->e.kind()==LedgerEntry.Kind.TRANSFER_OUT||e.kind()==LedgerEntry.Kind.TRANSFER_IN).toList();
        assertEquals(2,transfers.size());assertEquals(0,transfers.stream().mapToLong(LedgerEntry::amount).sum(),"the fee only moves between clubs");
        assertTrue(c.season().finance().ledger(new ClubId("club-01")).entries().stream().anyMatch(e->e.kind()==LedgerEntry.Kind.WAGE&&e.id().endsWith("coach-2")),"coach wages are booked like player wages");
    }
    /** Contract ids across active and ended player contracts. */
    private static java.util.stream.Stream<String> Stream(io.github.unofficialret3.cssim.manager.contracts.ContractState s) { return java.util.stream.Stream.concat(s.active().stream().map(x->x.id()),s.ended().stream().map(x->x.id())); }
    @Test @Order(3) void everyCentIsAccountedForAndInterClubPaymentsNetToZero() throws Exception {
        var c=funded().career();var f=c.season().finance();long start=ScriptedMarket.fundedCard().finance().startCash();long total=0,prizes=0,loansIn=0,wages=0,repay=0,fees=0,sponsors=0;
        for(var l:f.ledgers()) {
            assertEquals(start+l.entries().stream().mapToLong(LedgerEntry::amount).sum(),l.cash(),l.club().value());assertEquals(Math.max(l.cash(),0),l.allocation().total());total+=l.cash();
            for(var e:l.entries())switch(e.kind()) { case PRIZE->prizes+=e.amount();case LOAN_PAYOUT->loansIn+=e.amount();case WAGE->wages+=e.amount();case LOAN_REPAYMENT->repay+=e.amount();case SPONSOR->sponsors+=e.amount();case TRANSFER_OUT,TRANSFER_IN->fees+=e.amount();default->fail("unexpected kind "+e.kind()); }
        }
        assertEquals(0,fees);assertEquals(8*start+prizes+sponsors+loansIn+wages+repay,total,"world cash changes only by prizes, sponsors, loans and wages");assertTrue(sponsors>0);
        assertTrue(prizes>0&&wages<0);
    }
    @Test @Order(4) void anOldSeriesReplaysToTheSameEventHashAfterTheTransferAndTwoMoreSeasons() throws Exception {
        var first=funded().report().seasons().getFirst().state();var result=first.results().getFirst();
        var prepared=first.commands().stream().filter(x->x instanceof SeasonCommand.BeginMatch b&&b.match().fixtureId().equals(result.fixtureId())).map(x->((SeasonCommand.BeginMatch)x).match()).findFirst().orElseThrow();
        var replay=MatchSession.replay(prepared.inputs(),result.replayJson());int calls=0;
        while(!replay.engine().isFinished()) { replay.advance(1000,true);assertTrue(++calls<prepared.inputs().setup().format().maxTicksPerSeries()+100); }
        assertEquals(result.eventHash(),replay.engine().state().eventStream().contentHash());
    }
    @Test @Order(5) void twoIndependentJvmsWriteByteIdenticalCanonicalSummaries(@TempDir Path temp) throws Exception {
        var java=Path.of(System.getProperty("java.home"),"bin","java").toString();var cp=System.getProperty("java.class.path");
        var procs=new ArrayList<Process>();var outs=List.of(temp.resolve("a"),temp.resolve("b"));
        for(var out:outs)procs.add(new ProcessBuilder(java,"-cp",cp,ShortCareerMain.class.getName(),"42",out.toString()).redirectErrorStream(true).redirectOutput(temp.resolve(out.getFileName()+".log").toFile()).start());
        for(var p:procs)assertEquals(0,p.waitFor(),()->"child failed");
        var a=Files.readString(outs.get(0).resolve("career-summary.json"));var b=Files.readString(outs.get(1).resolve("career-summary.json"));
        assertEquals(a,b);assertEquals(funded().report().canonicalJson()+"\n",a,"the in-process run produces the same bytes");
        assertTrue(Files.exists(outs.get(0).resolve("season-3/summary.json")));assertTrue(Files.exists(outs.get(0).resolve("season-2/series")));
    }
    @Test @Order(6) void theNormalMoneyCardEndsReproduciblyWithItsCauseInsteadOfClaimingStability() throws Exception {
        var r=CareerRunner.run(42,PrototypeRulesJson.bundled(),ScriptedMarket.shortInputs(),3,x->{ });
        System.out.println("NORMAL-CARD-OUTCOME "+r.report().collapse().map(Object::toString).orElse("completed three seasons")+" clock="+r.career().clock());
        r.report().collapse().ifPresent(c->{assertTrue(c.reason().length()>0);assertTrue(c.season()>=1);});
    }
}
