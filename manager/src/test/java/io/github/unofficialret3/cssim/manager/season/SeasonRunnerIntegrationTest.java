package io.github.unofficialret3.cssim.manager.season;
import io.github.unofficialret3.cssim.manager.data.*;
import io.github.unofficialret3.cssim.batch.*;
import io.github.unofficialret3.cssim.engine.core.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import static org.junit.jupiter.api.Assertions.*;
class SeasonRunnerIntegrationTest {
    private static MatchInputs shortInputs() throws Exception {
        var i=MatchInputs.load("diagnostic",3);var s=i.setup();
        return i.withSetup(new FullMatchSetup(s.teamA(),s.teamB(),s.mapPool(),new MatchFormat(3,1,1,120,500_000)));
    }
    @Test void twoIndependentMonthsProduceIdenticalCanonicalArtifacts(@TempDir Path temp) throws Exception {
        var rules=PrototypeRulesJson.bundled();var a=SeasonRunner.run(33,rules,shortInputs());var b=SeasonRunner.run(33,rules,shortInputs());
        assertEquals(28,a.state().results().size());assertEquals(SeasonPhase.SEASON_FINISHED,a.state().phase());
        assertEquals(a.canonicalJson(),b.canonicalJson());
        var json=(java.util.Map<?,?>)io.github.unofficialret3.cssim.engine.data.JsonParser.parse(a.canonicalJson());
        var firstResult=(java.util.Map<?,?>)((java.util.List<?>)json.get("series")).getFirst();
        var firstPlayers=(java.util.List<?>)firstResult.get("players");
        var firstCareer=(String)((java.util.Map<?,?>)firstPlayers.getFirst()).get("careerId");
        var expectedA=a.state().world().clubs().stream().filter(c->c.activeRoster().stream().anyMatch(id->id.value().equals(firstCareer))).findFirst().orElseThrow().id().value();
        assertEquals(expectedA,firstResult.get("teamAClub"));assertNotNull(firstResult.get("teamBClub"));assertEquals(28,a.state().ranking().history().size());
        var first=temp.resolve("first");var second=temp.resolve("second");a.write(first);b.write(second);
        assertEquals(Files.readString(first.resolve("summary.json")),Files.readString(second.resolve("summary.json")));
        assertTrue(Files.exists(first.resolve("series/season-1-week-1-qf-1/replay.json")));
        assertThrows(java.io.IOException.class,()->a.write(first));
    }
    @Test void anAbortedSeriesNeverCreatesOfficialWinnerOrRanking() throws Exception {
        var i=shortInputs();var s=i.setup();var abort=i.withSetup(new FullMatchSetup(s.teamA(),s.teamB(),s.mapPool(),new MatchFormat(3,1,1,120,1)));
        assertThrows(IllegalStateException.class,()->SeasonRunner.run(33,PrototypeRulesJson.bundled(),abort));
    }
}
