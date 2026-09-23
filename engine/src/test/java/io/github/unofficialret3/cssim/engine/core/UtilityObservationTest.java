package io.github.unofficialret3.cssim.engine.core;
import io.github.unofficialret3.cssim.engine.map.*;
import io.github.unofficialret3.cssim.engine.combat.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Mutates unobserved utility targets without changing the permitted observation. */
class UtilityObservationTest {
    private record Fixture(RoundSimulator simulator, Engine engine) { }
    private Fixture fixture(boolean wall, boolean watch) {
        String cells=wall ? "....#..................................." : ".".repeat(40);
        var map=GridMapLoader.load("""
                {"mapId":"utility-test","cellSize":32,"width":40,"height":1,
                "legend":{".":{"walkable":true,"blocksSight":false},"#":{"walkable":false,"blocksSight":true}},
                "cells":["%s"],"zoneLegend":{"m":"MID"},"zones":["%s"]}
                """.formatted(cells,"m".repeat(40)));
        var t=new Player(new PlayerId(1),Side.T,new Mover(map,map.cellCenter(new GridPosition(1,0)),0),Attributes.AVERAGE);
        var ct=new Player(new PlayerId(6),Side.CT,new Mover(map,map.cellCenter(new GridPosition(39,0)),0),Attributes.AVERAGE);
        var round=new RoundState(new RoundRules(1150,32,100,400,List.of(new ZoneId("MID"))),map,List.of(t,ct),t.id());
        var e=new Engine(new MatchSetup(map.mapId()),42);
        var driver=new RoundDriver() {
            @Override public void advanceOneTick(RoundState state) { }
            @Override public double facingDegrees(PlayerId id) { return id.equals(ct.id()) ? (watch?180:0) : 180; }
        };
        var weapon=new WeaponDefinition("test","test",WeaponCategory.RIFLE,List.of(Side.T,Side.CT),0,1,0.7,0.97,4,600);
        return new Fixture(new RoundSimulator(e,round,map,List.of(new StaticSightBlocker(map)),weapon,driver),e);
    }
    @Test void directVisibleSpendingDoesNotRevealTheHiddenLandingTarget() {
        var left=fixture(false,true);var right=fixture(false,true);
        left.simulator.throwFlash(new PlayerId(1),new GridPosition(10,0));
        right.simulator.throwFlash(new PlayerId(1),new GridPosition(20,0));
        var a=left.simulator.beliefStateOf(new PlayerId(6)).utilityBeliefs();
        assertEquals(1,a.size());assertEquals(a,right.simulator.beliefStateOf(new PlayerId(6)).utilityBeliefs());
        var hidden=fixture(true,true);hidden.simulator.throwFlash(new PlayerId(1),new GridPosition(10,0));
        assertTrue(hidden.simulator.beliefStateOf(new PlayerId(6)).utilityBeliefs().isEmpty());
        assertTrue(hidden.simulator.friendlyUtility(Side.CT).isEmpty());
    }
    @Test void flashDetonationIsRecordedEvenWhenNobodyIsBlinded() {
        var f=fixture(false,false);f.simulator.throwFlash(new PlayerId(1),new GridPosition(15,0));
        for(int i=0;i<30;i++)f.simulator.advanceOneTick();
        assertTrue(f.simulator.friendlyUtility(Side.T).getFirst().effectTick()>=0);
        assertFalse(f.engine.state().eventStream().events().stream().anyMatch(PlayerBlinded.class::isInstance));
    }
}
