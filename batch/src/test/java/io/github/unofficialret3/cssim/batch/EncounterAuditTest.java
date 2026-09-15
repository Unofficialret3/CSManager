package io.github.unofficialret3.cssim.batch;

import io.github.unofficialret3.cssim.engine.core.Side;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

/** The diagnostic observer must preserve production outcomes, events and random consumption. */
class EncounterAuditTest {
    /** Compare both side orientations and weapons, including all original event hashes. */
    @Test void observationsAreDeterministicAndDoNotChangeTheSimulation(@TempDir Path root) throws Exception {
        var base = BatchRunnerTest.scenario();
        for (Side side : Side.values()) {
            var scenario = new Scenario(base.a(),base.b(),base.map(),base.weapons(),side == Side.T ? "ak_47" : "awp",side);
            var plain = BatchRunner.run(scenario,8,42,true);
            var observed = EncounterAudit.run(scenario,8,42,root.resolve(side.name()));
            assertEquals(plain,observed);
            var repeat = root.resolve(side.name()+"-repeat");
            assertEquals(plain,EncounterAudit.run(scenario,8,42,repeat));
            for (String file : new String[]{"encounters.csv","deaths.csv","combat.csv","actions.csv"})
                assertArrayEquals(Files.readAllBytes(root.resolve(side.name()).resolve(file)),Files.readAllBytes(repeat.resolve(file)));
            assertEquals(9,Files.readAllLines(repeat.resolve("encounters.csv")).size());
            assertTrue(Files.readAllLines(repeat.resolve("combat.csv")).stream().anyMatch(s -> s.contains("ACQUIRED")));
        }
    }

    /** Audit never truncates an existing directory, including on invalid numeric inputs. */
    @Test void rejectsExistingOutputAndInvalidSeedsBeforeWriting(@TempDir Path root) throws Exception {
        var scenario = BatchRunnerTest.scenario();
        Path output = root.resolve("new");
        assertThrows(IllegalArgumentException.class,()->EncounterAudit.run(scenario,0,42,output));
        assertThrows(IllegalArgumentException.class,()->EncounterAudit.run(scenario,2,Long.MAX_VALUE,output));
        assertFalse(Files.exists(output));
        Files.createDirectory(output);
        Files.writeString(output.resolve("keep.txt"),"keep");
        assertThrows(IOException.class,()->EncounterAudit.run(scenario,2,42,output));
        assertEquals("keep",Files.readString(output.resolve("keep.txt")));
    }
}
