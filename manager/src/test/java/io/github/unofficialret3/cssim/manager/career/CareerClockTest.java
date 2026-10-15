package io.github.unofficialret3.cssim.manager.career;
import io.github.unofficialret3.cssim.manager.data.PrototypeRulesJson;
import io.github.unofficialret3.cssim.manager.development.DevelopmentRulesJson;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
class CareerClockTest {
    @Test void absoluteWeekContinuesAcrossFourWeekSeasons() {
        assertEquals(new CareerClock(1,1,1),CareerClock.of(1,1));
        assertEquals(4,CareerClock.of(1,4).absoluteWeek());
        assertEquals(new CareerClock(2,1,5),CareerClock.ofAbsolute(5));
        assertEquals(CareerClock.of(3,2),CareerClock.ofAbsolute(10));
        assertEquals(CareerClock.of(2,1),CareerClock.of(1,4).nextSeason());
    }
    @Test void inconsistentClocksAreRejected() {
        assertThrows(IllegalArgumentException.class,()->new CareerClock(2,1,6));
        assertThrows(IllegalArgumentException.class,()->new CareerClock(0,1,1));
        assertThrows(IllegalArgumentException.class,()->new CareerClock(1,5,5));
        assertThrows(IllegalArgumentException.class,()->CareerClock.ofAbsolute(0));
    }
    @Test void aBirthdayHappensOnlyEveryFiftyTwoCareerWeeks() throws Exception {
        var rules=PrototypeRulesJson.bundled();var maps=List.of("Map1","Map2","Map3","Map4","Map5","Map6","Map7");
        var career=CareerState.initial(42,rules,Optional.empty(),DevelopmentRulesJson.bundled(),maps);
        var p=career.season().development().players().getFirst();
        assertEquals(p.startAge(),p.ageAt(52));assertEquals(p.startAge()+1,p.ageAt(53));
        assertEquals(CareerClock.of(1,1),career.clock());assertEquals(CareerPhase.IN_SEASON,career.phase());
    }
}
