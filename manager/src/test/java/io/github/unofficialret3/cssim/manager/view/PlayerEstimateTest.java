package io.github.unofficialret3.cssim.manager.view;
import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.igl.IglProfile;
import io.github.unofficialret3.cssim.manager.world.*;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
class PlayerEstimateTest {
    static CareerPlayer player(double a,double leadership) {
        return new CareerPlayer(new CareerPlayerId("p"),"P",20,new Attributes(a,a,a,a,a,a,a,a,leadership,a),new Disposition(0.3,-0.2,0.9),new Personality(50,50,77),IglProfile.NEUTRAL);
    }
    @Test void intervalsAreTenEitherSideAndClampedToTheScale() {
        var low=PlayerEstimate.of(player(5,50));var high=PlayerEstimate.of(player(95,50));
        assertEquals(10,low.attributes().size());
        assertEquals(0,low.attribute("aim").low());assertEquals(15,low.attribute("aim").high());
        assertEquals(85,high.attribute("aim").low());assertEquals(100,high.attribute("aim").high());
        assertEquals(40,low.attribute("leadership").low());assertEquals(60,low.attribute("leadership").high());
        assertEquals(List.of("aim","rifling","awping","reaction","gameSense","consistency","communication","discipline","leadership","composure"),low.attributes().stream().map(PlayerEstimate.Interval::attribute).toList());
    }
    @Test void theViewCarriesNoExactValuesPotentialDispositionOrPersonality() {
        var names=Arrays.stream(PlayerEstimate.class.getRecordComponents()).map(c->c.getName()).toList();
        assertEquals(List.of("id","name","age","attributes"),names);
        var text=PlayerEstimate.of(player(61,50)).toString();
        assertFalse(text.contains("77"),"ambition stays private");assertFalse(text.contains("0.9"),"disposition stays private");
        assertEquals(51.0,PlayerEstimate.of(player(61,50)).attribute("aim").low());
    }
    @Test void theLowerBoundMeanAveragesTheTenLowerEdges() {
        assertEquals((9*(60-10)+(50-10))/10.0,PlayerEstimate.of(player(60,50)).lowerBoundMean(),1e-9);
    }
    @Test void whatTheHumanClubSeesIsOffCentreButAlwaysContainsTheTruthAndIsStable() {
        var pl=player(60,60);int offCentre=0;
        for(int seed=0;seed<40;seed++) {
            var e=PlayerEstimate.noisy(pl,10,seed);var again=PlayerEstimate.noisy(pl,10,seed);assertEquals(e,again,"the same world shows the same estimate");
            for(var i:e.attributes()) { assertTrue(i.low()<=60&&60<=i.high(),"the truth stays inside");if(Math.abs((i.low()+i.high())/2-60)>0.5)offCentre++; }
        }
        assertTrue(offCentre>200,"the midpoint is not the truth: "+offCentre+" of 400 intervals are off centre");
        var exact=PlayerEstimate.noisy(pl,0,5);assertTrue(exact.attributes().stream().allMatch(i->i.low()==60&&i.high()==60),"fully scouted means exact");
        var narrow=PlayerEstimate.noisy(pl,2,5);assertTrue(narrow.attributes().stream().allMatch(i->Math.abs((i.low()+i.high())/2-60)<=0.6*2+1e-9),"the shift shrinks with the margin");
        assertNotEquals(PlayerEstimate.noisy(pl,10,1),PlayerEstimate.noisy(pl,10,2),"another world, another shift");
    }
}
