package io.github.unofficialret3.cssim.manager.ranking;
import io.github.unofficialret3.cssim.manager.world.*;
import io.github.unofficialret3.cssim.manager.tournament.FixtureId;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
class RankingTableTest {
    @Test void ranksSeriesOnceWithStableTieBreakAndZeroSum() {
        var a=new ClubId("a");var b=new ClubId("b");var table=RankingTable.initial(List.of(b,a),new RankingRules(1000,24,400));
        assertEquals(List.of(a,b),table.ordered().stream().map(RankingEntry::club).toList());
        var id=new FixtureId("f1");var update=table.apply(id,a,b);var next=update.table();
        assertEquals(1012,next.rating(a));assertEquals(988,next.rating(b));assertEquals(1,next.history().size());
        assertEquals(next,next.apply(id,a,b).table());
        assertThrows(IllegalArgumentException.class,()->next.apply(id,b,a));
        assertThrows(IllegalArgumentException.class,()->next.apply(new FixtureId("bad"),a,a));
        assertThrows(IllegalArgumentException.class,()->next.apply(new FixtureId("bad"),a,new ClubId("missing")));
        assertEquals(2000,next.apply(new FixtureId("f2"),b,a).table().entries().stream().mapToInt(RankingEntry::rating).sum());
        assertTrue(next.apply(new FixtureId("f2"),b,a).winnerAfter()-next.rating(b)>12);
    }
}
