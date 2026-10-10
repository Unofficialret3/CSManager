package io.github.unofficialret3.cssim.manager.tournament;
import io.github.unofficialret3.cssim.manager.world.*;
import io.github.unofficialret3.cssim.manager.data.PrototypeRulesJson;
import io.github.unofficialret3.cssim.manager.ranking.*;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
class TournamentPlannerTest {
    @Test void freezesMajorBracketAndAdvancesWinnersOnly() throws Exception {
        var w=WorldGenerator.generate(42,PrototypeRulesJson.bundled());
        var ranking=RankingTable.initial(w.clubs().stream().map(Club::id).toList(),new RankingRules(1000,24,400));
        var t=TournamentPlanner.major(ranking,w,42);var order=t.seeding();
        assertEquals(7,t.fixtures().size());
        int[][] pairs={{0,7},{3,4},{1,6},{2,5}};
        for(int i=0;i<4;i++){assertEquals(order.get(pairs[i][0]),t.fixtures().get(i).clubA().orElseThrow());assertEquals(order.get(pairs[i][1]),t.fixtures().get(i).clubB().orElseThrow());}
        var changed=ranking.apply(new FixtureId("outside"),order.getLast(),order.getFirst()).table();
        assertNotEquals(order,changed.ordered().stream().map(RankingEntry::club).toList());assertEquals(order,t.seeding());
        assertThrows(IllegalArgumentException.class,()->t.recordWinner(t.fixtures().get(6).id(),order.getFirst()));
        assertThrows(IllegalArgumentException.class,()->t.recordWinner(t.fixtures().getFirst().id(),order.get(2)));
        var next=t.recordWinner(t.fixtures().getFirst().id(),order.getFirst());
        assertEquals(next,next.recordWinner(t.fixtures().getFirst().id(),order.getFirst()));
        var completedQuarter=next;assertThrows(IllegalArgumentException.class,()->completedQuarter.recordWinner(t.fixtures().getFirst().id(),order.getLast()));
        while(next.nextFixture().isPresent()){var f=next.nextFixture().orElseThrow();next=next.recordWinner(f.id(),f.clubA().orElseThrow());}
        assertEquals(order.getFirst(),next.champion().orElseThrow());assertTrue(next.isFinished());
    }
    @Test void regularDrawIsReproducibleAndKeepsAllEightClubs() throws Exception {
        var w=WorldGenerator.generate(42,PrototypeRulesJson.bundled());var t=TournamentPlanner.regular(1,w,42);
        assertEquals(t,TournamentPlanner.regular(1,w,42));assertEquals(8,t.seeding().stream().distinct().count());
        assertNotEquals(t.seeding(),TournamentPlanner.regular(2,w,42).seeding());
        assertThrows(IllegalArgumentException.class,()->TournamentPlanner.regular(4,w,42));
        assertThrows(IllegalArgumentException.class,()->t.recordWinner(new FixtureId("unknown"),w.clubs().getFirst().id()));
    }
}
