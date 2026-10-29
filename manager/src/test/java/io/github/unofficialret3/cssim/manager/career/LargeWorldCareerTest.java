package io.github.unofficialret3.cssim.manager.career;
import io.github.unofficialret3.cssim.manager.calendar.Tiers;
import io.github.unofficialret3.cssim.manager.data.PrototypeRulesJson;
import io.github.unofficialret3.cssim.manager.match.*;
import io.github.unofficialret3.cssim.manager.season.*;
import io.github.unofficialret3.cssim.manager.world.ClubId;
import org.junit.jupiter.api.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
public class LargeWorldCareerTest {
    static CareerState start(Optional<ClubId> human) throws Exception {
        var content=ScriptedMarket.shortInputs();var maps=content.setup().mapPool().stream().map(m->m.map().mapId().value()).toList();
        return CareerState.initial(1,ScriptedMarket.fundedWorld(40),human,io.github.unofficialret3.cssim.manager.development.DevelopmentRulesJson.bundled(),maps);
    }
    public static CareerState nextWeek(CareerState c) {
        return CareerCoordinator.apply(c,new CareerCommand.ApplySeason("w-"+c.season().absoluteWeek(),c.revision(),new SeasonCommand.NextWeek("week-"+c.season().absoluteWeek(),c.season().revision())));
    }
    @Test void invitationsGoOutAWeekBeforeTheFirstTournamentAndTheHumanClubCanDeclineOne() throws Exception {
        var c=start(Optional.of(new ClubId("club-25")));
        assertTrue(c.season().tournaments().isEmpty());
        c=nextWeek(c);assertEquals(2,c.season().week());assertTrue(c.season().tournaments().isEmpty());
        c=nextWeek(c);assertEquals(3,c.season().week());
        var invited=c.season().tournaments();assertFalse(invited.isEmpty(),"week-four tournaments are invited when week three opens");assertTrue(invited.stream().allMatch(t->t.week()==4));
        assertEquals(SeasonPhase.TOURNAMENT_REPORT,c.season().phase(),"still a break week: no series due");
        var mine=invited.stream().filter(t->t.seeding().contains(new ClubId("club-25"))).findFirst();
        assertTrue(mine.isPresent(),"a mid-ranked club is invited to a tournament in week four");
        var t=mine.get();var before=c.season().ranking();
        var declined=CareerCoordinator.apply(c,new CareerCommand.ApplySeason("decline",c.revision(),new SeasonCommand.DeclineInvitation("decline-1",c.season().revision(),new ClubId("club-25"),t.id())));
        var after=declined.season().tournaments().stream().filter(x->x.id().equals(t.id())).findFirst().orElseThrow();
        assertFalse(after.seeding().contains(new ClubId("club-25")));assertEquals(List.of(new ClubId("club-25")),after.declined());assertEquals(12,after.seeding().size());
        assertEquals(t.seeding().size(),after.seeding().size());assertEquals(before,declined.season().ranking());
        // only the human club may decline, only for next week's events, and a declined club cannot decline twice
        assertThrows(IllegalArgumentException.class,()->CareerCoordinator.apply(declined,new CareerCommand.ApplySeason("decline-b",declined.revision(),new SeasonCommand.DeclineInvitation("decline-2",declined.season().revision(),new ClubId("club-25"),t.id()))));
        var other=t.seeding().stream().filter(x->!x.equals(new ClubId("club-25"))).findFirst().orElseThrow();
        assertThrows(IllegalArgumentException.class,()->CareerCoordinator.apply(declined,new CareerCommand.ApplySeason("decline-c",declined.revision(),new SeasonCommand.DeclineInvitation("decline-3",declined.season().revision(),other,t.id()))),"an AI club never declines through a command");
    }
    @Test void aBreakWeekAllowsTheMarketAndClubTransfersButNoSeriesAreDue() throws Exception {
        var c=start(Optional.empty());
        assertTrue(c.season().transferWindowOpen());assertEquals(CareerPhase.IN_SEASON,c.phase());
        c=nextWeek(c);c=nextWeek(c);c=nextWeek(c);
        assertEquals(4,c.season().week());assertEquals(SeasonPhase.MATCH_PENDING,c.season().phase(),"week four has series due");assertFalse(c.season().transferWindowOpen());
        assertTrue(c.season().nextFixture().isPresent());
    }
    @Test void twoSeasonsRunTheSecondSeasonStartsInTheBreakAndTheRankingAndTrophiesCarryOver() throws Exception {
        var content=ScriptedMarket.shortInputs();long t0=System.nanoTime();
        var r=CareerRunner.run(2,ScriptedMarket.fundedWorld(40),content,2,x->{},c->c,new FastSeries());
        var c=r.career();var s=c.season();
        System.out.println("DBG two seasons: collapse="+r.report().collapse()+" season="+s.seasonIndex()+" week="+s.week()+" phase="+s.phase()+" results="+s.results().size()+" reboots="+c.transfers().history().stream().filter(h->h.offerId().startsWith("reboot")).count()+" ms="+(System.nanoTime()-t0)/1_000_000);
        assertTrue(r.report().collapse().isEmpty(),String.valueOf(r.report().collapse()));
        assertEquals(2,s.seasonIndex());assertEquals(SeasonPhase.SEASON_FINISHED,s.phase());assertEquals(52,s.absoluteWeek());
        assertEquals(1,c.archive().size());assertEquals(5*(c.archive().getFirst().state().tournaments().size()+s.tournaments().size()),c.trophies().size(),"every finished tournament of both seasons gave five titles");
        assertEquals(s.earnedTrophies(),c.trophies().stream().filter(t->t.seasonIndex()==2).toList(),"the ledger holds the running season's titles as they were decided");
        assertTrue(s.tournaments().stream().allMatch(t->t.id().value().startsWith("s2/")));
        assertTrue(s.ranking().history().size()>1811,"the ranking history runs on across seasons");
        long winners=c.trophies().stream().map(t->t.player()).distinct().count();assertTrue(winners>=20,"many different players won titles: "+winners);
        var free=s.world().players().stream().filter(p->s.world().ownerOf(p.id()).isEmpty()&&c.archivedPlayer(p.id()).isEmpty()).count();
        assertTrue(free>=20,"the free-agent surplus is kept: "+free);
    }
}
