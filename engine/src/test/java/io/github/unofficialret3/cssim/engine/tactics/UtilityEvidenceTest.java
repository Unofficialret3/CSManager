package io.github.unofficialret3.cssim.engine.tactics;
import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.map.*;
import io.github.unofficialret3.cssim.engine.perception.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class UtilityEvidenceTest {
    @Test void absentStaleAndWrongZoneUtilityNeverProvesAnEmptySite() {
        var predicate=new EnemyUtilityObserved(new ZoneId("MID"),UtilityKind.SMOKE,10);
        var belief=new EnemyUtilityBelief(0,UtilityKind.SMOKE,new ZoneId("MID"),5,"SIGHT");
        var fresh=new RestrictedRoundView(Side.CT,10,80,BombStateSummary.NOT_PLANTED,List.of(),List.of(),List.of(),List.of(belief));
        var stale=new RestrictedRoundView(Side.CT,16,80,BombStateSummary.NOT_PLANTED,List.of(),List.of(),List.of(),List.of(belief));
        assertEquals(TriState.TRUE,predicate.evaluate(fresh,null));
        assertEquals(TriState.UNKNOWN,predicate.evaluate(stale,null));
        assertEquals(TriState.UNKNOWN,new EnemyUtilityObserved(new ZoneId("B_SITE"),UtilityKind.SMOKE,10).evaluate(fresh,null));
        assertEquals(TriState.UNKNOWN,predicate.evaluate(new RestrictedRoundView(Side.CT,10,80,BombStateSummary.NOT_PLANTED,List.of(),List.of()),null));
        var state=new BeliefState();state.observeUtility(belief);state.observeUtility(belief);assertEquals(1,state.utilityBeliefs().size());
    }
}
