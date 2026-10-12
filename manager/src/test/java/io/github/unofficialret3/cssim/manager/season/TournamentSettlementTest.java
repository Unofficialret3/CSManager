package io.github.unofficialret3.cssim.manager.season;
import io.github.unofficialret3.cssim.manager.data.PrototypeRulesJson;
import io.github.unofficialret3.cssim.manager.finance.*;
import io.github.unofficialret3.cssim.manager.match.*;
import io.github.unofficialret3.cssim.manager.tournament.TournamentState.Placement;
import io.github.unofficialret3.cssim.manager.view.*;
import io.github.unofficialret3.cssim.manager.world.ClubId;
import io.github.unofficialret3.cssim.batch.*;
import io.github.unofficialret3.cssim.engine.core.*;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
class TournamentSettlementTest {
    /** Shortened real engine series, as in the coordinator tests; no synthetic outcome is ever manufactured. */
    static MatchInputs shortContent() throws Exception {
        var base=MatchInputs.load("diagnostic",3);var setup=base.setup();
        return base.withSetup(new FullMatchSetup(setup.teamA(),setup.teamB(),setup.mapPool(),new MatchFormat(3,1,1,120,500_000)));
    }
    /** Plays the next pending fixture through the real engine and returns the state after its official result. */
    static SeasonState playNext(SeasonState state,MatchInputs content) {
        var fixture=state.nextFixture().orElseThrow();
        state=SeasonCoordinator.reconcileMapPool(state,content.setup().mapPool().stream().map(m->m.map().mapId().value()).toList());
        var prepared=ManagerMatchAdapter.prepare(state.world(),state.development(),fixture,state.controlledClub(),content,state.revision());
        var running=SeasonCoordinator.apply(state,new SeasonCommand.BeginMatch("begin-"+fixture.id().value(),state.revision(),prepared));
        var session=new MatchSession(prepared.inputs(),fixture.seed());
        while(!session.engine().isFinished())session.advance(10_000,true);
        return MatchCompletion.apply(running,prepared,ManagerMatchAdapter.complete(prepared,session));
    }
    static SeasonState playTournament(SeasonState state,MatchInputs content) { for(int i=0;i<7;i++)state=playNext(state,content);return state; }
    @Test void prizeMoneyFollowsTheKnockoutPathAndSumsExactly() throws Exception {
        var content=shortContent();var state=playTournament(SeasonState.initial(42,PrototypeRulesJson.bundled(),Optional.empty()),content);
        var t=state.tournaments().get(0);var placements=t.placements();
        assertEquals(1,placements.values().stream().filter(p->p==Placement.WINNER).count());assertEquals(1,placements.values().stream().filter(p->p==Placement.FINALIST).count());
        assertEquals(2,placements.values().stream().filter(p->p==Placement.SEMIFINALIST).count());assertEquals(4,placements.values().stream().filter(p->p==Placement.QUARTERFINALIST).count());
        assertEquals(t.champion().orElseThrow(),placements.entrySet().stream().filter(e->e.getValue()==Placement.WINNER).findFirst().orElseThrow().getKey());
        long prizes=0;
        for(var l:state.finance().ledgers()) {
            long prize=l.entries().stream().filter(e->e.kind()==LedgerEntry.Kind.PRIZE).mapToLong(LedgerEntry::amount).sum();prizes+=prize;
            assertEquals(3_000_000-500_000+prize,l.cash());assertEquals(l.cash(),l.allocation().total());
        }
        assertEquals(1_600_000,prizes);
        assertEquals(state.finance(),FinanceService.settleTournament(state.finance(),t,state.rules().finance()),"settling again books nothing");
    }
    @Test void aDuplicateFinalResultDoesNotPayTwiceAndAnUnfinishedBracketCannotBeSettled() throws Exception {
        var content=shortContent();var s=SeasonState.initial(5,PrototypeRulesJson.bundled(),Optional.empty());
        for(int i=0;i<6;i++)s=playNext(s,content);
        var early=s;assertThrows(IllegalStateException.class,()->FinanceService.settleTournament(early.finance(),early.currentTournament(),early.rules().finance()));
        var fixture=s.nextFixture().orElseThrow();var prepared=ManagerMatchAdapter.prepare(s.world(),fixture,s.controlledClub(),content,s.revision());
        var running=SeasonCoordinator.apply(s,new SeasonCommand.BeginMatch("begin-final",s.revision(),prepared));
        var session=new MatchSession(prepared.inputs(),fixture.seed());while(!session.engine().isFinished())session.advance(10_000,true);
        var result=ManagerMatchAdapter.complete(prepared,session);var done=MatchCompletion.apply(running,prepared,result);
        assertSame(done,MatchCompletion.apply(done,prepared,result));
        assertEquals(1,done.finance().ledgers().stream().flatMap(l->l.entries().stream()).filter(e->e.kind()==LedgerEntry.Kind.PRIZE&&e.amount()==800_000).count());
    }
    @Test void anEarlyExitStillGetsBackgroundProgressAndAFullReport() throws Exception {
        var content=shortContent();var probe=SeasonState.initial(9,PrototypeRulesJson.bundled(),Optional.empty());
        var human=probe.world().clubs().get(0).id();var state=playTournament(SeasonState.initial(9,PrototypeRulesJson.bundled(),Optional.of(human)),content);
        var t=state.tournaments().get(0);var report=TournamentReport.from(state,t.id(),human);
        assertEquals(t.placements().get(human),report.placement());assertEquals(500_000,report.wagesPaid());
        assertEquals(state.finance().ledger(human).cash(),report.cash());assertFalse(report.matches().isEmpty());
        assertEquals(5,report.players().size());assertTrue(report.players().stream().allMatch(p->p.series()==report.matches().size()));
        int expectedDelta=0;for(var r:state.ranking().history()) { if(r.winner().equals(human))expectedDelta+=r.delta();else if(r.loser().equals(human))expectedDelta-=r.delta(); }
        assertEquals(expectedDelta,report.ratingAfter()-report.ratingBefore());
        assertEquals(report.placement()==Placement.QUARTERFINALIST?0:FinanceService.prize(false,report.placement(),state.rules().finance()),report.prize());
        assertEquals(7,state.results().size());assertThrows(IllegalArgumentException.class,()->TournamentReport.from(state,t.id(),new ClubId("nope")));
        var summary=SeasonSummary.of(state);assertEquals(8,summary.clubs().size());assertEquals(1,summary.champions().size());
    }
    @Test void officePreviewMatchesNextWeekBookingAndWarnsAboutTheSalaryPot() throws Exception {
        var content=shortContent();var probe=SeasonState.initial(3,PrototypeRulesJson.bundled(),Optional.empty());
        var human=probe.world().clubs().get(0).id();var state=playTournament(SeasonState.initial(3,PrototypeRulesJson.bundled(),Optional.of(human)),content);
        long cash=state.finance().ledger(human).cash();
        state=SeasonCoordinator.apply(state,new SeasonCommand.Reallocate("move",state.revision(),human,new BudgetAllocation(cash,0,0)));
        var view=OfficeView.of(state,human);
        assertEquals(500_000,view.upcomingTotal());assertEquals(cash-500_000,view.projectedCash());assertEquals(cash,state.finance().ledger(human).cash());
        assertTrue(view.warnings().stream().anyMatch(w->w.contains("Salaries pot")));
        var next=SeasonCoordinator.apply(state,new SeasonCommand.NextWeek("w2",state.revision()));
        assertEquals(view.projectedCash(),next.finance().ledger(human).cash(),"preview equals the actual booking");
        assertThrows(IllegalArgumentException.class,()->SeasonCoordinator.apply(next,new SeasonCommand.Reallocate("bad",next.revision(),human,new BudgetAllocation(1,0,0))));
        assertThrows(IllegalArgumentException.class,()->SeasonCoordinator.apply(next,new SeasonCommand.DevGrant("dev",next.revision(),human,100)),"normal mode rejects developer money");
    }
}
