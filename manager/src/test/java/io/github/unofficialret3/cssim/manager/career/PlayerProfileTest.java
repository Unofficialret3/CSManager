package io.github.unofficialret3.cssim.manager.career;
import io.github.unofficialret3.cssim.manager.match.*;
import io.github.unofficialret3.cssim.manager.view.PlayerProfileView;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

public class PlayerProfileTest {
    @Test void aPlayersProfileListsEverySeriesHePlayedWithConsistentTotals() throws Exception {
        var r=CareerRunner.run(1,ScriptedMarket.fundedWorld(40),ScriptedMarket.shortInputs(),1,x->{},c->c,new FastSeries());var c=r.career();
        var results=c.season().results();assertFalse(results.isEmpty());
        var player=results.getFirst().players().getFirst().careerId();
        var p=PlayerProfileView.of(c,player);
        long expected=results.stream().filter(x->x.players().stream().anyMatch(y->y.careerId().equals(player))).count();
        assertEquals(expected,p.matches().size());assertEquals(p.matches().size(),p.totals().series());
        assertEquals(p.matches().stream().mapToInt(PlayerProfileView.MatchLine::kills).sum(),p.totals().kills());
        assertEquals(p.matches().stream().filter(PlayerProfileView.MatchLine::won).count(),p.totals().wins());
        assertFalse(p.fullName().isBlank());assertTrue(p.overallLow()<=p.overallHigh());assertTrue(p.potentialLow()<=p.potentialHigh());assertTrue(p.potentialLow()>=p.overallLow()-1e-9);
        var pot=PlayerProfileView.potential(c,player);assertEquals(p.potentialLow(),pot[0],1e-9);assertEquals(p.potentialHigh(),pot[1],1e-9);
        assertEquals(10,p.estimate().size());assertTrue(p.exact().isEmpty(),"no club is controlled: nobody is an own player");
    }
}
