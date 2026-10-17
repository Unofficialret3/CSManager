package io.github.unofficialret3.cssim.manager.career;
import io.github.unofficialret3.cssim.manager.data.PrototypeRulesJson;
import io.github.unofficialret3.cssim.manager.finance.LedgerEntry;
import io.github.unofficialret3.cssim.manager.match.*;
import io.github.unofficialret3.cssim.manager.season.*;
import io.github.unofficialret3.cssim.manager.tournament.*;
import io.github.unofficialret3.cssim.manager.tournament.TournamentState.Kind;
import io.github.unofficialret3.cssim.manager.world.ClubId;
import org.junit.jupiter.api.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class LargeWorldSeasonTest {
    CareerRunner.Result run;
    @BeforeAll void playOneSeason() throws Exception {
        run=CareerRunner.run(1,ScriptedMarket.fundedWorld(40),ScriptedMarket.shortInputs(),1,x->{},c->c,new FastSeries());
    }
    @Test void aLargeWorldCareerStartsInBreakWeekOneWithFiftyClubsAndNoTournament() throws Exception {
        var content=ScriptedMarket.shortInputs();var maps=content.setup().mapPool().stream().map(m->m.map().mapId().value()).toList();
        var c=CareerState.initial(1,PrototypeRulesJson.bundledWorld(),Optional.empty(),io.github.unofficialret3.cssim.manager.development.DevelopmentRulesJson.bundled(),maps);
        var s=c.season();
        assertEquals(50,s.world().clubs().size());assertEquals(1,s.week());assertEquals(SeasonPhase.TOURNAMENT_REPORT,s.phase());assertTrue(s.tournaments().isEmpty());assertTrue(s.isBreakWeek());assertTrue(s.transferWindowOpen());
        assertEquals(1000,s.ranking().ordered().getFirst().rating());assertEquals(100,s.ranking().ordered().getLast().rating());assertEquals(50,s.ranking().ordered().size());
        assertEquals(1,s.absoluteWeek());assertTrue(s.dueFixture().isEmpty());assertEquals(26,c.clock().weekInSeason()==1?26:0);
    }
    @Test void aFullSeasonRunsWithoutCollapseAndEndsWithTheMajorInTheLastWeek() {
        var s=run.career().season();
        assertTrue(run.report().collapse().isEmpty(),String.valueOf(run.report().collapse()));
        assertEquals(SeasonPhase.SEASON_FINISHED,s.phase());assertEquals(26,s.week());assertTrue(s.tournaments().stream().allMatch(TournamentState::isFinished));
        assertEquals(1,s.tournaments().stream().filter(TournamentState::major).count());
        var major=s.tournaments().stream().filter(TournamentState::major).findFirst().orElseThrow();assertEquals(Kind.MAJOR,major.kind());assertEquals(24,major.week());assertEquals(26,major.endWeek());
    }
    @Test void atMostFourTournamentsStartPerWeekNoClubIsBookedTwiceInOneBlockAndTheCalendarHasNoSeriesInTheBreak() {
        var s=run.career().season();var byWeek=new TreeMap<Integer,List<TournamentState>>();for(var t:s.tournaments())byWeek.computeIfAbsent(t.week(),k->new ArrayList<>()).add(t);
        assertTrue(byWeek.firstKey()>=4,"nothing starts in the break");
        for(var e:byWeek.entrySet()) {
            assertTrue(e.getValue().size()<=4,"week "+e.getKey());
            for(int block=0;block<2;block++) {
                var seen=new HashSet<ClubId>();int b=block;
                for(var t:e.getValue())if(t.block()==b)for(var c:t.seeding())assertTrue(seen.add(c),c+" is booked twice in block "+b+" of week "+e.getKey());
            }
        }
        assertEquals(24,byWeek.lastKey());
    }
    @Test void everyPrizePoolIsPaidOutExactlyAndRankingStaysInsideItsLimits() throws Exception {
        var s=run.career().season();var w=s.rules().world().orElseThrow();
        long pools=0;for(var t:s.tournaments())pools+=Prizes.poolCents(w,t);
        long paid=0;for(var l:s.finance().ledgers())for(var e:l.entries())if(e.kind()==LedgerEntry.Kind.PRIZE)paid+=e.amount();
        assertEquals(pools,paid,"all pools are paid out to the cent");
        assertTrue(s.ranking().ordered().stream().allMatch(e->e.rating()>=0&&e.rating()<=1000));assertEquals(s.results().size(),s.ranking().history().size());
        for(int i=1;i<50;i++)assertTrue(s.ranking().ordered().get(i-1).rating()>=s.ranking().ordered().get(i).rating());
    }
    @Test void everyFinishedTournamentGivesFivePlayersATrophyAndEveryClubPlaysManyTournaments() {
        var s=run.career().season();var trophies=s.earnedTrophies();
        assertEquals(trophies,run.career().trophies(),"the career ledger is filled when each final is decided");
        assertEquals(5*s.tournaments().size(),trophies.size());assertEquals(3,trophies.stream().filter(t->t.tournament().value().endsWith("major")).findFirst().orElseThrow().points());
        for(var c:s.world().clubs()) { long n=s.tournaments().stream().filter(t->t.seeding().contains(c.id())).count();assertTrue(n>=5,c.id()+" plays only "+n+" tournaments"); }
    }
    @Test void developmentIsSettledForEveryWeekWithSeriesAndTheCalendarWeekIsAbsolute() {
        var s=run.career().season();var weeks=s.development().completedWeeks();
        assertTrue(weeks.containsAll(java.util.stream.IntStream.rangeClosed(4,26).boxed().toList()),"every playing week closes development: "+weeks);
        assertTrue(weeks.stream().allMatch(w->w>=4&&w<=26),"the break trains nobody");
        assertEquals(26,s.absoluteWeek());
    }
    @Test void seriesOfOtherClubsKeepOnlyACompactReplay() {
        var s=run.career().season();
        assertTrue(s.results().stream().allMatch(CompletedSeries::isCompact),"a run without a human club keeps no replay text");
    }
}
