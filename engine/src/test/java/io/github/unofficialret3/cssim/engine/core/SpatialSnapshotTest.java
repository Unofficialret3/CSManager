package io.github.unofficialret3.cssim.engine.core;

import io.github.unofficialret3.cssim.engine.map.GridPosition;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

/** Future scorer details cannot accidentally retain mutable or unbounded collections. */
class SpatialSnapshotTest {
    @Test void candidateCopiesItsScoreAndEvidenceCollectionsAndRejectsOversizeDetails() {
        var terms=new ArrayList<>(List.of(new SpatialSnapshot.ScoreTerm("travel",-.25)));
        var evidence=new ArrayList<>(List.of("own team call at tick 30"));
        var candidate=new SpatialSnapshot.Candidate(new GridPosition(1,2),.5,terms,evidence,"");
        terms.clear(); evidence.clear();
        assertEquals(1,candidate.terms().size()); assertEquals(1,candidate.evidence().size());
        assertThrows(UnsupportedOperationException.class,()->candidate.terms().clear());
        assertThrows(IllegalArgumentException.class,()->new SpatialSnapshot.Candidate(new GridPosition(1,2),.5,
                Collections.nCopies(SpatialSnapshot.MAX_DETAILS+1,new SpatialSnapshot.ScoreTerm("travel",.2)),List.of(),""));
        assertThrows(IllegalArgumentException.class,()->new SpatialSnapshot.ScoreTerm("travel",Double.NaN));
    }

    @Test void attentionCopiesItsDetailsRejectsOversizeAndRendersInText() {
        var terms=new ArrayList<>(List.of(new SpatialSnapshot.ScoreTerm("geometry",.55),new SpatialSnapshot.ScoreTerm("smoke",-.35)));
        var hazards=new ArrayList<>(List.of("smoke#0 OBSERVED at=GridPosition[x=7, y=5] since=3 until=40"));
        var attention=new SpatialSnapshot.Attention(12,22,new GridPosition(7,1),"kept:within-margin",1.25,.4,"route",17,
                terms,List.of("belief:2@NORTH conf=0.80 share=0.50 routes=2"),hazards);
        terms.clear(); hazards.clear();
        assertEquals(2,attention.terms().size()); assertEquals(1,attention.knownHazards().size());
        assertThrows(UnsupportedOperationException.class,()->attention.evidenceLabels().clear());
        assertThrows(IllegalArgumentException.class,()->new SpatialSnapshot.Attention(0,1,new GridPosition(0,0),"new",0,0,"none",0,
                Collections.nCopies(SpatialSnapshot.MAX_DETAILS+1,new SpatialSnapshot.ScoreTerm("x",0)),List.of(),List.of()));
        assertThrows(IllegalArgumentException.class,()->new SpatialSnapshot.Attention(0,-1,new GridPosition(0,0),"new",0,0,"none",0,
                List.of(),List.of(),List.of()));
        var snapshot=new SpatialSnapshot(12,new PlayerId(1),Side.T,true,new io.github.unofficialret3.cssim.engine.map.Position(16,16),
                Optional.empty(),Optional.empty(),List.of(),0,0.0,Optional.empty(),Optional.of(new GridPosition(7,1)),List.of(),
                Optional.empty(),Optional.empty(),Optional.of(attention));
        String text=SpatialDiagnostics.text(snapshot);
        assertTrue(text.contains("attention=[tick=12 anchor=GridPosition[x=7, y=1] id=22 decision=kept:within-margin"),text);
        assertTrue(text.contains("smoke=-0.35")&&text.contains("because=[belief:2@NORTH")&&text.contains("knownHazards=[smoke#0 OBSERVED"),text);
        var legacy=new SpatialSnapshot(12,new PlayerId(1),Side.T,true,new io.github.unofficialret3.cssim.engine.map.Position(16,16),
                Optional.empty(),Optional.empty(),List.of(),0,0.0,Optional.empty(),Optional.empty(),List.of(),Optional.empty(),Optional.empty());
        assertTrue(legacy.attention().isEmpty(),"the §2.1-D constructor stays source-compatible");
    }
}
