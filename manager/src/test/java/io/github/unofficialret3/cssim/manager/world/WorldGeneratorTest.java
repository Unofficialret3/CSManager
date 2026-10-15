package io.github.unofficialret3.cssim.manager.world;
import io.github.unofficialret3.cssim.manager.data.PrototypeRulesJson;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class WorldGeneratorTest {
    @Test void generatesReproducibleValidWorldsWithCallerAndStyleVariety() throws Exception {
        var rules=PrototypeRulesJson.bundled();var a=WorldGenerator.generate(42,rules);
        assertEquals(a,WorldGenerator.generate(42,rules));assertNotEquals(a,WorldGenerator.generate(43,rules));
        assertEquals(8,a.clubs().size());assertEquals(52,a.players().size(),"forty club players plus the initial free-agent pool");
        assertEquals("club-01",a.clubs().getFirst().id().value());assertEquals("player-040",a.players().get(39).id().value());assertEquals("free-agent-12",a.players().getLast().id().value());
        for(var club:a.clubs())assertEquals(club.activeRoster().getFirst(),club.designatedIgl());
        for(var p:a.players().subList(0,40)){assertTrue(p.age()>=18&&p.age()<=28);assertTrue(p.attributes().aim()>=50&&p.attributes().aim()<=80);}
        assertTrue(a.players().stream().map(CareerPlayer::disposition).distinct().count()>1);
        assertTrue(a.players().stream().map(CareerPlayer::iglProfile).distinct().count()>1);
    }
}
