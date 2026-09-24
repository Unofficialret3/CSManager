package io.github.unofficialret3.cssim.engine.core;

import io.github.unofficialret3.cssim.engine.combat.*;
import io.github.unofficialret3.cssim.engine.economy.*;
import io.github.unofficialret3.cssim.engine.map.*;
import org.junit.jupiter.api.Test;
import java.nio.file.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class PhysicalEquipmentTest {
    private static EconomyRules rules(boolean extraWeapons) throws Exception {
        Path data=Path.of(System.getProperty("cssim.dataDir"));var catalog=WeaponCatalogLoader.load(data.resolve("weapons.json"));
        if(extraWeapons) {
            var guns=new ArrayList<>(catalog.weapons());
            guns.add(new WeaponDefinition("slow_test","Slow",WeaponCategory.RIFLE,List.of(Side.T,Side.CT),1,.5,.5,1,1,300));
            guns.add(new WeaponDefinition("fast_test","Fast",WeaponCategory.RIFLE,List.of(Side.T,Side.CT),1,.5,.5,1,1,600));
            catalog=new WeaponCatalog("test-extended",guns);
        }
        return EconomyRules.load(data.resolve("match-rules/simulator-mr12-v2.json"),catalog);
    }
    private static GridMap map() {
        return GridMapLoader.load("""
                {"mapId":"equipment","cellSize":32,"width":4,"height":1,
                "legend":{".":{"walkable":true,"blocksSight":false}},"cells":["...."],
                "zoneLegend":{"A":"A_SITE"},"zones":["AAAA"]}
                """);
    }
    private static Player player(GridMap map,int id,Side side,int x) {
        return new Player(new PlayerId(id),side,new Mover(map,map.cellCenter(new GridPosition(x,0)),200),
                new Attributes(100,100,100,100,100,100,100));
    }
    private static RoundDriver stationary() {
        return new RoundDriver() {
            @Override public void advanceOneTick(RoundState round) { }
            @Override public double facingDegrees(PlayerId id) { return id.value()==0?0:180; }
        };
    }
    @Test void distinctOwnedWeaponsDriveActualDamageEventsAndFiringIntervals() throws Exception {
        var rules=rules(true);var map=map();var t=player(map,0,Side.T,0);var ct=player(map,1,Side.CT,3);
        t.equip(new Loadout("slow_test","glock_18",0,false,false,0,0),rules);
        ct.equip(new Loadout("fast_test","usp_s",100,true,false,0,0),rules);
        var engine=new Engine(new MatchSetup(map.mapId()),42);
        var round=new RoundState(new RoundRules(100,1,100,400,List.of(new ZoneId("A_SITE"))),map,List.of(t,ct),t.id());
        var simulator=new RoundSimulator(engine,round,map,List.of(new StaticSightBlocker(map)),rules.weapons().require("awp"),stationary());
        for(int i=0;i<30;i++) simulator.advanceOneTick();
        assertTrue(t.alive()&&ct.alive());assertTrue(ct.loadout().orElseThrow().armor()<100);
        var damages=engine.state().eventStream().events().stream().filter(Damage.class::isInstance).map(Damage.class::cast).toList();
        assertTrue(damages.size()>10);
        for(var hit:damages) {
            assertEquals(hit.attacker().equals(t.id())?"slow_test":"fast_test",hit.weapon().id());
            assertEquals(hit.attacker().equals(t.id())?.25:.5,hit.amount(),1e-10);
        }
        var shots=engine.state().eventStream().events().stream().filter(CombatActivity.class::isInstance).map(CombatActivity.class::cast)
                .filter(a->a.kind()==CombatActivity.Kind.FIRED).toList();
        double slow=spacing(shots,t.id()),fast=spacing(shots,ct.id());
        assertEquals(2,slow/fast,1e-10);assertTrue(slow>=200&&fast>=100);
    }
    private static double spacing(List<CombatActivity> shots,PlayerId id) {
        var own=shots.stream().filter(s->s.player().equals(id)).toList();assertTrue(own.size()>3);
        var a=own.get(1);var b=own.get(2);return (b.tickIndex()-a.tickIndex())*100+b.offsetMs()-a.offsetMs();
    }
    @Test void kitsChangeActualCompletionAndRetainTheRealDefuser() throws Exception {
        assertEquals(50,defuse(true));assertEquals(100,defuse(false));
    }
    private static int defuse(boolean kit) throws Exception {
        var rules=rules(false);var map=map();var t=player(map,0,Side.T,0);var ct=player(map,1,Side.CT,0);
        t.equip(new Loadout("","glock_18",0,false,false,0,0),rules);
        ct.equip(new Loadout("","usp_s",0,false,kit,0,0),rules);
        var engine=new Engine(new MatchSetup(map.mapId()),42);
        var round=new RoundState(new RoundRules(1000,1,100,400,List.of(new ZoneId("A_SITE"))),map,List.of(t,ct),t.id());
        var simulator=new RoundSimulator(engine,round,map,List.of(cell->true),rules.weapons().require("awp"),stationary());
        round.startPlant(t.id());simulator.advanceOneTick();assertInstanceOf(Planted.class,round.bomb().state());
        // Isolate the defuse timer from combat; a planted bomb survives the planter.
        round.reportDeath(t.id());
        round.startDefuse(ct.id());int expected=kit?50:100;
        assertEquals(expected,((Defusing)round.bomb().state()).defuseTicksRemaining());
        for(int i=0;i<expected-1;i++) simulator.advanceOneTick();assertFalse(round.isOver());
        simulator.advanceOneTick();assertEquals(new RoundOutcome(Side.CT,RoundEndReason.BOMB_DEFUSED),round.outcome());
        assertEquals(Optional.of(ct.id()),simulator.completedDefuser());return engine.state().tickIndex()-1;
    }
}
