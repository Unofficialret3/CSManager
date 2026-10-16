package io.github.unofficialret3.cssim.manager.career;
import io.github.unofficialret3.cssim.batch.*;
import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.manager.data.*;
import io.github.unofficialret3.cssim.manager.development.DevelopmentRulesJson;
import io.github.unofficialret3.cssim.manager.finance.*;
import io.github.unofficialret3.cssim.manager.match.ManagerMatchAdapter;
import io.github.unofficialret3.cssim.manager.season.*;
import io.github.unofficialret3.cssim.manager.world.ClubId;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
/** Rollover tests run on a clearly named FUNDED test map; they prove calendar and ownership invariants, not long-term solvency. */
class SeasonRolloverTest {
    static MatchInputs content;
    static MatchInputs shortContent() throws Exception {
        if(content==null) { var base=MatchInputs.load("diagnostic",3);var s=base.setup();
            content=base.withSetup(new FullMatchSetup(s.teamA(),s.teamB(),s.mapPool(),new MatchFormat(3,1,1,120,500_000))); }
        return content;
    }
    /** FUNDED test card: 100,000.00 per club; everything else is the bundled prototype. */
    static PrototypeRules funded() throws Exception {
        var b=PrototypeRulesJson.bundled();var f=b.finance();
        return new PrototypeRules(b.schemaVersion(),b.generatorVersion(),b.teams(),b.weeks(),b.bestOf(),b.initialRating(),b.rankingK(),b.rankingScale(),
            new FinanceRules(10_000_000,f.weeklyWage(),f.regularWinner(),f.regularFinalist(),f.regularSemifinalist(),f.majorWinner(),f.majorFinalist(),f.majorSemifinalist(),4_000_000,4_000_000,2_000_000,f.loanPayout(),f.loanMaxOutstanding(),f.loanFeeBasisPoints(),f.loanTermWeeks()));
    }
    static CareerState fresh(PrototypeRules rules,Optional<ClubId> human) throws Exception {
        var maps=shortContent().setup().mapPool().stream().map(m->m.map().mapId().value()).toList();
        return CareerState.initial(42,rules,human,DevelopmentRulesJson.bundled(),maps,io.github.unofficialret3.cssim.manager.contracts.EconomyRules.none());
    }
    static CareerState playNext(CareerState c) throws Exception {
        var s=c.season();var fixture=s.nextFixture().orElseThrow();
        var prepared=ManagerMatchAdapter.prepare(s.world(),s.development(),fixture,s.controlledClub(),shortContent(),s.revision());
        c=CareerCoordinator.apply(c,new CareerCommand.ApplySeason("c-begin-"+fixture.id().value(),c.revision(),new SeasonCommand.BeginMatch("begin-"+fixture.id().value(),s.revision(),prepared)));
        var session=new MatchSession(prepared.inputs(),fixture.seed());while(!session.engine().isFinished())session.advance(10_000,true);
        var result=ManagerMatchAdapter.complete(prepared,session);
        return CareerCoordinator.apply(c,new CareerCommand.ApplySeason("c-finish-"+fixture.id().value(),c.revision(),new SeasonCommand.FinishMatch("finish-"+fixture.id().value(),c.season().revision(),result)));
    }
    static CareerState playWeek(CareerState c) throws Exception { for(int i=0;i<7;i++)c=playNext(c);return c; }
    static CareerState nextWeek(CareerState c) {
        return CareerCoordinator.apply(c,new CareerCommand.ApplySeason("c-week-"+c.clock().absoluteWeek(),c.revision(),new SeasonCommand.NextWeek("week-"+c.clock().absoluteWeek(),c.season().revision())));
    }
    static CareerState playSeason(CareerState c) throws Exception { for(int w=1;w<=4;w++) { c=playWeek(c);if(w<4)c=nextWeek(c); }return c; }
    /** Test fixture: renews every contract for eight further weeks, standing in for the market of later tasks. */
    static CareerState renewAll(CareerState c) {
        var s=c.season();var contracts=s.contracts();
        for(var old:s.contracts().active())contracts=io.github.unofficialret3.cssim.manager.contracts.ContractService.sign(contracts,new io.github.unofficialret3.cssim.manager.contracts.PlayerContract("renew-"+old.id(),old.player(),old.club(),old.endWeek(),old.endWeek()+8,old.weeklyCents()));
        return c.withSeason(s.withMarket(s.world(),contracts,s.finance()));
    }
    static CareerState start(CareerState c,String id) { return CareerCoordinator.apply(c,new CareerCommand.StartNextSeason(id,c.revision())); }

    @Test void seasonOneWeekFourOpensATransferWindowThenSeasonTwoWeekOne() throws Exception {
        var done=renewAll(playSeason(fresh(funded(),Optional.empty())));
        assertEquals(CareerPhase.TRANSFER_WINDOW,done.phase());assertEquals(CareerClock.of(1,4),done.clock());
        var window=done;assertThrows(IllegalArgumentException.class,()->CareerCoordinator.apply(window,new CareerCommand.StartNextSeason("late",window.revision()-1)),"stale revision");
        var next=start(done,"next-1");
        assertEquals(CareerClock.of(2,1),next.clock());assertEquals(5,next.clock().absoluteWeek());assertEquals(CareerPhase.IN_SEASON,next.phase());
        assertEquals(1,next.archive().size());assertEquals(done.season().seed(),next.season().seed());
        assertTrue(next.revision()>done.revision(),"revision keeps running");
        assertEquals(done.season().ranking(),next.season().ranking(),"ranking carries over");
        assertEquals(done.season().development().completedWeeks(),next.season().development().completedWeeks());
        assertEquals(done.season().world(),next.season().world(),"same club world");
        for(var club:done.season().finance().ledgers()) {
            var after=next.season().finance().ledger(club.club());
            assertEquals(club.cash()-500_000,after.cash(),"week-5 wages booked once");
            assertTrue(after.entries().stream().anyMatch(e->e.id().startsWith("wage-w5-")));
        }
        assertSame(next,CareerCoordinator.apply(next,new CareerCommand.StartNextSeason("next-1",done.revision())),"duplicate id is a no-op");
        assertEquals(next,CareerCoordinator.apply(next,new CareerCommand.StartNextSeason("next-1",done.revision())));
    }
    @Test void firstSeasonKeepsItsIdentitiesAndFollowingSeasonsAreUniqueAndPrefixed() throws Exception {
        var one=fresh(funded(),Optional.empty());
        assertEquals("season-1-week-1-qf-1",one.season().currentTournament().fixtures().getFirst().id().value());
        var next=start(renewAll(playSeason(one)),"n");var t=next.season().currentTournament();
        assertTrue(t.id().value().startsWith("s2/"));assertTrue(t.fixtures().stream().allMatch(f->f.id().value().startsWith("s2/")));
        var old=new HashSet<>(one.season().tournaments().stream().flatMap(x->x.fixtures().stream()).map(f->f.id()).toList());
        assertTrue(t.fixtures().stream().noneMatch(f->old.contains(f.id())));
        assertNotEquals(one.season().currentTournament().fixtures().getFirst().seed(),t.fixtures().getFirst().seed());
    }
    @Test void aLoanDueInWeekSixIsPaidExactlyOnceInSeasonTwoWeekTwo() throws Exception {
        var next=start(renewAll(playSeason(fresh(funded(),Optional.empty()))),"n");var club=next.season().world().clubs().getFirst().id();
        var s=next.season();var f=s.finance();var loans=new ArrayList<>(f.loans());loans.add(new Loan("loan-test",club,1_000_000,1_050_000,2,6,false));
        var withLoan=next.withSeason(new SeasonState(s.world(),s.seed(),s.rules(),s.controlledClub(),s.week(),s.phase(),s.revision(),s.tournaments(),s.ranking(),s.activeMatch(),s.results(),s.commands(),
            new FinanceState(f.ledgers(),f.salaries(),loans,f.debt(),f.gameOver(),f.devMode()),s.trainingPlans(),s.development(),s.developmentRules(),s.mapIds(),s.trainingOrders(),s.trainingWorld(),s.trainingCoaches(),s.trainingFrozen(),s.seasonIndex(),s.contracts()));
        long before=withLoan.season().finance().ledger(club).cash();
        var w2=nextWeek(playWeek(withLoan));
        assertEquals(CareerClock.of(2,2),w2.clock());
        var entries=w2.season().finance().ledger(club).entries().stream().filter(e->e.id().equals("repay-loan-test")).toList();
        assertEquals(1,entries.size());assertEquals(6,entries.getFirst().week());
        assertTrue(w2.season().finance().loans().stream().filter(l->l.id().equals("loan-test")).allMatch(Loan::repaid));
        assertTrue(w2.season().finance().ledger(club).cash()<before-1_050_000+800_000+1,"repayment plus wages left cash lower");
    }
    @Test void rolloverIsBlockedWhileTheSeasonRunsOrAfterGameOverOrOpenDebt() throws Exception {
        var mid=playWeek(fresh(funded(),Optional.empty()));
        assertThrows(IllegalArgumentException.class,()->start(mid,"x"),"unfinished season");
        var f=funded().finance();var broke=new PrototypeRules(2,"world-generation-v1",8,4,3,1000,24,400,
            new FinanceRules(0,f.weeklyWage(),f.regularWinner(),f.regularFinalist(),f.regularSemifinalist(),f.majorWinner(),f.majorFinalist(),f.majorSemifinalist(),0,0,0,f.loanPayout(),f.loanMaxOutstanding(),f.loanFeeBasisPoints(),f.loanTermWeeks()));
        var maps=shortContent().setup().mapPool().stream().map(m->m.map().mapId().value()).toList();
        var human=SeasonState.initial(42,broke,Optional.empty()).world().clubs().getFirst().id();
        var debt=CareerState.initial(42,broke,Optional.of(human),DevelopmentRulesJson.bundled(),maps,io.github.unofficialret3.cssim.manager.contracts.EconomyRules.none());
        assertEquals(SeasonPhase.DEBT_DECISION,debt.season().phase());assertThrows(IllegalArgumentException.class,()->start(debt,"d"));
        var offer=debt.season().finance().debt().orElseThrow().offer().orElseThrow().id();
        var over=CareerCoordinator.apply(debt,new CareerCommand.ApplySeason("c-decline",debt.revision(),new SeasonCommand.DeclineLoan("decline",debt.season().revision(),offer)));
        assertEquals(CareerPhase.GAME_OVER,over.phase());assertThrows(IllegalArgumentException.class,()->start(over,"g"));
    }
    @Test void withoutRenewalsTheNextSeasonOpensARosterDecisionInsteadOfAMatch() throws Exception {
        var probe=SeasonState.initial(42,funded(),Optional.empty());var human=probe.world().clubs().getFirst().id();
        var done=playSeason(fresh(funded(),Optional.of(human)));
        var next=start(done,"n");
        assertEquals(CareerPhase.ROSTER_DECISION,next.phase());assertEquals(5,next.clock().absoluteWeek());
        assertTrue(next.season().finance().ledger(human).entries().stream().noneMatch(e->e.id().startsWith("wage-w5-")),"expired contracts pay nothing");
        assertEquals(java.util.List.of(),next.season().world().club(human).registeredRoster());
    }
    @Test void aRunningSeriesBlocksRollover() throws Exception {
        var c=fresh(funded(),Optional.empty());var s=c.season();var fixture=s.nextFixture().orElseThrow();
        var prepared=ManagerMatchAdapter.prepare(s.world(),s.development(),fixture,s.controlledClub(),shortContent(),s.revision());
        var running=CareerCoordinator.apply(c,new CareerCommand.ApplySeason("b",c.revision(),new SeasonCommand.BeginMatch("begin",s.revision(),prepared)));
        assertThrows(IllegalArgumentException.class,()->start(running,"r"));
    }
}
