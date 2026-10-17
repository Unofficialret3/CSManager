package io.github.unofficialret3.cssim.manager.world;
import io.github.unofficialret3.cssim.manager.data.PrototypeRulesJson;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
class LargeWorldGeneratorTest {
    @Test void fiftyClubsWithTwoHundredFiftyStartersAndTwentyFreeAgentsAreReproducibleAndUnique() throws Exception {
        var rules=PrototypeRulesJson.bundledWorld();var a=WorldGenerator.generate(42,rules);var b=WorldGenerator.generate(42,rules);
        assertEquals(a,b);assertNotEquals(a,WorldGenerator.generate(43,rules));
        assertEquals(50,a.clubs().size());assertEquals(250+20,a.players().size());assertEquals(270,a.players().stream().map(CareerPlayer::id).distinct().count());
        assertEquals(50,a.clubs().stream().map(Club::id).distinct().count());assertEquals("club-50",a.clubs().getLast().id().value());
        for(var c:a.clubs()) { assertEquals(5,c.registeredRoster().size());assertEquals(c.registeredRoster(),c.activeRoster()); }
        var free=a.players().stream().filter(p->a.ownerOf(p.id()).isEmpty()).toList();assertEquals(20,free.size());
        assertTrue(free.stream().allMatch(p->p.age()>=16&&p.age()<=34));assertTrue(free.stream().anyMatch(p->p.age()<=19),"young talents");assertTrue(free.stream().anyMatch(p->p.age()>=30),"veterans without a team");
    }
    @Test void clubQualityVariesSoTheStrongestClubClearlyBeatsTheWeakest() throws Exception {
        var w=WorldGenerator.generate(7,PrototypeRulesJson.bundledWorld());
        var means=w.clubs().stream().map(c->c.registeredRoster().stream().mapToDouble(p->{var x=w.player(p).attributes();return (x.aim()+x.rifling()+x.awping()+x.reaction()+x.gameSense()+x.consistency()+x.communication()+x.discipline()+x.leadership()+x.composure())/10;}).average().orElseThrow()).sorted().toList();
        assertTrue(means.getLast()-means.getFirst()>6,"strongest and weakest club differ by more than six points: "+means.getFirst()+" .. "+means.getLast());
    }
    @Test void theLegacyEightTeamWorldIsUnchanged() throws Exception {
        var legacy=PrototypeRulesJson.bundled();var w=WorldGenerator.generate(42,legacy);
        assertEquals(8,w.clubs().size());assertEquals(52,w.players().size());assertEquals(w,WorldGenerator.generate(42,legacy));
        assertEquals("free-agent-12",w.players().getLast().id().value());
    }
}
