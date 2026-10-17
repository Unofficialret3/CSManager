package io.github.unofficialret3.cssim.manager.career;
import io.github.unofficialret3.cssim.manager.data.PrototypeRulesJson;
import io.github.unofficialret3.cssim.manager.match.*;
import io.github.unofficialret3.cssim.manager.season.SeasonPhase;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
class LargeWorldSeasonTest {
    @Test void aLargeWorldCareerStartsInBreakWeekOneWithFiftyClubsAndNoTournament() throws Exception {
        var content=ScriptedMarket.shortInputs();var maps=content.setup().mapPool().stream().map(m->m.map().mapId().value()).toList();
        var c=CareerState.initial(1,PrototypeRulesJson.bundledWorld(),Optional.empty(),io.github.unofficialret3.cssim.manager.development.DevelopmentRulesJson.bundled(),maps);
        var s=c.season();
        assertEquals(50,s.world().clubs().size());assertEquals(1,s.week());assertEquals(SeasonPhase.TOURNAMENT_REPORT,s.phase());assertTrue(s.tournaments().isEmpty());assertTrue(s.isBreakWeek());assertTrue(s.transferWindowOpen());
        assertEquals(1000,s.ranking().ordered().getFirst().rating());assertEquals(100,s.ranking().ordered().getLast().rating());assertEquals(50,s.ranking().ordered().size());
        assertEquals(1,s.absoluteWeek());assertTrue(s.dueFixture().isEmpty());
    }
    @Test void oneFullSeasonPlaysTheCalendarAndEndsWithTheMajor() throws Exception {
        var content=ScriptedMarket.shortInputs();long t0=System.nanoTime();
        var r=CareerRunner.run(1,ScriptedMarket.fundedWorld(40),content,1,x->{},c->c,new FastSeries());
        var c=r.career();var s=c.season();
        System.out.println("DBG season: collapse="+r.report().collapse()+" phase="+s.phase()+" week="+s.week()+" tournaments="+s.tournaments().size()+" results="+s.results().size()+" ms="+(System.nanoTime()-t0)/1_000_000);
        assertTrue(r.report().collapse().isEmpty(),String.valueOf(r.report().collapse()));
        assertEquals(SeasonPhase.SEASON_FINISHED,s.phase());assertEquals(26,s.week());assertTrue(s.tournaments().stream().allMatch(t->t.isFinished()));
        assertEquals(1,s.tournaments().stream().filter(t->t.major()).count());
    }
}
