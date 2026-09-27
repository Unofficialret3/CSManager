package io.github.unofficialret3.cssim.batch;

import io.github.unofficialret3.cssim.engine.core.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Diagnostic consumers must not perturb decisions, events, mutable movement or RNG. */
class SpatialDiagnosticsTest {
    @Test void toggledRepeatedSnapshotAndTextReadsPreserveWholeMatchAndRng() throws Exception {
        var inputs=MatchInputs.load(MatchInputs.DIAGNOSTIC_POOL,1);
        var setup=inputs.setup();
        inputs=inputs.withSetup(new FullMatchSetup(setup.teamA(),setup.teamB(),setup.mapPool(),
                new MatchFormat(1,1,1,12,20000)));
        var quiet=new MatchSession(inputs,210100); var observed=new MatchSession(inputs,210100);
        java.util.List<SpatialSnapshot> retained=null;
        String original=null;
        boolean sawReviewedCandidates=false;
        while(!observed.engine().isFinished()) {
            observed.advance(1,true);
            if(observed.hasRound() && observed.pending().isEmpty()) {
                var snapshots=observed.engine().spatialSnapshots();
                assertEquals(snapshots,observed.engine().spatialSnapshots());
                assertEquals(10,snapshots.size());
                assertThrows(UnsupportedOperationException.class,()->snapshots.clear());
                for(var snapshot:snapshots) {
                    assertTrue(snapshot.route().size()<=SpatialSnapshot.MAX_ROUTE_CELLS);
                    assertTrue(snapshot.candidates().size()<=SpatialSnapshot.MAX_CANDIDATES);
                    assertTrue(SpatialDiagnostics.text(snapshot).contains("player="+snapshot.player().value()));
                    assertThrows(UnsupportedOperationException.class,()->snapshot.route().clear());
                    if(!snapshot.candidates().isEmpty() && snapshot.review().isPresent()) {
                        sawReviewedCandidates=true;
                        assertTrue(snapshot.review().get().routeQueries()<=4);
                        assertThrows(UnsupportedOperationException.class,()->snapshot.candidates().clear());
                    }
                }
                if(retained==null && snapshots.stream().anyMatch(s->!s.route().isEmpty())) {
                    retained=snapshots; original=retained.toString();
                }
            }
        }
        while(!quiet.engine().isFinished()) quiet.advance(2000,true);
        assertNotNull(retained); assertEquals(original,retained.toString());
        assertTrue(sawReviewedCandidates,"§2.1-C: the equivalence must cover populated candidate/review diagnostics");
        assertEquals(quiet.engine().state().eventStream().contentHash(),observed.engine().state().eventStream().contentHash());
        assertEquals(quiet.saveReplay(),observed.saveReplay());
        assertEquals(quiet.engine().state().rng().nextDouble(),observed.engine().state().rng().nextDouble());
    }
}
