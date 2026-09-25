package io.github.unofficialret3.cssim.batch;

import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.map.*;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class MatchInputsTest {
    @Test void bundledPoolIsExplicitlyDiagnosticAndContainsWorkingTactics() throws Exception {
        var inputs=MatchInputs.load(MatchInputs.DIAGNOSTIC_POOL,3);assertTrue(inputs.diagnostic());assertEquals(7,inputs.setup().mapPool().size());
        assertEquals(2,inputs.setup().mapPool().stream().map(r->MapReadiness.geometryHash(r.map())).distinct().count());
        for(var round:inputs.setup().mapPool()) {
            var report=MapReadiness.inspect(round);assertEquals(true,report.get("reachable"));
            for(Side side:Side.values())assertTrue(round.tactics().plans().stream().anyMatch(p->p.side()==side));
        }
    }
    @Test void loaderRejectsDisconnectedRequiredSites() throws Exception {
        var original=MatchInputs.load(MatchInputs.DIAGNOSTIC_POOL,1).setup().mapPool().get(0);
        var map=GridMapLoader.load("""
            {"mapId":"disconnected","cellSize":32,"width":13,"height":1,
             "legend":{".":{"walkable":true,"blocksSight":false},"#":{"walkable":false,"blocksSight":true}},
             "cells":["..........#.."],"zoneLegend":{"T":"T_SPAWN","C":"CT_SPAWN","A":"A_SITE","B":"B_SITE","#":null},
             "zones":["TTTTTCCCCC#AB"]}
            """);
        var players=new ArrayList<RoundSetup.PlayerSetup>();
        for(int i=0;i<10;i++)players.add(new RoundSetup.PlayerSetup(new PlayerId(i+1),i<5?Side.T:Side.CT,map.cellCenter(new GridPosition(i,0)),Attributes.AVERAGE,Disposition.NEUTRAL));
        var round=new RoundSetup(map,original.weapon(),players,Map.of(),original.aiWeights());
        assertThrows(IllegalArgumentException.class,()->MapReadiness.inspect(round));
    }
}
