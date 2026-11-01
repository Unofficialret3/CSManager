package io.github.unofficialret3.cssim.manager.career;
import io.github.unofficialret3.cssim.engine.data.*;
import io.github.unofficialret3.cssim.manager.management.ManagementState;
import io.github.unofficialret3.cssim.manager.persistence.*;
import io.github.unofficialret3.cssim.manager.world.ClubId;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

public class VetoPreferencesTest {
    static final ClubId ME=new ClubId("club-25");
    @Test void preferencesAreSavedValidatedJournaledAndRoundTrip() throws Exception {
        var c=LargeWorldCareerTest.start(Optional.of(ME));var maps=c.season().mapIds();
        var set=CareerCoordinator.apply(c,new CareerCommand.SetVetoPreferences("v1",c.revision(),List.of(maps.get(2),maps.get(0)),List.of(maps.get(4))));
        assertEquals(List.of(maps.get(2),maps.get(0)),set.management().veto().bans());assertEquals(List.of(maps.get(4)),set.management().veto().picks());
        assertSame(set,CareerCoordinator.apply(set,new CareerCommand.SetVetoPreferences("v1",c.revision(),List.of(maps.get(2),maps.get(0)),List.of(maps.get(4)))),"repeating the same command changes nothing");
        assertThrows(IllegalArgumentException.class,()->CareerCoordinator.apply(set,new CareerCommand.SetVetoPreferences("v2",set.revision(),List.of("nope"),List.of())));
        assertThrows(IllegalArgumentException.class,()->CareerCoordinator.apply(set,new CareerCommand.SetVetoPreferences("v3",set.revision(),List.of(maps.get(1)),List.of(maps.get(1)))),"a map cannot be banned and picked");
        var back=ManagementCodec.decode(JsonParser.parse(JsonWriter.write(ManagementCodec.encode(set.management()))));assertEquals(set.management(),back);
        var cleared=CareerCoordinator.apply(set,new CareerCommand.SetVetoPreferences("v4",set.revision(),List.of(),List.of()));assertNull(cleared.management().veto(),"empty preferences mean the engine's recommendation");
        assertTrue(ManagementState.initial().isInitial());
    }
}
