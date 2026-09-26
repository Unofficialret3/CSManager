package io.github.unofficialret3.cssim.engine.tactics;

import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class BombPlantedInZoneTest {

    private static RestrictedRoundView viewWithPlantedSite(Optional<ZoneId> plantedSite) {
        return new RestrictedRoundView(Side.CT, 100, 50.0, BombStateSummary.PLANTED,
                List.of(), List.of(), List.of(), List.of(), 100, plantedSite);
    }

    @Test
    void trueWhenPlantedInTheCheckedZone() {
        var predicate = new BombPlantedInZone(new ZoneId("A_SITE"));
        var view = viewWithPlantedSite(Optional.of(new ZoneId("A_SITE")));
        assertEquals(TriState.TRUE, predicate.evaluate(view, null));
    }

    @Test
    void falseWhenPlantedElsewhere() {
        var predicate = new BombPlantedInZone(new ZoneId("A_SITE"));
        var view = viewWithPlantedSite(Optional.of(new ZoneId("B_SITE")));
        assertEquals(TriState.FALSE, predicate.evaluate(view, null));
    }

    @Test
    void falseWhenNotPlantedAtAll() {
        var predicate = new BombPlantedInZone(new ZoneId("A_SITE"));
        var view = viewWithPlantedSite(Optional.empty());
        assertEquals(TriState.FALSE, predicate.evaluate(view, null));
    }

    @Test
    void restrictedRoundViewDefaultsPlantedSiteToEmptyForBackwardCompatibility() {
        var view = new RestrictedRoundView(Side.T, 0, 50.0, BombStateSummary.NOT_PLANTED, List.of(), List.of());
        assertEquals(Optional.empty(), view.plantedSite());
    }
}
