package io.github.unofficialret3.cssim.viewer;

import io.github.unofficialret3.cssim.manager.career.CareerState;
import io.github.unofficialret3.cssim.manager.data.*;
import io.github.unofficialret3.cssim.manager.development.DevelopmentRulesJson;
import io.github.unofficialret3.cssim.manager.finance.FinanceRules;
import io.github.unofficialret3.cssim.manager.season.SeasonPhase;
import io.github.unofficialret3.cssim.manager.tournament.TournamentState;
import io.github.unofficialret3.cssim.manager.world.ClubId;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

/** The large world through the controller, without JavaFX: calendar, invitations, the first real-engine series of a tournament. */
class LargeWorldControllerTest {
    static ManagerController controller(ClubId human) throws Exception {
        var content=ManagerControllerTest.content();var maps=content.setup().mapPool().stream().map(m->m.map().mapId().value()).toList();
        var b=PrototypeRulesJson.bundledWorld();
        var career=CareerState.initial(3,b,Optional.of(human),false,DevelopmentRulesJson.bundled(),maps);
        return new ManagerController(career,content);
    }
    /** The club that starts at rank 25, a middle club of Tier 2. */
    static ClubId middleClub() throws Exception {
        var maps=ManagerControllerTest.content().setup().mapPool().stream().map(m->m.map().mapId().value()).toList();
        return CareerState.initial(3,PrototypeRulesJson.bundledWorld(),Optional.empty(),false,DevelopmentRulesJson.bundled(),maps).season().ranking().ordered().get(24).club();
    }
    @Test void theBreakWeeksLeadToTheFirstTournamentsWithInvitationsAndADeclinableSeat() throws Exception {
        var human=middleClub();var c=controller(human);
        assertTrue(c.state().isBreakWeek());assertEquals(SeasonPhase.TOURNAMENT_REPORT,c.state().phase());
        var view=c.calendar();assertEquals(25,view.rank());assertEquals(2,view.tier());assertTrue(view.rows().isEmpty());assertTrue(view.invitations().isEmpty());
        c.nextWeek();c.nextWeek();assertEquals(3,c.state().week());
        var inv=c.calendar().invitations();assertFalse(inv.isEmpty(),"a mid-table club is invited to a week-four tournament");
        var first=inv.getFirst();c.declineInvitation(first.tournament());
        assertTrue(c.calendar().invitations().stream().noneMatch(i->i.tournament().equals(first.tournament())),"the declined seat is gone");
        var after=c.tournament(first.tournament());assertFalse(after.field().contains(c.state().world().club(human).name()));
        c.nextWeek();assertEquals(4,c.state().week());assertEquals(SeasonPhase.MATCH_PENDING,c.state().phase());
        var rows=c.calendar().rows();assertTrue(rows.stream().anyMatch(r->r.week()==4&&r.status().equals("running")));
    }
    @Test void theFirstSeriesOfATournamentWeekRunsOnTheRealEngineInTheLengthOfItsStage() throws Exception {
        var c=controller(middleClub());c.nextWeek();c.nextWeek();c.nextWeek();
        var fixture=c.state().nextFixture().orElseThrow();
        assertEquals(1,fixture.bestOf(),"a group-stage series is best of one");
        var live=c.startFixture(fixture.id(),MatchMode.INSTANT);
        assertEquals(1,live.prepared().inputs().setup().format().bestOf());
        ManagerControllerTest.drain(live.session());c.complete();
        assertEquals(1,c.state().results().size());assertEquals(1,c.state().results().getFirst().scoreA()+c.state().results().getFirst().scoreB()-Math.min(c.state().results().getFirst().scoreA(),c.state().results().getFirst().scoreB()),"one map decides a best-of-one");
        var t=c.state().tournamentOf(fixture.id()).orElseThrow();assertTrue(t.fixture(fixture.id()).winner().isPresent());
    }
}
