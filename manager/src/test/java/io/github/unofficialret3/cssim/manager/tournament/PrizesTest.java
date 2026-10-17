package io.github.unofficialret3.cssim.manager.tournament;
import io.github.unofficialret3.cssim.manager.data.PrototypeRulesJson;
import io.github.unofficialret3.cssim.manager.tournament.TournamentState.*;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
class PrizesTest {
    static TournamentState done(Kind kind,int n,long seed) { return TournamentFormatTest.play(TournamentFormatTest.open(kind,n),TournamentFormatTest.random(seed)); }
    @Test void everyClassTableAddsUpToTheWholePool() {
        for(var k:List.of(Kind.STANDARD,Kind.BIG16,Kind.BIG24,Kind.MAJOR))assertEquals(Prizes.WHOLE,Prizes.classShares(k).values().stream().mapToLong(Long::longValue).sum(),k.toString());
        assertThrows(IllegalArgumentException.class,()->Prizes.classShares(Kind.KNOCKOUT8));
    }
    @Test void payoutsAddUpToThePoolExactlyEvenWithRoundingAndGiveTheWinnerAtLeastItsShare() {
        long[] pools={100_000_000,100_000_007,1,0,999_999_999};
        for(var k:List.of(Kind.STANDARD,Kind.BIG16,Kind.BIG24,Kind.MAJOR)) {
            int n=k.teams();var t=done(k,n,5);
            for(long pool:pools) {
                var pay=Prizes.payouts(t,pool);assertEquals(pool,pay.values().stream().mapToLong(Long::longValue).sum(),k+" pool "+pool);assertEquals(n,pay.size());
                var winner=t.champion().orElseThrow();assertTrue(pay.get(winner)>=pool*Prizes.classShares(k).get(Placement.WINNER)/Prizes.WHOLE);
                assertTrue(pay.values().stream().allMatch(v->v>=0));
            }
        }
    }
    @Test void theTwelveTeamTableMatchesTheOwnerPercentagesAndEqualFinishesShareEqually() {
        var t=done(Kind.STANDARD,12,3);var pay=Prizes.payouts(t,1_200_000_000L);var place=t.placements();
        long winner=0,finalist=0;var semis=new ArrayList<Long>();var quarters=new ArrayList<Long>();var exits=new ArrayList<Long>();
        for(var e:pay.entrySet()) switch(place.get(e.getKey())) { case WINNER->winner=e.getValue();case FINALIST->finalist=e.getValue();case SEMIFINALIST->semis.add(e.getValue());case QUARTERFINALIST->quarters.add(e.getValue());case GROUP_EXIT->exits.add(e.getValue());default->fail(); }
        assertEquals(720_000_000L,winner);assertEquals(180_000_000L,finalist);assertEquals(List.of(72_000_000L,72_000_000L),semis);assertEquals(List.of(36_000_000L,36_000_000L),quarters);
        assertEquals(6,exits.size());assertEquals(1,new HashSet<>(exits).size(),"the six group exits share equally");assertEquals(84_000_000L,exits.getFirst()*6);
    }
    @Test void poolsComeFromTheWorldCardByFormatAndTier() throws Exception {
        var w=PrototypeRulesJson.bundledWorld().world().orElseThrow();
        var std=TournamentFormats.open(Kind.STANDARD,new TournamentId("a"),4,2,0,1,TournamentFormatTest.field(12),List.of());
        var big=TournamentFormats.open(Kind.BIG16,new TournamentId("b"),4,0,0,1,TournamentFormatTest.field(16),List.of());
        var major=TournamentFormats.open(Kind.MAJOR,new TournamentId("c"),24,-1,0,1,TournamentFormatTest.field(32),List.of());
        assertEquals(25_000_000L,Prizes.poolCents(w,std));assertEquals(150_000_000L,Prizes.poolCents(w,big));assertEquals(200_000_000L,Prizes.poolCents(w,major));
    }
    @Test void anUnfinishedTournamentCannotBePaid() {
        assertThrows(IllegalStateException.class,()->Prizes.payouts(TournamentFormatTest.open(Kind.STANDARD,12),1000));
    }
}
