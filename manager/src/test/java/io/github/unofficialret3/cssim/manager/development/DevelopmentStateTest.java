package io.github.unofficialret3.cssim.manager.development;
import io.github.unofficialret3.cssim.manager.data.PrototypeRulesJson;
import io.github.unofficialret3.cssim.manager.world.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class DevelopmentStateTest {
    private static final List<String> MAPS=List.of("Map1","Map2","Map3","Map4","Map5","Map6","Map7");
    @Test void initializesAllPlayersAndAgesByRealWeeks() throws Exception {
        var world=WorldGenerator.generate(42,PrototypeRulesJson.bundled());
        var rules=DevelopmentRulesJson.bundled();
        var state=DevelopmentState.initial(world,42,MAPS,rules);
        assertEquals(40,state.players().size());assertEquals(state,DevelopmentState.initial(world,42,MAPS,rules));
        assertNotEquals(state.players(),DevelopmentState.initial(world,43,MAPS,rules).players());
        for(var player:world.players()) {
            var d=state.player(player.id());
            assertEquals(player.age(),d.ageAt(1));assertEquals(player.age(),d.ageAt(52));assertEquals(player.age()+1,d.ageAt(53));
            assertEquals(Collections.nCopies(7,50.0),d.mapKnowledge());assertEquals(0,d.load());assertEquals(50,d.morale());
            double[] values={player.attributes().aim(),player.attributes().rifling(),player.attributes().awping(),player.attributes().reaction(),player.attributes().gameSense(),player.attributes().consistency(),player.attributes().communication(),player.attributes().discipline(),player.attributes().leadership(),player.attributes().composure()};
            for(int i=0;i<10;i++) assertTrue(d.targets().get(i)>=values[i]&&d.targets().get(i)<=Math.min(100,values[i]+30));
            assertThrows(IllegalArgumentException.class,()->d.ageAt(0));
        }
        assertThrows(UnsupportedOperationException.class,()->state.players().clear());
        assertThrows(UnsupportedOperationException.class,()->state.player(world.players().getFirst().id()).targets().clear());
    }
    @Test void rejectsMissingMapsDuplicateIdentitiesAndInvalidValues() throws Exception {
        var world=WorldGenerator.generate(42,PrototypeRulesJson.bundled());var rules=DevelopmentRulesJson.bundled();
        assertThrows(IllegalArgumentException.class,()->DevelopmentState.initial(world,42,MAPS.subList(0,6),rules));
        assertThrows(IllegalArgumentException.class,()->DevelopmentState.initial(world,42,Collections.nCopies(7,"Map1"),rules));
        var state=DevelopmentState.initial(world,42,MAPS,rules);var d=state.players().getFirst();
        var duplicated=new ArrayList<>(state.players());duplicated.set(1,d);
        assertThrows(IllegalArgumentException.class,()->state.withPlayers(world,duplicated));
        assertThrows(IllegalArgumentException.class,()->state.withPlayers(world,state.players().subList(0,39)));
        assertThrows(IllegalArgumentException.class,()->new PlayerDevelopment(d.id(),d.startAge(),1,Collections.nCopies(10,Double.NaN),d.mapKnowledge(),0,50));
        assertThrows(IllegalArgumentException.class,()->new PlayerDevelopment(d.id(),d.startAge(),1,d.targets(),List.of(50.0),0,50));
        assertThrows(IllegalArgumentException.class,()->new PlayerDevelopment(d.id(),d.startAge(),1,d.targets(),d.mapKnowledge(),0,Double.POSITIVE_INFINITY));
    }
}
