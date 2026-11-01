package io.github.unofficialret3.cssim.manager.persistence;
import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.data.*;
import io.github.unofficialret3.cssim.engine.igl.IglProfile;
import io.github.unofficialret3.cssim.manager.data.PrototypeRulesJson;
import io.github.unofficialret3.cssim.manager.world.*;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
class WorldCodecTest {
    static String text(WorldState w) { return JsonWriter.write(WorldCodec.encode(w)); }
    static WorldState back(String json) { return WorldCodec.decode(JsonParser.parse(json)); }
    @Test void generatedWorldsRoundTripExactlyAndReEncodeByteIdentically() throws Exception {
        for(long seed:new long[]{7,42,99}) {
            var w=WorldGenerator.generate(seed,PrototypeRulesJson.bundled());var json=text(w);var again=back(json);
            assertEquals(w,again);assertEquals(json,text(again));
        }
    }
    @Test void benchAndStaleSlotsSurvive() throws Exception {
        var w=WorldGenerator.generate(42,PrototypeRulesJson.bundled());var club=w.clubs().getFirst().id();
        var withBench=RosterService.register(w,club,new CareerPlayerId("free-agent-01"));
        var stale=RosterService.unregisterForRepair(withBench,club,withBench.club(club).activeRoster().getFirst());
        assertEquals(stale,back(text(stale)));
    }
    @Test void everyDoubleIsBitExactIncludingNegativeZeroAndTinyValues() {
        var p=new CareerPlayer(new CareerPlayerId("p"),"P",20,new Attributes(0.1,1e-300,99.99999999999999,-0.0+0,50.000000000000014,60,70,80,90,100),new Disposition(-0.0,0.30000000000000004,-1),new Personality(33.3,0,100),IglProfile.NEUTRAL);
        var decoded=WorldCodec.decodePlayer(JsonParser.parse(JsonWriter.write(WorldCodec.encodePlayer(p))));
        assertEquals(p,decoded);assertEquals(Double.doubleToRawLongBits(-0.0),Double.doubleToRawLongBits(decoded.disposition().aggression()));
    }
    @Test void strictShapeIsEnforced() throws Exception {
        var world=WorldGenerator.generate(42,PrototypeRulesJson.bundled());var json=text(world);var club="\"name\":\""+world.clubs().getFirst().name()+"\"";
        assertThrows(IllegalArgumentException.class,()->back(json.replaceFirst("\\{","{\"extra\":1,")));
        assertThrows(IllegalArgumentException.class,()->back(json.replace(club,club.replace("name","nome"))));
        assertThrows(IllegalArgumentException.class,()->back(json.replaceFirst("\"age\":(\\d+)","\"age\":\"$1\"")));
        assertThrows(IllegalArgumentException.class,()->back(json.replace("\"id\":\"player-002\"","\"id\":\"player-001\"")),"duplicate identity");
        assertThrows(IllegalArgumentException.class,()->back(json.replaceFirst("\"age\":(\\d+)","\"age\":$1.5")));
    }
}
