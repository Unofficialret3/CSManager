package io.github.unofficialret3.cssim.viewer;

import io.github.unofficialret3.cssim.engine.core.FullMatchSetup;
import io.github.unofficialret3.cssim.batch.MatchInputs;
import io.github.unofficialret3.cssim.batch.MatchSession;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Proves the viewer's debug-only spatial-diagnostics overlay (roadmap 2.1 §A) is honest
 * and read-only, mirroring {@code SpatialDiagnosticsTest}'s RNG/hash/replay-equivalence
 * proof at the viewer level: reading {@link MatchApp#spatialOverlayText} every tick a
 * round is active must leave gameplay byte-identical to a session that never reads it.
 */
class MatchAppSpatialOverlayTest {
    /** {@link MatchApp#spatialOverlayText} must render without throwing both before a
     * round starts (honest placeholder) and while one is active, including legitimately
     * empty candidate lists (before a player's first spatial review, or for players with
     * no zone action) and, since roadmap §2.1-C, real scored candidates with their cached
     * review summary — never fabricated, never hidden. */
    @Test void rendersHonestlyBeforeAndDuringARoundWithoutThrowing() throws Exception {
        var inputs = MatchInputs.load(MatchInputs.DIAGNOSTIC_POOL, 1);
        var session = new MatchSession(inputs, 210200);
        assertEquals("(no active round)", MatchApp.spatialOverlayText(session));

        boolean sawActiveRound = false;
        boolean sawEmptyCandidates = false;
        boolean sawScoredCandidates = false;
        for (int i = 0; i < 5000 && !session.engine().isFinished(); i++) {
            session.advance(1, true);
            if (session.hasRound() && session.pending().isEmpty()) {
                sawActiveRound = true;
                String text = MatchApp.spatialOverlayText(session);
                assertNotNull(text);
                assertFalse(text.isBlank());
                assertTrue(text.contains("tick="));
                assertTrue(text.contains("candidates="));
                if (text.contains("candidates=0")) sawEmptyCandidates = true;
                if (text.contains(" review=[") && text.contains(" best=")) sawScoredCandidates = true;
            } else {
                assertEquals("(no active round)", MatchApp.spatialOverlayText(session));
            }
        }
        assertTrue(sawActiveRound, "expected at least one active-round tick in this run");
        assertTrue(sawEmptyCandidates, "players without a spatial review render candidates=0 honestly");
        assertTrue(sawScoredCandidates, "reviewed players render their cached review and best candidate");
    }

    /** Reading the overlay every tick a round is active — the read path a toggled-on
     * viewer panel exercises — must leave the event stream, saved replay and next RNG
     * draw byte-identical to a twin session that never reads it. Same property
     * {@code SpatialDiagnosticsTest} proves for the batch text path. */
    @Test void togglingTheOverlayOnDoesNotChangeReplayOrRng() throws Exception {
        var inputs = MatchInputs.load(MatchInputs.DIAGNOSTIC_POOL, 1);
        var setup = inputs.setup();
        inputs = inputs.withSetup(new FullMatchSetup(setup.teamA(), setup.teamB(), setup.mapPool(),
                new io.github.unofficialret3.cssim.engine.core.MatchFormat(1, 1, 1, 12, 20000)));

        var quiet = new MatchSession(inputs, 210201);
        var observed = new MatchSession(inputs, 210201);

        while (!observed.engine().isFinished()) {
            observed.advance(1, true);
            if (observed.hasRound() && observed.pending().isEmpty()) {
                MatchApp.spatialOverlayText(observed);
            }
        }
        while (!quiet.engine().isFinished()) quiet.advance(2000, true);

        assertEquals(quiet.engine().state().eventStream().contentHash(),
                observed.engine().state().eventStream().contentHash());
        assertEquals(quiet.saveReplay(), observed.saveReplay());
        assertEquals(quiet.engine().state().rng().nextDouble(), observed.engine().state().rng().nextDouble());
    }
}
