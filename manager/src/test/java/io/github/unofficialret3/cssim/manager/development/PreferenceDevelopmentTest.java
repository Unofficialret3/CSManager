package io.github.unofficialret3.cssim.manager.development;

import io.github.unofficialret3.cssim.manager.world.Personality;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PreferenceDevelopmentTest {
    // These literals catch incorrect thresholds, target overshoot and accidentally rounded development.
    @Test void dispositionSuccessMovesOnlyTowardTheTargetAndFailureHasNoProgress() throws Exception {
        var r=DevelopmentRulesJson.bundled(); var p=new Personality(50,50,50);
        assertEquals(0.004,PreferenceDevelopment.disposition(0,0.5,21,p,0,50,1,1,0.25,r),1e-12);
        assertEquals(0,PreferenceDevelopment.disposition(0,0.5,21,p,0,50,1,1,Math.nextDown(0.25),r));
        assertEquals(-0.004,PreferenceDevelopment.disposition(0,-0.5,21,p,0,50,1,1,0.5,r),1e-12);
        assertEquals(0.001,PreferenceDevelopment.disposition(0,0.001,21,p,0,50,5,1,0.5,r),1e-12);
        assertEquals(0,PreferenceDevelopment.disposition(0,0,21,p,0,50,1,1,0.5,r));
    }
    @Test void mapTrainingAndWellbeingUseWeekStartFactorsAndExactSlotAccounting() throws Exception {
        var r=DevelopmentRulesJson.bundled(); var p=new Personality(50,50,50);
        assertEquals(50.2,PreferenceDevelopment.mapKnowledge(50,21,p,0,50,1,1,r),1e-12);
        assertEquals(100,PreferenceDevelopment.mapKnowledge(100,21,p,0,50,5,1,r));
        assertEquals(26,PreferenceDevelopment.load(0,3,4,1,0,r));
        assertEquals(25,PreferenceDevelopment.load(50,0,0,0,5,r));
        assertEquals(53,PreferenceDevelopment.morale(50,2,1,1,26,r));
        assertEquals(50,PreferenceDevelopment.morale(50,0,0,0,80,r));
        assertEquals(48,PreferenceDevelopment.morale(50,0,0,0,Math.nextUp(80),r));
        assertEquals(100,PreferenceDevelopment.load(100,4,5,0,0,r));
    }
    @Test void agePersonalityCoachAndWeekStartWellbeingMultiplyPreferenceGains() throws Exception {
        var r=DevelopmentRulesJson.bundled(); var p=new Personality(0,0,100);
        assertEquals(50.009375,PreferenceDevelopment.mapKnowledge(50,29,p,100,0,1,1.25,r),1e-12);
        assertEquals(0.0001875,PreferenceDevelopment.disposition(0,0.5,29,p,100,0,1,1.25,0.5,r),1e-12);
    }
    @Test void invalidFactorsCannotProduceNonFiniteOrUnboundedValues() throws Exception {
        var r=DevelopmentRulesJson.bundled(); var p=new Personality(50,50,50);
        assertThrows(IllegalArgumentException.class,()->PreferenceDevelopment.disposition(0,0.5,21,p,0,50,1,1,Double.NaN,r));
        assertThrows(IllegalArgumentException.class,()->PreferenceDevelopment.mapKnowledge(50,21,p,0,50,1,Double.NaN,r));
        assertThrows(IllegalArgumentException.class,()->PreferenceDevelopment.load(0,-1,0,0,5,r));
    }
}
