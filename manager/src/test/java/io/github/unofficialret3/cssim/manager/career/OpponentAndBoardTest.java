package io.github.unofficialret3.cssim.manager.career;
import io.github.unofficialret3.cssim.manager.match.*;
import io.github.unofficialret3.cssim.manager.view.*;
import io.github.unofficialret3.cssim.manager.world.ClubId;
import org.junit.jupiter.api.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
public class OpponentAndBoardTest {
    static final ClubId ME=new ClubId("club-25");
    @Test void noClubMeansNoOpponentAndABreakWeekHasNone() throws Exception {
        assertTrue(OpponentReportView.next(LargeWorldCareerTest.start(Optional.empty())).isEmpty());
        assertTrue(OpponentReportView.next(LargeWorldCareerTest.start(Optional.of(ME))).isEmpty(),"no series due in the opening break week");
    }
    @Test void aSeasonOfSeriesGivesConsistentReportsAndFinalGoals() throws Exception {
        var content=ScriptedMarket.shortInputs();
        var r=CareerRunner.run(1,ScriptedMarket.fundedWorld(40),content,1,x->{},c->c,new FastSeries());
        var c=r.career();var s=c.season();
        var mine=s.results().stream().filter(x->{var p=s.preparedFor(x.fixtureId()).orElseThrow();return p.clubA().equals(ME)||p.clubB().equals(ME);}).toList();
        assertFalse(mine.isEmpty(),"club-25 played in a whole season");
        var p0=s.preparedFor(mine.getFirst().fixtureId()).orElseThrow();var opp=p0.clubA().equals(ME)?p0.clubB():p0.clubA();
        var rep=OpponentReportView.of(c,ME,opp);
        long played=mine.stream().filter(x->{var p=s.preparedFor(x.fixtureId()).orElseThrow();return p.clubA().equals(opp)||p.clubB().equals(opp);}).count();
        assertEquals(played,rep.wins()+rep.losses(),"head-to-head counts every series between the two");
        assertTrue(rep.form().size()<=5);assertEquals(5,rep.roster().size());assertTrue(rep.rank()>=1);
        assertThrows(IllegalArgumentException.class,()->OpponentReportView.of(c,ME,ME));
        var board=BoardGoalsView.of(c,ME);
        assertTrue(board.finished());assertEquals(3,board.goals().size());
        assertTrue(board.goals().stream().allMatch(g->g.status()==BoardGoalsView.Status.MET||g.status()==BoardGoalsView.Status.FAILED),"final statuses once the season is over");
        var inbox=InboxView.of(c,ME);assertTrue(inbox.items().stream().anyMatch(i->i.category().equals("RANKING")));
    }
    @Test void aRunningSeasonShowsOpenStatuses() throws Exception {
        var c=LargeWorldCareerTest.start(Optional.of(ME));
        var b=BoardGoalsView.of(c,ME);assertFalse(b.finished());
        assertTrue(b.goals().stream().noneMatch(g->g.status()==BoardGoalsView.Status.MET||g.status()==BoardGoalsView.Status.FAILED));
        assertEquals(BoardGoalsView.Status.ON_TRACK,b.goals().stream().filter(g->g.key().equals("WINS")).findFirst().orElseThrow().status(),"too few series to judge");
    }
    @Test void everyMetGoalPaysItsBonusOnceAndNothingElseDoes() throws Exception {
        var r=CareerRunner.run(1,ScriptedMarket.fundedWorld(40),ScriptedMarket.shortInputs(),1,x->{},c->c,new FastSeries());
        var finished=r.career();var board=BoardGoalsView.of(finished,ME);
        var rules=io.github.unofficialret3.cssim.manager.management.ManagementService.rules(finished).boardBonusCents();var keys=List.of("RANK","WINS","SOLVENCY");
        long expected=0;for(var g:board.goals())if(g.status()==BoardGoalsView.Status.MET)expected+=rules.get(keys.indexOf(g.key()));
        long before=finished.season().finance().ledger(ME).cash();
        var paid=io.github.unofficialret3.cssim.manager.management.ManagementService.awardBoardBonuses(finished,ME);
        assertEquals(before+expected,paid.season().finance().ledger(ME).cash(),"cash grows by exactly the met goals' bonuses");
        var entries=paid.season().finance().ledger(ME).entries().stream().filter(e->e.kind()==io.github.unofficialret3.cssim.manager.finance.LedgerEntry.Kind.BOARD_BONUS).toList();
        assertEquals(board.goals().stream().filter(g->g.status()==BoardGoalsView.Status.MET).count(),entries.size());
        assertTrue(entries.stream().allMatch(e->e.id().startsWith("board-s1-")&&e.amount()>0));
        assertSame(finished,io.github.unofficialret3.cssim.manager.management.ManagementService.awardBoardBonuses(finished),"no managed club, no bonus");
        var running=LargeWorldCareerTest.start(Optional.of(ME));
        assertSame(running,io.github.unofficialret3.cssim.manager.management.ManagementService.awardBoardBonuses(running,ME),"nothing is paid before the season is over");
    }
}
