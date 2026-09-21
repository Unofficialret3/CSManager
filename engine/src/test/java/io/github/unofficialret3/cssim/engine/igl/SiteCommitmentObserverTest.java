package io.github.unofficialret3.cssim.engine.igl;

import io.github.unofficialret3.cssim.engine.core.BombPlanted;
import io.github.unofficialret3.cssim.engine.core.EventStream;
import io.github.unofficialret3.cssim.engine.core.PlayerId;
import io.github.unofficialret3.cssim.engine.core.Tick;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class SiteCommitmentObserverTest {

    private static final ZoneId A_SITE = new ZoneId("A_SITE");
    private static final ZoneId B_SITE = new ZoneId("B_SITE");

    @Test
    void returnsThePlantedSiteWhenABombPlantedEventIsPresent() {
        var events = new EventStream();
        events.add(new Tick(0));
        events.add(new BombPlanted(50, new PlayerId(3), A_SITE));
        events.add(new Tick(51));

        assertEquals(Optional.of(A_SITE), SiteCommitmentObserver.deriveObservedSite(events));
    }

    @Test
    void returnsBSiteWhenThatIsWhatWasPlanted() {
        var events = new EventStream();
        events.add(new BombPlanted(80, new PlayerId(8), B_SITE));

        assertEquals(Optional.of(B_SITE), SiteCommitmentObserver.deriveObservedSite(events));
    }

    @Test
    void returnsEmptyWhenNoPlantOccurred() {
        var events = new EventStream();
        events.add(new Tick(0));
        events.add(new Tick(1));
        events.add(new Tick(2));

        assertEquals(Optional.empty(), SiteCommitmentObserver.deriveObservedSite(events));
    }

    @Test
    void returnsEmptyForACompletelyEmptyStream() {
        assertEquals(Optional.empty(), SiteCommitmentObserver.deriveObservedSite(new EventStream()));
    }

    @Test
    void rejectsNullEventStream() {
        assertThrows(NullPointerException.class, () -> SiteCommitmentObserver.deriveObservedSite(null));
    }
}
