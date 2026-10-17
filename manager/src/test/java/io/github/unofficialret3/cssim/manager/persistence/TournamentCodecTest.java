package io.github.unofficialret3.cssim.manager.persistence;
import io.github.unofficialret3.cssim.engine.data.*;
import io.github.unofficialret3.cssim.manager.tournament.*;
import io.github.unofficialret3.cssim.manager.tournament.TournamentState.Kind;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
class TournamentCodecTest {
    static Object roundTrip(TournamentState t) { return JsonParser.parse(JsonWriter.write(TournamentCodec.encode(t))); }
    @Test void everyLargeWorldFormatRoundTripsAtEveryPointOfItsProgress() {
        for(var k:List.of(Kind.STANDARD,Kind.BIG16,Kind.BIG24,Kind.MAJOR)) {
            var t=TournamentFormatTest.open(k,k.teams());var rng=new Random(4);int step=0;
            while(true) {
                assertEquals(t,TournamentCodec.decode(roundTrip(t)),k+" after "+step+" series");
                if(t.isFinished())break;
                var f=t.nextFixture().orElseThrow();t=t.recordWinner(f.id(),rng.nextBoolean()?f.clubA().get():f.clubB().get());step++;
            }
        }
    }
    @Test void aForgedWinnerOrParticipantIsRejectedBecauseTheReplayDisagrees() {
        var t=TournamentFormatTest.open(Kind.STANDARD,12);var f=t.nextFixture().orElseThrow();t=t.recordWinner(f.id(),f.clubA().get());
        String json=JsonWriter.write(TournamentCodec.encode(t));
        var swapped=json.replace("\"clubA\":\"club-01\",\"clubB\":\"club-08\"","\"clubA\":\"club-02\",\"clubB\":\"club-08\"");
        assertNotEquals(json,swapped);assertThrows(IllegalArgumentException.class,()->TournamentCodec.decode(JsonParser.parse(swapped)));
    }
    @Test void theLegacyBracketKeepsItsOriginalShape() {
        var legacy=TournamentPlanner.regular(1,1,io.github.unofficialret3.cssim.manager.world.WorldGenerator.generate(1,legacyRules()),1);
        var json=TournamentCodec.encode(legacy);assertFalse(json.containsKey("kind"));assertEquals(legacy,TournamentCodec.decode(JsonParser.parse(JsonWriter.write(json))));
    }
    static io.github.unofficialret3.cssim.manager.data.PrototypeRules legacyRules() { try { return io.github.unofficialret3.cssim.manager.data.PrototypeRulesJson.bundled(); } catch(Exception e) { throw new AssertionError(e); } }
}
