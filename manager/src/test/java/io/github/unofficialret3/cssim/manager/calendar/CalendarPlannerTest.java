package io.github.unofficialret3.cssim.manager.calendar;
import io.github.unofficialret3.cssim.manager.data.*;
import io.github.unofficialret3.cssim.manager.tournament.TournamentState.Kind;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
class CalendarPlannerTest {
    static WorldRules rules() throws Exception { return PrototypeRulesJson.bundledWorld().world().orElseThrow(); }
    @Test void theCalendarCoversTheThreeWeekBreakTwentyTournamentWeeksAndAThreeWeekMajor() throws Exception {
        var w=rules();var cal=CalendarPlanner.plan(w,1);
        assertTrue(cal.stream().noneMatch(t->t.week()<=3),"weeks 1 to 3 are the transfer break");
        var major=cal.getLast();assertEquals(Kind.MAJOR,major.kind());assertEquals(24,major.week());assertEquals(-1,major.tier());assertEquals(1,cal.stream().filter(t->t.kind()==Kind.MAJOR).count());
        assertEquals(26,w.seasonWeeks());
        for(int week=4;week<=23;week++) { int n=CalendarPlanner.startingIn(cal,week).size();assertTrue(n>=3&&n<=4,"week "+week+" has "+n+" tournaments"); }
        assertTrue(CalendarPlanner.startingIn(cal,25).isEmpty()&&CalendarPlanner.startingIn(cal,26).isEmpty(),"the Major occupies its three weeks alone");
    }
    @Test void atMostFourTournamentsPerWeekOneHostPerTierAndAdjacentTiersNeverShareABlock() throws Exception {
        var w=rules();
        for(int season=1;season<=6;season++) {
            var cal=CalendarPlanner.plan(w,season);
            for(int week=4;week<=23;week++) {
                var events=CalendarPlanner.startingIn(cal,week);assertTrue(events.size()<=w.maxTournamentsPerWeek());
                assertEquals(events.size(),events.stream().map(ScheduledTournament::tier).distinct().count(),"one tournament per host tier and week");
                for(var a:events)for(var b:events)if(a!=b&&Math.abs(a.tier()-b.tier())==1)assertNotEquals(a.block(),b.block(),"adjacent tiers clash in week "+week+" season "+season);
                assertEquals(events.stream().sorted(Comparator.comparingInt(ScheduledTournament::block).thenComparingInt(ScheduledTournament::tier)).toList(),events,"calendar order is block then tier");
            }
        }
    }
    @Test void oneTierRestsEachWeekRotatingAndEveryTierHostsMostWeeks() throws Exception {
        var w=rules();var cal=CalendarPlanner.plan(w,1);
        for(int tier=0;tier<5;tier++) { int t=tier;long hosted=cal.stream().filter(x->x.kind()!=Kind.MAJOR&&x.tier()==t).count();assertTrue(hosted>=9&&hosted<=18,"tier "+tier+" hosts "+hosted+" of 20 weeks (a big event or a rest week takes some)"); }
        assertNotEquals(CalendarPlanner.plan(w,1),CalendarPlanner.plan(w,2),"the rest rotation shifts with the season");
        assertEquals(CalendarPlanner.plan(w,3),CalendarPlanner.plan(w,3),"deterministic");
    }
    @Test void everyFourthTournamentWeekIsAnSTierBigEventAlternatingSixteenAndTwentyFourTeams() throws Exception {
        var cal=CalendarPlanner.plan(rules(),1);
        var sBig=cal.stream().filter(t->t.tier()==0&&(t.kind()==Kind.BIG16||t.kind()==Kind.BIG24)).toList();
        assertEquals(List.of(7,11,15,19,23),sBig.stream().map(ScheduledTournament::week).toList());
        assertEquals(List.of(Kind.BIG16,Kind.BIG24,Kind.BIG16,Kind.BIG24,Kind.BIG16),sBig.stream().map(ScheduledTournament::kind).toList());
        for(var b:sBig) { var week=CalendarPlanner.startingIn(cal,b.week());assertTrue(week.stream().noneMatch(t->t.kind()==Kind.STANDARD&&(t.tier()==0||t.tier()==1)),"the big event replaces the S and Tier 1 standards"); }
    }
    @Test void lowerTiersGetBigEventsToo() throws Exception {
        var cal=CalendarPlanner.plan(rules(),1);
        for(int tier=1;tier<=4;tier++) { int t=tier;assertTrue(cal.stream().anyMatch(x->x.tier()==t&&(x.kind()==Kind.BIG16||x.kind()==Kind.BIG24)),"tier "+tier+" hosts a big event"); }
        for(var b:cal)if((b.kind()==Kind.BIG16||b.kind()==Kind.BIG24)&&b.tier()>0)
            assertTrue(CalendarPlanner.startingIn(cal,b.week()).stream().noneMatch(t->t.kind()==Kind.STANDARD&&(t.tier()==b.tier()||t.tier()==b.tier()-1)),"week "+b.week());
    }
    @Test void identitiesAreUniquePerSeasonAndStable() throws Exception {
        var cal=CalendarPlanner.plan(rules(),2);var ids=new HashSet<String>();
        for(var t:cal)assertTrue(ids.add(t.id(2).value()),t.id(2).value());
        assertEquals("s2/major",cal.getLast().id(2).value());assertNotEquals(cal.getFirst().id(1),cal.getFirst().id(2));
        assertThrows(IllegalArgumentException.class,()->CalendarPlanner.plan(rules(),0));
        assertThrows(IllegalArgumentException.class,()->new ScheduledTournament(4,Kind.KNOCKOUT8,0,0));
        assertThrows(IllegalArgumentException.class,()->new ScheduledTournament(4,Kind.STANDARD,-1,0));
    }
}
