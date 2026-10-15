package io.github.unofficialret3.cssim.manager.season;
import io.github.unofficialret3.cssim.batch.*;
import io.github.unofficialret3.cssim.manager.data.*;
import io.github.unofficialret3.cssim.manager.finance.*;
import io.github.unofficialret3.cssim.manager.finance.LedgerEntry.Kind;
import io.github.unofficialret3.cssim.manager.match.*;
import io.github.unofficialret3.cssim.manager.view.*;
import io.github.unofficialret3.cssim.manager.world.ClubId;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
/** Whole-month acceptance through the one coordinator, with a human club, real shortened engine series and the money lifecycle. */
class PlayableSeasonIntegrationTest {
    static PrototypeRules card(long cash,long wage) throws Exception {
        var b=PrototypeRulesJson.bundled();var f=b.finance();
        return new PrototypeRules(b.schemaVersion(),b.generatorVersion(),b.teams(),b.weeks(),b.bestOf(),b.initialRating(),b.rankingK(),b.rankingScale(),
            new FinanceRules(cash,wage,f.regularWinner(),f.regularFinalist(),f.regularSemifinalist(),f.majorWinner(),f.majorFinalist(),f.majorSemifinalist(),0,0,cash,f.loanPayout(),f.loanMaxOutstanding(),f.loanFeeBasisPoints(),f.loanTermWeeks()));
    }
    /** Plays the whole month; every open debt decision is accepted, every report acknowledged. */
    static SeasonState playMonth(SeasonState start,MatchInputs content) {
        var state=start;int guard=0;
        while(state.phase()!=SeasonPhase.SEASON_FINISHED&&state.phase()!=SeasonPhase.GAME_OVER&&guard++<200) {
            state=switch(state.phase()) {
                case DEBT_DECISION -> SeasonCoordinator.apply(state,new SeasonCommand.AcceptLoan("accept-"+state.revision(),state.revision(),state.finance().debt().orElseThrow().offer().orElseThrow().id()));
                case TOURNAMENT_REPORT -> SeasonCoordinator.apply(state,new SeasonCommand.NextWeek("week-"+state.revision(),state.revision()));
                default -> TournamentSettlementTest.playNext(state,content);
            };
        }
        return state;
    }
    private static long sum(SeasonState s,Kind kind) { return s.finance().ledgers().stream().flatMap(l->l.entries().stream()).filter(e->e.kind()==kind).mapToLong(LedgerEntry::amount).sum(); }
    private static long count(SeasonState s,Kind kind) { return s.finance().ledgers().stream().flatMap(l->l.entries().stream()).filter(e->e.kind()==kind).count(); }

    @Test void aSafeMonthSettlesFourTournamentsFourWageWeeksAndKeepsEveryInvariant() throws Exception {
        var content=TournamentSettlementTest.shortContent();var rules=PrototypeRulesJson.bundled();
        var human=SeasonState.initial(42,rules,Optional.empty()).world().clubs().get(0).id();
        var s=SeasonState.initial(42,rules,Optional.of(human));
        // A budget reallocation mid-month must create no cash movement.
        var cashBefore=s.finance().ledger(human).cash();var entriesBefore=s.finance().ledger(human).entries().size();
        s=SeasonCoordinator.apply(s,new SeasonCommand.Reallocate("move",s.revision(),human,new BudgetAllocation(cashBefore,0,0)));
        assertEquals(cashBefore,s.finance().ledger(human).cash());assertEquals(entriesBefore,s.finance().ledger(human).entries().size());
        s=playMonth(s,content);
        assertEquals(SeasonPhase.SEASON_FINISHED,s.phase());assertEquals(28,s.results().size());assertEquals(28,s.ranking().history().size());assertEquals(4,s.tournaments().stream().filter(t->t.champion().isPresent()).count());
        assertEquals(List.of(1,2,3,4),s.development().completedWeeks());assertEquals(208,s.development().reports().stream().mapToInt(r->r.players().size()).sum());
        assertEquals(208,count(s,Kind.WAGE),"4 weeks x 8 clubs x 5 players");assertEquals(-16_000_000,sum(s,Kind.WAGE));
        assertEquals(8_000_000,sum(s,Kind.PRIZE),"3 x 16.000,00 + 32.000,00");assertEquals(0,count(s,Kind.LOAN_PAYOUT));
        long total=0;
        for(var l:s.finance().ledgers()) {
            assertEquals(3_000_000+l.entries().stream().mapToLong(LedgerEntry::amount).sum(),l.cash(),"cash is start plus booked movements only");
            assertEquals(l.cash(),l.allocation().total());assertTrue(l.cash()>=0);total+=l.cash();
        }
        assertEquals(24_000_000+8_000_000-16_000_000,total);
        for(var t:s.tournaments()) {
            long prizes=s.finance().ledgers().stream().flatMap(l->l.entries().stream()).filter(e->e.id().startsWith("prize-"+t.id().value()+"-")).mapToLong(LedgerEntry::amount).sum();
            assertEquals(t.major()?3_200_000:1_600_000,prizes);
            for(var club:t.seeding()) {
                var report=TournamentReport.from(s,t.id(),club);assertEquals(FinanceService.prize(t.major(),t.placements().get(club),rules.finance()),report.prize());assertEquals(500_000,report.wagesPaid());
            }
        }
        var summary=SeasonSummary.of(s);assertTrue(summary.clubs().stream().allMatch(c->c.openDebt()==0));assertEquals(4,summary.champions().size());
    }
    @Test void aDeficitMonthIsRescuedByVisibleLoansAndAccountingStillBalances() throws Exception {
        var content=TournamentSettlementTest.shortContent();var rules=card(100_000,100_000);
        var human=SeasonState.initial(42,rules,Optional.empty()).world().clubs().get(0).id();
        var s=SeasonState.initial(42,rules,Optional.of(human));
        assertEquals(SeasonPhase.DEBT_DECISION,s.phase());
        s=playMonth(s,content);
        assertEquals(SeasonPhase.SEASON_FINISHED,s.phase());assertEquals(28,s.results().size());
        assertEquals(List.of(1,2,3,4),s.development().completedWeeks(),"loan acceptance preserves every weekly development settlement");
        long payouts=sum(s,Kind.LOAN_PAYOUT);assertTrue(payouts>0&&count(s,Kind.LOAN_REPAYMENT)==0,"nothing is due inside the month");
        for(var l:s.finance().ledgers()) {
            assertEquals(100_000+l.entries().stream().mapToLong(LedgerEntry::amount).sum(),l.cash());
            assertEquals(l.cash(),l.allocation().total());assertTrue(l.cash()>=0,"every club ended solvent through loans");
        }
        var open=s.finance().loans().stream().filter(l->!l.repaid()).toList();
        assertEquals(payouts,open.stream().mapToLong(Loan::payout).sum());
        assertEquals(open.stream().mapToLong(Loan::repayment).sum(),SeasonSummary.of(s).clubs().stream().mapToLong(SeasonSummary.ClubLine::openDebt).sum(),"open debt stays visible after week 4");
        assertTrue(OfficeView.of(s,human).openLoans().size()>=1);
    }
    @Test void aDeclinedLoanOrAnUnfinanceableWorldStopsTheSeason() throws Exception {
        var rules=card(100_000,100_000);var human=SeasonState.initial(42,rules,Optional.empty()).world().clubs().get(0).id();
        var s=SeasonState.initial(42,rules,Optional.of(human));
        var over=SeasonCoordinator.apply(s,new SeasonCommand.DeclineLoan("no",s.revision(),s.finance().debt().orElseThrow().offer().orElseThrow().id()));
        assertEquals(SeasonPhase.GAME_OVER,over.phase());assertEquals(-400_000,over.finance().ledger(human).cash(),"the debt stays visible");
        var broke=card(100_000,300_000);assertThrows(IllegalStateException.class,()->SeasonState.initial(42,broke,Optional.of(human)));
    }
    @Test void anOfficialSeriesReplaysFromItsOwnSnapshotAndRejectsAnotherSnapshot() throws Exception {
        var content=TournamentSettlementTest.shortContent();var state=SeasonState.initial(21,PrototypeRulesJson.bundled(),Optional.empty());
        state=TournamentSettlementTest.playNext(state,content);state=TournamentSettlementTest.playNext(state,content);
        var first=state.results().get(0);var second=state.results().get(1);
        var prepared=state.preparedFor(first.fixtureId()).orElseThrow();var other=state.preparedFor(second.fixtureId()).orElseThrow();
        var replay=MatchSession.replay(prepared.inputs(),first.replayJson());
        while(!replay.engine().isFinished())replay.advance(5_000,true);
        assertEquals(first.eventHash(),replay.engine().state().eventStream().contentHash());assertTrue(replay.replaying());
        assertThrows(RuntimeException.class,()->{var wrong=MatchSession.replay(other.inputs(),first.replayJson());while(!wrong.engine().isFinished())wrong.advance(5_000,true);},"a different snapshot must not silently replay");
        // Later world changes cannot alter an already recorded snapshot.
        var club=state.world().clubs().get(0);var reversed=new ArrayList<>(club.activeRoster());Collections.reverse(reversed);
        var changed=state.world().withClub(new io.github.unofficialret3.cssim.manager.world.Club(club.id(),club.name(),reversed,reversed.get(0)));
        assertNotEquals(state.world(),changed);assertEquals(prepared.snapshotHash(),state.preparedFor(first.fixtureId()).orElseThrow().snapshotHash());
    }
}
