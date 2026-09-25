package io.github.unofficialret3.cssim.batch;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Path;
import java.nio.file.Files;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.util.List;
import java.util.Locale;
import static org.junit.jupiter.api.Assertions.*;

/** Input/CSV contract checks; actual CLI smoke runs are limited to two rounds. */
class InputsAndCliTest {
    /** Invalid rosters fail before starting any worker. */
    @Test void rejectsMissingOrMalformedRosterSkills() throws Exception {
        String json;
        try (var input = Inputs.class.getResourceAsStream("/rosters/team_a.json")) { json = new String(input.readAllBytes(),java.nio.charset.StandardCharsets.UTF_8); }
        String valid = json;
        assertEquals(5,Inputs.parseRoster(valid).players().size());
        assertEquals(0.01,Inputs.parseRoster(valid.replace("\"aim\": 50","\"aim\": 0.01")).players().getFirst().attributes().aim());
        assertThrows(IllegalArgumentException.class,()->Inputs.parseRoster(valid.replace("\"aim\": 50","\"aim\": 101")));
        assertThrows(IllegalArgumentException.class,()->Inputs.parseRoster(valid.replace("\"aim\"","\"typo\"")));
    }

    @Test
    void parseRosterDefaultsLeadershipToFiftyWhenAbsent() {
        String json = """
                {"schemaVersion":1,"name":"Test","players":[
                {"name":"p1","attributes":{"aim":50,"rifling":50,"awping":50,"reaction":50,"gameSense":50,"consistency":50,"communication":50}},
                {"name":"p2","attributes":{"aim":50,"rifling":50,"awping":50,"reaction":50,"gameSense":50,"consistency":50,"communication":50}},
                {"name":"p3","attributes":{"aim":50,"rifling":50,"awping":50,"reaction":50,"gameSense":50,"consistency":50,"communication":50}},
                {"name":"p4","attributes":{"aim":50,"rifling":50,"awping":50,"reaction":50,"gameSense":50,"consistency":50,"communication":50}},
                {"name":"p5","attributes":{"aim":50,"rifling":50,"awping":50,"reaction":50,"gameSense":50,"consistency":50,"communication":50}}
                ]}""";

        Roster roster = Inputs.parseRoster(json);

        assertEquals(50, roster.players().get(0).attributes().leadership());
    }

    @Test
    void parseRosterReadsExplicitLeadership() {
        String json = """
                {"schemaVersion":1,"name":"Test","players":[
                {"name":"p1","attributes":{"aim":50,"rifling":50,"awping":50,"reaction":50,"gameSense":50,"consistency":50,"communication":50,"leadership":88}},
                {"name":"p2","attributes":{"aim":50,"rifling":50,"awping":50,"reaction":50,"gameSense":50,"consistency":50,"communication":50}},
                {"name":"p3","attributes":{"aim":50,"rifling":50,"awping":50,"reaction":50,"gameSense":50,"consistency":50,"communication":50}},
                {"name":"p4","attributes":{"aim":50,"rifling":50,"awping":50,"reaction":50,"gameSense":50,"consistency":50,"communication":50}},
                {"name":"p5","attributes":{"aim":50,"rifling":50,"awping":50,"reaction":50,"gameSense":50,"consistency":50,"communication":50}}
                ]}""";

        Roster roster = Inputs.parseRoster(json);

        assertEquals(88, roster.players().get(0).attributes().leadership());
    }

    @Test
    void parseRosterReadsIglNameAndProfile() {
        String json = """
                {"schemaVersion":1,"name":"Test","iglName":"p1","players":[
                {"name":"p1","attributes":{"aim":50,"rifling":50,"awping":50,"reaction":50,"gameSense":50,"consistency":50,"communication":50},
                 "iglProfile":{"tagPreferenceOrder":["RUSH","MID_CONTROL"],"riskTolerance":0.5,"adaptability":0.25}},
                {"name":"p2","attributes":{"aim":50,"rifling":50,"awping":50,"reaction":50,"gameSense":50,"consistency":50,"communication":50}},
                {"name":"p3","attributes":{"aim":50,"rifling":50,"awping":50,"reaction":50,"gameSense":50,"consistency":50,"communication":50}},
                {"name":"p4","attributes":{"aim":50,"rifling":50,"awping":50,"reaction":50,"gameSense":50,"consistency":50,"communication":50}},
                {"name":"p5","attributes":{"aim":50,"rifling":50,"awping":50,"reaction":50,"gameSense":50,"consistency":50,"communication":50}}
                ]}""";

        Roster roster = Inputs.parseRoster(json);

        assertEquals("p1", roster.iglName());
        var profile = roster.players().get(0).iglProfile();
        assertEquals(java.util.List.of(io.github.unofficialret3.cssim.engine.tactics.TacticArchetype.RUSH,
                io.github.unofficialret3.cssim.engine.tactics.TacticArchetype.MID_CONTROL), profile.tagPreferenceOrder());
        assertEquals(0.5, profile.riskTolerance());
        assertEquals(0.25, profile.adaptability());
        assertEquals(io.github.unofficialret3.cssim.engine.igl.IglProfile.NEUTRAL, roster.players().get(1).iglProfile());
    }

    @Test
    void parseRosterDefaultsIglNameAndProfileWhenAbsent() {
        String json = """
                {"schemaVersion":1,"name":"Test","players":[
                {"name":"p1","attributes":{"aim":50,"rifling":50,"awping":50,"reaction":50,"gameSense":50,"consistency":50,"communication":50}},
                {"name":"p2","attributes":{"aim":50,"rifling":50,"awping":50,"reaction":50,"gameSense":50,"consistency":50,"communication":50}},
                {"name":"p3","attributes":{"aim":50,"rifling":50,"awping":50,"reaction":50,"gameSense":50,"consistency":50,"communication":50}},
                {"name":"p4","attributes":{"aim":50,"rifling":50,"awping":50,"reaction":50,"gameSense":50,"consistency":50,"communication":50}},
                {"name":"p5","attributes":{"aim":50,"rifling":50,"awping":50,"reaction":50,"gameSense":50,"consistency":50,"communication":50}}
                ]}""";

        Roster roster = Inputs.parseRoster(json);

        assertEquals("", roster.iglName());
        assertEquals(io.github.unofficialret3.cssim.engine.igl.IglProfile.NEUTRAL, roster.players().get(0).iglProfile());
    }

    @Test
    void rejectsUnknownIglName() {
        var members = List.of(
                new Roster.Member("p1", io.github.unofficialret3.cssim.engine.core.Attributes.AVERAGE),
                new Roster.Member("p2", io.github.unofficialret3.cssim.engine.core.Attributes.AVERAGE),
                new Roster.Member("p3", io.github.unofficialret3.cssim.engine.core.Attributes.AVERAGE),
                new Roster.Member("p4", io.github.unofficialret3.cssim.engine.core.Attributes.AVERAGE),
                new Roster.Member("p5", io.github.unofficialret3.cssim.engine.core.Attributes.AVERAGE));
        assertThrows(IllegalArgumentException.class, () -> new Roster("Team", members, "nonexistent"));
    }

    /** Real CLI and CSV output must work under a non-English locale and preserve escaped names. */
    @Test void writesAllReportsAndHandlesCliErrors(@TempDir Path directory) throws Exception {
        var bytes = new ByteArrayOutputStream(); var output = new PrintStream(bytes);
        Locale previous = Locale.getDefault();
        try {
            Locale.setDefault(Locale.GERMANY);
            Path path = directory.resolve("result.csv");
            assertEquals(0,Main.execute(new String[]{"--n","2","--serial","--out",path.toString()},output,output));
            assertEquals(3,Files.readAllLines(path).size());
            assertEquals(3,Files.readAllLines(directory.resolve("result-summary.csv")).size());
            assertEquals(11,Files.readAllLines(directory.resolve("result-players.csv")).size());
            assertEquals(2,Main.execute(new String[]{"--n","0"},output,output));
            assertEquals(2,Main.execute(new String[]{"--unknown"},output,output));
            assertEquals(2,Main.execute(new String[]{"--n","1","--n","1"},output,output));
            assertEquals(0,Main.execute(new String[]{"--help"},output,output));
            var baseline = BatchRunnerTest.scenario();
            var named = new Scenario(new Roster("Team, \"quoted\"",baseline.a().players()),baseline.b(),baseline.map(),baseline.weapons(),baseline.weaponId(),baseline.aSide());
            var events = new io.github.unofficialret3.cssim.engine.core.EventStream();
            events.add(new io.github.unofficialret3.cssim.engine.core.RoundEnded(1,new io.github.unofficialret3.cssim.engine.core.RoundOutcome(
                    io.github.unofficialret3.cssim.engine.core.Side.CT,io.github.unofficialret3.cssim.engine.core.RoundEndReason.TIME_EXPIRED)));
            var report = Statistics.summarize(List.of(Statistics.analyze(0,42,named,events)));
            String csv = CsvReports.roundsCsv(named,report);
            assertTrue(csv.contains("\"Team, \"\"quoted\"\"\""));
            assertTrue(csv.contains("0.10000000"));
        } finally { Locale.setDefault(previous); }
    }
    @Test void composureRosterSchemaIsExplicitAndLegacyDefaultsToNeutral() throws Exception {
        String old = java.nio.file.Files.readString(java.nio.file.Path.of(System.getProperty("cssim.dataDir"),"rosters/team_a.json"));
        assertEquals(50, Inputs.parseRoster(old).players().get(0).attributes().composure());
        String current = old.replaceFirst("\"schemaVersion\"\\s*:\\s*1", "\"schemaVersion\":2")
                .replace("\"attributes\": {", "\"attributes\": {\"composure\":72.5,");
        assertEquals(72.5, Inputs.parseRoster(current).players().get(0).attributes().composure());
        assertThrows(IllegalArgumentException.class, () -> Inputs.parseRoster(current.replace("72.5","101")));
        assertThrows(IllegalArgumentException.class, () -> Inputs.parseRoster(current.replace("\"composure\":72.5,","")));
        assertThrows(IllegalArgumentException.class, () -> Inputs.parseRoster(current.replace("\"schemaVersion\":2","\"schemaVersion\":1")));
    }

}
