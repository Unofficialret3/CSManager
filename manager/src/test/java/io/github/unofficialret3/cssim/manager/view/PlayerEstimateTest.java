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
}
