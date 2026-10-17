package io.github.unofficialret3.cssim.manager.world;
import io.github.unofficialret3.cssim.manager.data.PrototypeRulesJson;
import io.github.unofficialret3.cssim.manager.development.*;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
class PotentialModelTest {
    @Test void theLegacyModelChangesNothingAndTheLargeModelAddsHeadroomThatIsLargerForTheYoung() throws Exception {
        var w=WorldGenerator.generate(5,PrototypeRulesJson.bundledWorld());var model=PotentialModel.large(5);
        assertFalse(PotentialModel.none().enabled());assertEquals(0,PotentialModel.none().bonus(w.players().getFirst()));
        double youngMax=0,oldMax=0;boolean young=false,old=false;
        for(var p:w.players()) { double b=model.bonus(p);assertTrue(b>=0&&b<=30);assertEquals(b,model.bonus(p),"deterministic");
            if(p.age()<=20) { youngMax=Math.max(youngMax,b);young=true; } if(p.age()>=29) { oldMax=Math.max(oldMax,b);old=true; } }
        assertTrue(young&&old);assertTrue(youngMax>oldMax,"young players have more headroom: "+youngMax+" vs "+oldMax);
        assertNotEquals(PotentialModel.large(6).bonus(w.players().getFirst()),model.bonus(w.players().getFirst()),"another world draws another talent");
    }
    @Test void extrasAreDrawnTowardsHighTalentSoSomeEndAboveStarters() {
        var model=PotentialModel.large(11);var extras=ProspectGenerator.topUpLarge(11,1,400,16,22);
        double asExtras=0,asStarters=0;
        for(int i=0;i<extras.size();i++) { var p=extras.get(i);var twin=new CareerPlayer(new CareerPlayerId(String.format(Locale.ROOT,"player-%03d",i+1)),p.name(),p.age(),p.attributes(),p.disposition(),p.personality(),p.iglProfile());
            asExtras+=model.bonus(p);asStarters+=model.bonus(twin); }
        assertTrue(asExtras>asStarters*1.1,"the same ages draw more headroom as free-agent extras: "+asExtras/400+" vs "+asStarters/400);
    }
    @Test void softTargetsIncludeTheBonusOnlyInTheLargeWorld() throws Exception {
        var rules=DevelopmentRulesJson.bundled();var maps=List.of("Map1","Map2","Map3","Map4","Map5","Map6","Map7");
        var w=WorldGenerator.generate(3,PrototypeRulesJson.bundledWorld());
        var plain=DevelopmentState.initial(w,3,maps,rules);var rich=DevelopmentState.initial(w,3,maps,rules,PotentialModel.large(3));
        var p=w.players().stream().filter(x->x.age()<=19).findFirst().orElseThrow();double bonus=PotentialModel.large(3).bonus(p);
        assertTrue(bonus>0);
        assertEquals(StrictMath.min(100,plain.player(p.id()).targets().getFirst()+bonus),rich.player(p.id()).targets().getFirst(),1e-9);
        var legacy=WorldGenerator.generate(3,PrototypeRulesJson.bundled());
        assertEquals(DevelopmentState.initial(legacy,3,maps,rules),DevelopmentState.initial(legacy,3,maps,rules,PotentialModel.none()));
    }
}
