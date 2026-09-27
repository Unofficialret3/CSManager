package io.github.unofficialret3.cssim.batch;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Fixed fixture identity protects baseline comparisons from implicit veto changes. */
class SpatialAcceptanceTest {
    @Test void eachBo1SelectsItsNamedActiveMap() throws Exception {
        var inputs = MatchInputs.load("", 1);
        for (int index = 0; index < 7; index++) {
            var session = SpatialAcceptance.fixture(inputs, index, 210100L + index);
            session.advance(0, true);
            assertEquals(java.util.List.of(inputs.setup().mapPool().get(index).map().mapId()),
                    session.engine().seriesMapOrder());
        }
    }
}
