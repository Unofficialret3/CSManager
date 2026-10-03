package io.github.unofficialret3.cssim.engine.ai;

import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.map.*;
import io.github.unofficialret3.cssim.engine.perception.*;
import io.github.unofficialret3.cssim.engine.data.JsonWriter;
import java.lang.reflect.*;
import java.util.*;

/** Reuses exact test fixture constructors to observe pressure-induced action changes. */
public final class PressureFixtureProbe {
    /** Static diagnostic entry point only. */
    private PressureFixtureProbe() { }
    /** Prints actual pressure, noise and actions for the two affected first-decision fixtures.
     * @param args unused
     * @throws Exception if a fixture cannot be reconstructed
     */
    public static void main(String[] args) throws Exception {
        Class<?> owner=Class.forName("io.github.unofficialret3.cssim.engine.ai.TacticalAiTest");
        Class<?> fixture=Class.forName(owner.getName()+"$Fixture");
        for(double independence:new double[]{1,-1}) {
            var map=(GridMap)call(owner,null,"corridorMap",new Class<?>[]{});
            var f=make(fixture,map);call(fixture,f,"add",new Class<?>[]{int.class,Side.class,int.class},1,Side.T,13);
            var survivor=(Player)call(owner,null,"lowNoiseSurvivor",new Class<?>[]{GridMap.class,int.class,Disposition.class},map,4,new Disposition(0,independence,0));
            call(fixture,f,"addRaw",new Class<?>[]{Player.class},survivor);
            var marker=(Player)call(fixture,f,"add",new Class<?>[]{int.class,Side.class,int.class},3,Side.CT,13);
            var weights=(AiWeights)call(owner,null,"tradeVsPushWeights",new Class<?>[]{});
            call(fixture,f,"start",new Class<?>[]{long.class,double.class,ZoneId.class,ZoneId.class,int.class,int.class,AiWeights.class},42L,.01,new ZoneId("A_SITE"),new ZoneId("B_SITE"),5,5,weights);
            var round=(RoundState)field(f,"round");var ai=(TacticalAi)field(f,"tactical");var sim=(RoundSimulator)field(f,"sim");
            sim.beliefStateOf(survivor.id()).update(new EnemyBelief(marker.id(),new ZoneId("B_SITE"),0,1,InfoSource.DEATH_INFO));
            double pressure=TacticalAi.decisionPressureOf(survivor,round);
            call(fixture,f,"ticks",new Class<?>[]{int.class},1);
            System.out.println(JsonWriter.write(Map.of("fixture","independence","lean",independence,"pressure",pressure,
                "sigma",TacticalAi.scoreNoiseSigma(survivor.attributes(),pressure),"action",ai.currentActionFor(survivor.id()).toString())));
        }
        owner=Class.forName("io.github.unofficialret3.cssim.engine.ai.SpatialDestinationRealizationTest");fixture=Class.forName(owner.getName()+"$Fixture");
        var map=(GridMap)call(owner,null,"retakeMap",new Class<?>[]{boolean.class},false);var f=make(fixture,map);
        var planter=(Player)call(fixture,f,"add",new Class<?>[]{int.class,Side.class,int.class,int.class},1,Side.T,6,5);
        var second=(Player)call(fixture,f,"add",new Class<?>[]{int.class,Side.class,int.class,int.class},3,Side.T,2,5);
        call(fixture,f,"add",new Class<?>[]{int.class,Side.class,int.class,int.class},2,Side.CT,12,0);
        var weights=(AiWeights)call(owner,null,"weights",new Class<?>[]{Map.class},Map.of("Push","distanceConfidence"));
        call(fixture,f,"start",new Class<?>[]{long.class,int.class,int.class,int.class,AiWeights.class},5L,3,20,400,weights);
        var round=(RoundState)field(f,"round");var ai=(TacticalAi)field(f,"tactical");round.startPlant(planter.id());
        for(int i=0;i<3;i++)round.advanceOneTick();
        for(int tick=1;tick<=40;tick++) {
            call(fixture,f,"ticks",new Class<?>[]{int.class},1);
            for(var p:List.of(planter,second))System.out.println(JsonWriter.write(Map.of("fixture","bomb-defense","tick",tick,
                "player",p.id().value(),"pressure",TacticalAi.decisionPressureOf(p,round),
                "sigma",TacticalAi.scoreNoiseSigma(p.attributes(),TacticalAi.decisionPressureOf(p,round)),
                "action",ai.currentActionFor(p.id()).toString(),"review",ai.spatialReviewFor(p.id()).map(r->r.key()).orElse("none"),
                "cell",map.gridPositionOf(p.mover().position()).toString())));
        }
    }
    /** Internal reflection reuses test setup without changing production code or RNG. */
    private static Object call(Class<?> type,Object target,String name,Class<?>[] signature,Object... args)throws Exception {
        var method=type.getDeclaredMethod(name,signature);method.setAccessible(true);return method.invoke(target,args);
    }
    /** Internal fixture construction only. */
    private static Object make(Class<?> type,GridMap map)throws Exception {
        var constructor=type.getDeclaredConstructor(GridMap.class);constructor.setAccessible(true);return constructor.newInstance(map);
    }
    /** Internal read-only access to fixture-owned diagnostics. */
    private static Object field(Object target,String name)throws Exception {
        var value=target.getClass().getDeclaredField(name);value.setAccessible(true);return value.get(target);
    }
}
