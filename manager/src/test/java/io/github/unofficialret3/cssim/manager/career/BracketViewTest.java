package io.github.unofficialret3.cssim.manager.career;
import io.github.unofficialret3.cssim.manager.match.*;
import io.github.unofficialret3.cssim.manager.view.BracketView;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

public class BracketViewTest {
    @Test void aFinishedTournamentShowsItsKnockoutRoundsGroupAndChampion() throws Exception {
        var r=CareerRunner.run(1,ScriptedMarket.fundedWorld(40),ScriptedMarket.shortInputs(),1,x->{},c->c,new FastSeries());var s=r.career().season();
        for(var t:s.tournaments().subList(0,12)) {
            var me=t.seeding().getFirst();var v=BracketView.of(s,t.id(),me);
            assertTrue(v.champion().isPresent());assertFalse(v.rounds().isEmpty());
            var last=v.rounds().getLast();assertEquals("Final",last.name());assertEquals(1,last.slots().size());assertEquals(v.champion(),last.slots().getFirst().winner());
            assertTrue(v.rounds().stream().flatMap(x->x.slots().stream()).allMatch(x->x.winner().isPresent()),"everything is decided");
            if(!v.groupName().isEmpty()) { assertFalse(v.group().isEmpty());assertTrue(v.group().stream().anyMatch(l->l.you())||t.fixtures().stream().noneMatch(f->f.clubA().equals(java.util.Optional.of(me))&&f.stage().startsWith("g")),"the club's own group is shown"); }
        }
        assertTrue(BracketView.runningOf(s,s.tournaments().getFirst().seeding().getFirst()).isEmpty(),"nothing is running after the season");
        assertThrows(IllegalArgumentException.class,()->BracketView.of(s,new io.github.unofficialret3.cssim.manager.tournament.TournamentId("nope"),null));
    }
}
