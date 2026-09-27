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
}
