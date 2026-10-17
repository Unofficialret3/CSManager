package io.github.unofficialret3.cssim.manager.ranking;
import io.github.unofficialret3.cssim.manager.tournament.FixtureId;
import io.github.unofficialret3.cssim.manager.world.ClubId;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
class RankingV2Test {
    static final RankingRules RULES=new RankingRules(1000,60,400,1000,true);
    static ClubId c(int i) { return new ClubId(String.format("club-%02d",i)); }
    static List<ClubId> clubs(int n) { var l=new ArrayList<ClubId>();for(int i=1;i<=n;i++)l.add(c(i));return l; }
    static FixtureId f(int i) { return new FixtureId("f"+i); }
    @Test void theTableStartsEvenlySpreadFromTheCapDownToTheBottomInGivenOrder() {
        var t=RankingTable.spread(clubs(50),RULES,100);var o=t.ordered();
        assertEquals(c(1),o.getFirst().club());assertEquals(1000,o.getFirst().rating());assertEquals(c(50),o.getLast().club());assertEquals(100,o.getLast().rating());
        for(int i=1;i<o.size();i++)assertTrue(o.get(i-1).rating()>o.get(i).rating(),"strictly descending at "+i);
        assertThrows(IllegalArgumentException.class,()->RankingTable.spread(clubs(5),new RankingRules(1000,60,400),100),"a spread start needs a cap");
        assertThrows(IllegalArgumentException.class,()->RankingTable.spread(clubs(5),RULES,1000));
    }
    @Test void aLeaderAtTheCapGainsNothingButTheLoserStillLosesAtLeastOnePoint() {
        var t=RankingTable.spread(clubs(10),RULES,100);int loserBefore=t.rating(c(2));
        var u=t.apply(f(1),c(1),c(2));
        assertEquals(1000,u.winnerAfter());assertEquals(1000,u.table().rating(c(1)));assertTrue(u.loserAfter()<=loserBefore-1,"loser loses at least one");
        assertEquals(0,u.table().history().getFirst().delta());assertTrue(u.table().history().getFirst().loss()>=1);
    }
    @Test void aClubAtZeroStaysAtZeroAndNeverGoesNegative() {
        var rules=new RankingRules(1000,60,400,1000,true);var t=RankingTable.spread(clubs(3),rules,0);
        assertEquals(0,t.rating(c(3)));var u=t.apply(f(1),c(1),c(3));assertEquals(0,u.table().rating(c(3)));
        for(int i=0;i<20;i++)t=t.apply(f(10+i),c(2),c(3)).table();
        assertEquals(0,t.rating(c(3)));assertTrue(t.entries().stream().allMatch(e->e.rating()>=0&&e.rating()<=1000));
    }
    @Test void aNearCapWinGainsOnlyTheRemainingPointsAndTheLoserLosesThatMuchOrOne() {
        var t=RankingTable.spread(clubs(10),RULES,100);
        // push club 1 to 998 by letting it lose once to a weak club first is not needed: use a club just below the cap.
        var close=RankingTable.fromStart(RULES,Map.of(c(1),998,c(2),990,c(3),50),List.of(c(1),c(2),c(3)));
        var u=close.apply(f(1),c(1),c(2));assertEquals(1000,u.winnerAfter());assertEquals(2,u.winnerAfter()-u.winnerBefore());assertEquals(2,u.loserBefore()-u.loserAfter());
    }
    @Test void equalPointsKeepTheClubThatWasAheadAndAClubMustSurpassToOvertake() {
        var start=RankingTable.fromStart(RULES,Map.of(c(1),500,c(2),500,c(3),400),List.of(c(2),c(1),c(3)));
        assertEquals(List.of(c(2),c(1),c(3)),start.ordered().stream().map(RankingEntry::club).toList(),"equal points keep the given order, not the club ID order");
        // a result that leaves both equal cannot occur; make club 1 pass club 2 strictly:
        var u=start.apply(f(1),c(1),c(2)).table();
        assertEquals(c(1),u.ordered().getFirst().club());assertTrue(u.rating(c(1))>u.rating(c(2)));
        // club 3 beats club 1: ends below or above strictly; order follows points, ties keep the previous order
        var v=u.apply(f(2),c(3),c(1)).table();
        for(int i=1;i<v.ordered().size();i++)assertTrue(v.ordered().get(i-1).rating()>=v.ordered().get(i).rating());
    }
    @Test void aDuplicateResultIsANoOpAndAConflictingOneIsRejected() {
        var t=RankingTable.spread(clubs(4),RULES,100);var u=t.apply(f(1),c(2),c(3)).table();
        assertSame(u,u.apply(f(1),c(2),c(3)).table());assertThrows(IllegalArgumentException.class,()->u.apply(f(1),c(3),c(2)));
    }
    @Test void manyResultsKeepTheOrderConsistentWithThePointsAndInsideTheLimits() {
        var t=RankingTable.spread(clubs(20),RULES,100);var rng=new Random(7);
        for(int i=0;i<500;i++) { int a=rng.nextInt(20),b=(a+1+rng.nextInt(19))%20;t=t.apply(f(i),c(a+1),c(b+1)).table(); }
        var o=t.ordered();for(int i=1;i<o.size();i++)assertTrue(o.get(i-1).rating()>=o.get(i).rating());
        assertTrue(o.stream().allMatch(e->e.rating()>=0&&e.rating()<=1000));assertEquals(500,t.history().size());
    }
    @Test void legacyTablesStillBreakTiesByClubIdAndStayZeroSum() {
        var t=RankingTable.initial(clubs(3),new RankingRules(1000,24,400));assertEquals(c(1),t.ordered().getFirst().club());
        var u=t.apply(f(1),c(3),c(2));assertEquals(u.winnerAfter()-u.winnerBefore(),u.loserBefore()-u.loserAfter());
    }
    @Test void aCappedTableRoundTripsThroughItsCodecIncludingStartOrderAndLosses() {
        var t=RankingTable.spread(clubs(12),RULES,100);var rng=new Random(3);
        for(int i=0;i<60;i++) { int a=rng.nextInt(12),b=(a+1+rng.nextInt(11))%12;t=t.apply(f(i),c(a+1),c(b+1)).table(); }
        var hot=io.github.unofficialret3.cssim.engine.data.JsonParser.parse(io.github.unofficialret3.cssim.engine.data.JsonWriter.write(io.github.unofficialret3.cssim.manager.persistence.RankingCodec.encodeHot(t)));
        var history=new ArrayList<Object>();for(var r:t.history())history.add(io.github.unofficialret3.cssim.engine.data.JsonParser.parse(io.github.unofficialret3.cssim.engine.data.JsonWriter.write(io.github.unofficialret3.cssim.manager.persistence.RankingCodec.encodeResult(r))));
        assertEquals(t,io.github.unofficialret3.cssim.manager.persistence.RankingCodec.decode(hot,RULES,history));
    }
}
