package io.github.unofficialret3.cssim.engine.core;

import io.github.unofficialret3.cssim.engine.ai.*;
import io.github.unofficialret3.cssim.engine.combat.*;
import io.github.unofficialret3.cssim.engine.map.*;
import io.github.unofficialret3.cssim.engine.tactics.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Mechanism fixture: ordinary AI, near-harmless combat, and an isolated smoke scoring axis. */
class CoordinatedUtilityTest {
    private static Engine start(boolean poorRequest) { return start(poorRequest, false); }

    private static Engine start(boolean poorRequest, boolean productionWeights) {
        var map = GridMapLoader.load("""
                {"mapId":"coordination","cellSize":32,"width":14,"height":1,
                "legend":{".":{"walkable":true,"blocksSight":false},"#":{"walkable":false,"blocksSight":true}},
                "cells":["............#."],
                "zoneLegend":{"T":"T_SPAWN","M":"MID","A":"A_SITE","B":"B_SITE","#":null,"O":"OFF_MAP"},
                "zones":["TTTMMMAAABBB#O"]}
                """);
        var players = new ArrayList<RoundSetup.PlayerSetup>();
        for (int i=1;i<=10;i++) players.add(new RoundSetup.PlayerSetup(new PlayerId(i), i<=5?Side.T:Side.CT,
                map.cellCenter(new GridPosition(i<=5?1:i==6?6:13,0)), new Attributes(80,80,80,80,80,100,80,100,80),Disposition.NEUTRAL,i==6));
        var slots = new ArrayList<GameplanSlot>();
        for (int i=0;i<5;i++) slots.add(new GameplanSlot("",new ZoneId(i==0?"A_SITE":"OFF_MAP"),
                i==0?Optional.of(new UtilityObjective(UtilityKind.SMOKE,new ZoneId(poorRequest?"OFF_MAP":"A_SITE"))):Optional.empty()));
        var initial = new GameplanDefinition("wait","1",map.mapId(),Side.CT,"wait",Set.of(TacticArchetype.DEFAULT),slots);
        var cleared = slots.stream().map(s -> new GameplanSlot("",s.zoneObjective(),Optional.empty())).toList();
        var done = new GameplanDefinition("done","1",map.mapId(),Side.CT,"done",Set.of(TacticArchetype.DEFAULT),cleared);
        var plan = new GameplanPlan("smoke-cover","1",map.mapId(),Side.CT,"Smoke cover",List.of(
                new GameplanPhase("wait",initial,List.of(
                        new PhaseTransition("release",new UtilityEffectReady(0),TransitionKind.PRE_AGREED),
                        new PhaseTransition("fallback",new ElapsedRoundTicksAtLeast(100),TransitionKind.PRE_AGREED))),
                new GameplanPhase("release",done,List.of()),new GameplanPhase("fallback",done,List.of())),"wait");
        Map<String,Map<String,Double>> weights = new LinkedHashMap<>();
        for (String action:ConsiderationRegistry.actionNames()) {
            Map<String,Double> factors = new LinkedHashMap<>();
            for (var c:ConsiderationRegistry.considerationsFor(action)) factors.put(c.name(),action.equals("ThrowSmoke")&&c.name().equals("pressure")?1.0:0.0);
            weights.put(action,factors);
        }
        var weapon = new WeaponDefinition("test","Test",WeaponCategory.RIFLE,List.of(Side.T,Side.CT),0,0.01,1,1,1,600);
        var setup = new RoundSetup(map,weapon,players,Map.of(),productionWeights ? AiWeightsLoader.load(java.nio.file.Path.of(System.getProperty("cssim.dataDir"),"ai_weights.json")) : new AiWeights("smoke-mechanism",weights),Map.of(),
                new RoundTactics(List.of(plan),Map.of(),Optional.empty(),new RoleCatalog("none",Map.of())));
        var engine = new Engine(setup,42);engine.advanceToNextDecisionPoint();engine.submit(new Acknowledge());engine.advanceToNextDecisionPoint();
        engine.submit(Side.T,new Acknowledge());engine.submit(Side.CT,GameplanChoice.select("smoke-cover"));
        return engine;
    }
    @Test void actualAiThrowAndBloomReleaseTheProductionPhase() {
        var engine=start(false);
        for(int i=0;i<110&&!engine.isFinished();i++) engine.advanceOneTick();
        var events=engine.state().eventStream().events();
        assertTrue(events.stream().anyMatch(e -> e instanceof TacticEvent t && t.kind()==TacticEvent.Kind.UTILITY_EFFECT),events.toString());
        assertTrue(events.stream().anyMatch(e -> e instanceof TacticEvent t && t.kind()==TacticEvent.Kind.CALL_DELIVERED && t.detail().equals("release")),events.toString());
        assertFalse(events.stream().anyMatch(e -> e instanceof TacticEvent t && t.kind()==TacticEvent.Kind.CALL_DELIVERED && t.detail().equals("fallback")));
    }
    @Test void bundledScoringCanDeferAFeasibleCallAndStillReachTheDeadline() {
        var engine=start(false,true);
        for(int i=0;i<110&&!engine.isFinished();i++) engine.advanceOneTick();
        var events=engine.state().eventStream().events();
        assertTrue(events.stream().anyMatch(e -> e instanceof TacticEvent t && t.kind()==TacticEvent.Kind.UTILITY_DELAYED));
        assertTrue(events.stream().anyMatch(e -> e instanceof TacticEvent t
                && t.kind()==TacticEvent.Kind.CALL_DELIVERED && t.detail().equals("fallback")));
        assertFalse(events.stream().anyMatch(e -> e instanceof TacticEvent t
                && t.kind()==TacticEvent.Kind.CALL_DELIVERED && t.detail().equals("release")));
    }
    @Test void anUnusableRequestReachesItsDeadlineWithoutInventingReadiness() {
        var engine=start(true);
        for(int i=0;i<110&&!engine.isFinished();i++) engine.advanceOneTick();
        var events=engine.state().eventStream().events();
        assertFalse(events.stream().anyMatch(e -> e instanceof TacticEvent t && t.kind()==TacticEvent.Kind.UTILITY_EFFECT));
        assertTrue(events.stream().anyMatch(e -> e instanceof TacticEvent t && t.kind()==TacticEvent.Kind.CALL_DELIVERED && t.detail().equals("fallback")));
    }
    @Test void equippedAiConsumesPhysicalSmokeExactlyOnce() throws Exception {
        var engine=start(false);
        var data=java.nio.file.Path.of(System.getProperty("cssim.dataDir"));
        var catalog=WeaponCatalogLoader.load(data.resolve("weapons.json"));
        var weapons=new java.util.ArrayList<>(catalog.weapons());
        weapons.add(new WeaponDefinition("harmless","Harmless",WeaponCategory.RIFLE,List.of(Side.T,Side.CT),0,.01,1,1,1,600));
        var rules=io.github.unofficialret3.cssim.engine.economy.EconomyRules.load(data.resolve("match-rules/simulator-mr12-v2.json"),
                new WeaponCatalog("physical-mechanism",weapons));
        for(var player:engine.round().players()) player.equip(new io.github.unofficialret3.cssim.engine.economy.Loadout(
                "harmless",player.side()==Side.T?"glock_18":"usp_s",0,false,false,player.id().value()==6?1:0,0),rules);
        for(int i=0;i<110&&!engine.isFinished();i++) engine.advanceOneTick();
        assertEquals(1,engine.state().eventStream().events().stream().filter(e->e instanceof UtilityThrown t&&t.kind()==UtilityKind.SMOKE).count());
        var thrower=engine.round().players().stream().filter(p->p.id().value()==6).findFirst().orElseThrow();
        assertEquals(0,thrower.loadout().orElseThrow().smokes());
        assertTrue(engine.state().eventStream().events().stream().anyMatch(e->e instanceof TacticEvent t
                &&t.kind()==TacticEvent.Kind.CALL_DELIVERED&&t.detail().equals("release")));
    }

}
