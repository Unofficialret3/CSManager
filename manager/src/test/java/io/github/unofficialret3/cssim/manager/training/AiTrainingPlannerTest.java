package io.github.unofficialret3.cssim.manager.training;

import io.github.unofficialret3.cssim.engine.core.Attributes;
import io.github.unofficialret3.cssim.manager.data.PrototypeRulesJson;
import io.github.unofficialret3.cssim.manager.development.*;
import io.github.unofficialret3.cssim.manager.world.*;
import io.github.unofficialret3.cssim.manager.training.TrainingAllocation.Category;
import io.github.unofficialret3.cssim.manager.training.TrainingTarget.*;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class AiTrainingPlannerTest {
    private static final List<String> MAPS=List.of("a","b","c","d","e","f","g");

    @Test void choosesThreeAttributeOneMapOneRecoveryWithCanonicalTies() throws Exception {
        var original=WorldGenerator.generate(7,PrototypeRulesJson.bundled());
        var world=new WorldState(original.clubs(),original.players().stream().map(p->new CareerPlayer(p.id(),p.name(),p.age(),
                new Attributes(50,50,50,50,50,50,50,50,50,50),p.disposition(),p.personality(),p.iglProfile())).toList());
        var development=DevelopmentState.initial(world,7,MAPS,DevelopmentRulesJson.bundled());
        var order=AiTrainingPlanner.plan(world,development,world.clubs().getFirst().id(),1,1,MAPS);
        assertEquals(3,order.allocation().slotsFor(Category.ATTRIBUTE));
        assertEquals(1,order.allocation().slotsFor(Category.MAP_KNOWLEDGE));
        assertEquals(1,order.allocation().slotsFor(Category.RECOVERY));
        assertEquals(0,order.allocation().slotsFor(Category.DISPOSITION));
        assertEquals(5,order.allocation().total());assertEquals(10,order.targets().size());
        assertTrue(order.targets().stream().filter(AttributeTarget.class::isInstance).map(AttributeTarget.class::cast).allMatch(t->t.attribute()==AttributeKey.AIM));
        assertTrue(order.targets().stream().filter(MapTarget.class::isInstance).map(MapTarget.class::cast).allMatch(t->t.mapId().equals("a")));
        assertEquals(order,AiTrainingPlanner.plan(world,development,order.club(),1,1,MAPS));
        order.validate(world,MAPS);
    }

    @Test void selectsOwnWeakestAttributeAndMapByIdentityEvenWhenPoolIsReordered() throws Exception {
        var original=WorldGenerator.generate(7,PrototypeRulesJson.bundled());
        var world=new WorldState(original.clubs(),original.players().stream().map(p->new CareerPlayer(p.id(),p.name(),p.age(),
                new Attributes(90,20,30,80,70,60,50,40,25,20),p.disposition(),p.personality(),p.iglProfile())).toList());
        var development=DevelopmentState.initial(world,7,MAPS,DevelopmentRulesJson.bundled());
        development=development.withPlayers(world,development.players().stream().map(p->new PlayerDevelopment(p.id(),p.startAge(),p.startWeek(),p.targets(),List.of(70.,60.,50.,40.,30.,10.,10.),p.load(),p.morale())).toList());
        var pool=List.of("g","f","e","d","c","b","a");
        var order=AiTrainingPlanner.plan(world,development,world.clubs().getFirst().id(),2,2,pool);
        assertTrue(order.targets().stream().filter(AttributeTarget.class::isInstance).map(AttributeTarget.class::cast).allMatch(t->t.attribute()==AttributeKey.RIFLING));
        assertTrue(order.targets().stream().filter(MapTarget.class::isInstance).map(MapTarget.class::cast).allMatch(t->t.mapId().equals("g")));
        var d=development;
        assertThrows(IllegalArgumentException.class,()->AiTrainingPlanner.plan(world,d,order.club(),2,2,List.of("unknown")));
        assertThrows(IllegalArgumentException.class,()->AiTrainingPlanner.plan(world,d,order.club(),1,2,MAPS));
    }
}
