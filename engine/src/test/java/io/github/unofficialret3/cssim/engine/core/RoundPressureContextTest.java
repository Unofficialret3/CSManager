package io.github.unofficialret3.cssim.engine.core;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RoundPressureContextTest {
    @Test void openingNeutralAndLateCloseScoresRaiseImportanceSymmetrically() {
        assertEquals(0, RoundPressureContext.NEUTRAL.importance());
        var early = new RoundPressureContext(2,2,2,2,13,false);
        var late = new RoundPressureContext(11,11,11,11,13,false);
        var point = new RoundPressureContext(12,11,12,11,13,false);
        var swapped = new RoundPressureContext(11,12,11,12,13,false);
        assertTrue(late.importance() > early.importance());
        assertTrue(point.importance() > late.importance());
        assertTrue(point.mapPoint(Side.T));
        assertFalse(point.mapPoint(Side.CT));
        assertEquals(point.importance(), swapped.importance());
        assertTrue(swapped.mapPoint(Side.CT));
    }

    @Test void overtimeUsesLocalBlockScoreAndResetsDespiteLargeCumulativeTotals() {
        var opening = new RoundPressureContext(18,18,0,0,4,true);
        assertEquals(.2, opening.importance());
        assertFalse(opening.mapPoint(Side.T));
        var point = new RoundPressureContext(21,20,3,2,4,true);
        assertTrue(point.mapPoint(Side.T));
        assertFalse(point.mapPoint(Side.CT));
        assertTrue(point.importance() > opening.importance());
        for (int t=0;t<=4;t++) for (int ct=0;ct<=4;ct++) {
            double pressure = new RoundPressureContext(30,30,t,ct,4,true).importance();
            assertTrue(pressure >= 0 && pressure <= .8);
        }
        assertThrows(IllegalArgumentException.class, () -> new RoundPressureContext(0,0,1,0,13,false));
    }
}
