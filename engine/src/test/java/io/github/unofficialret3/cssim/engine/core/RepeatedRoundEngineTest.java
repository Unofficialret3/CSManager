package io.github.unofficialret3.cssim.engine.core;

import io.github.unofficialret3.cssim.engine.ai.*;
import io.github.unofficialret3.cssim.engine.combat.*;
import io.github.unofficialret3.cssim.engine.igl.*;
import io.github.unofficialret3.cssim.engine.map.*;
import io.github.unofficialret3.cssim.engine.perception.*;
import io.github.unofficialret3.cssim.engine.tactics.*;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class RepeatedRoundEngineTest {
    private static FullMatchSetup setup(int limit) {
        var map = GridMapLoader.load("""
                {"mapId":"repeated","cellSize":32,"width":14,"height":1,
                "legend":{".":{"walkable":true,"blocksSight":false},"#":{"walkable":false,"blocksSight":true}},
                "cells":["............#."],
                "zoneLegend":{"T":"T_SPAWN","M":"MID","A":"A_SITE","B":"B_SITE","#":null,"O":"CT_SPAWN"},
                "zones":["TTTMMMAAABBB#O"]}
                """);
        var players = new ArrayList<RoundSetup.PlayerSetup>();
        for (int i=0;i<10;i++) players.add(new RoundSetup.PlayerSetup(new PlayerId(i), i<5?Side.T:Side.CT,
                map.cellCenter(new GridPosition(i<5?1:13,0)), Attributes.AVERAGE,Disposition.NEUTRAL,i==5));
        var slots = new ArrayList<GameplanSlot>();
        for(int i=0;i<5;i++) slots.add(new GameplanSlot("",new ZoneId("CT_SPAWN"),Optional.empty()));
        var definition = new GameplanDefinition("wait","1",map.mapId(),Side.CT,"wait",Set.of(TacticArchetype.DEFAULT),slots);
        var plan = new GameplanPlan("wait","1",map.mapId(),Side.CT,"wait",List.of(
                new GameplanPhase("start",definition,List.of(new PhaseTransition("done",new ElapsedRoundTicksAtLeast(100),TransitionKind.PRE_AGREED))),
                new GameplanPhase("done",definition,List.of())),"start");
        var tactics = new RoundTactics(List.of(plan),Map.of(Side.CT,new IglProfile(List.of(),0,0.8)),Optional.empty(),new RoleCatalog("none",Map.of()));
        var weapon = new WeaponDefinition("test","Test",WeaponCategory.RIFLE,List.of(Side.T,Side.CT),0,.01,1,1,1,600);
        var weights = AiWeightsLoader.load(java.nio.file.Path.of(System.getProperty("cssim.dataDir"),"ai_weights.json"));
        var round = new RoundSetup(map,weapon,players,Map.of(),weights,Map.of(),tactics);
        return new FullMatchSetup(new TeamRoster(new TeamId("alpha"),players.subList(0,5).stream().map(RoundSetup.PlayerSetup::id).toList()),
                new TeamRoster(new TeamId("bravo"),players.subList(5,10).stream().map(RoundSetup.PlayerSetup::id).toList()),
                List.of(round),new MatchFormat(1,12,3,300,limit));
    }
    private static Engine engine(int limit) {
        var engine = Engine.fixedLoadoutRounds(setup(limit),0,2,42);
        engine.advanceToNextDecisionPoint(); engine.submit(new Acknowledge());
        return engine;
    }
    private static void begin(Engine e, boolean reverse) {
        e.advanceToNextDecisionPoint();
        var teams = reverse ? List.of(new TeamId("bravo"),new TeamId("alpha")) : List.of(new TeamId("alpha"),new TeamId("bravo"));
        for(var team:teams) e.submit(e.roundContext(),team,new Acknowledge());
    }
    private static void finishRound(Engine e) {
        for(int i=0; i<2000 && !e.round().isOver() && !e.isFinished(); i++) e.advanceOneTick();
        assertTrue(e.round().isOver() || e.isAborted());
    }
    @Test void twoRealRoundsShareOwnerButResetActorsAndPhaseClocks() {
        var e=engine(10000); var rng=e.state().rng(); var state=e.state();
        begin(e,false); var first=e.round(); var firstSimulator=e.simulator(); finishRound(e);
        assertFalse(e.isFinished()); int boundary=e.state().tickIndex();
        begin(e,false);
        assertSame(state,e.state()); assertSame(rng,e.state().rng());
        assertNotSame(first,e.round()); assertNotSame(firstSimulator,e.simulator());
        assertNotSame(first.players().get(0),e.round().players().get(0));
        assertTrue(e.round().players().stream().allMatch(p->p.alive()&&p.health()==100));
        assertEquals(boundary,e.roundContext().startTick()); assertEquals(0,e.simulator().elapsedRoundTicks());
        int offset=e.state().eventStream().events().size();
        for(int i=0;i<99;i++) e.advanceOneTick();
        assertFalse(e.state().eventStream().events().subList(offset,e.state().eventStream().events().size()).stream()
                .anyMatch(v->v instanceof TacticEvent t&&t.kind()==TacticEvent.Kind.CALL_ISSUED));
        for(int i=0;i<8;i++) e.advanceOneTick();
        assertTrue(e.state().eventStream().events().subList(offset,e.state().eventStream().events().size()).stream()
                .anyMatch(v->v instanceof TacticEvent t&&t.kind()==TacticEvent.Kind.CALL_DELIVERED));
        finishRound(e); assertTrue(e.isFinished()); assertFalse(e.isAborted());
        assertEquals(4,e.matchJournal().size()); assertEquals(1,e.matchJournal().get(2).context().roundIndex());
        assertEquals(2,e.state().eventStream().events().stream().filter(RoundEnded.class::isInstance).count());
        String hash=e.state().eventStream().contentHash();e.advanceOneTick();assertEquals(hash,e.state().eventStream().contentHash());
    }
    @Test void reversedArrivalAndRejectedStaleInputsLeaveSameRunAndRng() {
        var a=engine(10000);var b=engine(10000);
        begin(a,false);begin(b,true);var stale=a.roundContext();finishRound(a);finishRound(b);
        a.advanceToNextDecisionPoint();b.advanceToNextDecisionPoint();
        String hash=a.state().eventStream().contentHash();int tick=a.state().tickIndex();
        assertThrows(IllegalArgumentException.class,()->a.submit(stale,new TeamId("alpha"),new Acknowledge()));
        assertThrows(IllegalArgumentException.class,()->a.submit(a.roundContext(),new TeamId("unknown"),new Acknowledge()));
        assertThrows(IllegalArgumentException.class,()->a.submit(a.roundContext(),new TeamId("alpha"),GameplanChoice.select("missing")));
        assertThrows(IllegalStateException.class,()->a.submit(Side.T,new Acknowledge()));
        assertThrows(IllegalStateException.class,a::advanceOneTick);
        assertEquals(hash,a.state().eventStream().contentHash());assertEquals(tick,a.state().tickIndex());
        a.submit(a.roundContext(),new TeamId("alpha"),new Acknowledge());
        assertEquals(2,a.matchJournal().size());
        a.submit(a.roundContext(),new TeamId("bravo"),new Acknowledge());
        b.submit(b.roundContext(),new TeamId("bravo"),new Acknowledge());b.submit(b.roundContext(),new TeamId("alpha"),new Acknowledge());
        finishRound(a);finishRound(b);
        assertEquals(a.matchJournal(),b.matchJournal());
        assertEquals(a.state().eventStream().contentHash(),b.state().eventStream().contentHash());
        assertEquals(a.state().rng().nextDouble(),b.state().rng().nextDouble());
    }
    @Test void safetyLimitAbortsWithoutFabricatingWinner() {
        var e=engine(1);begin(e,false);e.advanceOneTick();e.advanceOneTick();
        assertTrue(e.isFinished());assertTrue(e.isAborted());assertEquals(1,e.state().tickIndex());
        assertFalse(e.state().eventStream().events().stream().anyMatch(RoundEnded.class::isInstance));
        assertEquals(RoundLifecycle.Kind.ABORTED,((RoundLifecycle)e.state().eventStream().events().getLast()).kind());
    }
    @Test void learnsOnlyActualPlantsOncePerCompletedRound() {
        var e=engine(10000);begin(e,false);finishRound(e);
        long plants=e.state().eventStream().events().stream().filter(BombPlanted.class::isInstance).count();
        assertEquals(1,plants,"fixture must produce a real observed plant");
        assertEquals(1,e.observedTendency().opportunities());
        var prior=e.observedTendency();e.advanceOneTick();assertEquals(prior,e.observedTendency());
        begin(e,false);finishRound(e);
        assertEquals(2,e.observedTendency().opportunities());
        assertEquals(1,e.observedTendency().lastUpdatedRound());
    }
    @Test void elapsedPredicatesAndEvidenceUseDifferentClocks() {
        var zone=new ZoneId("A_SITE");
        var view=new RestrictedRoundView(Side.CT,5,50,BombStateSummary.NOT_PLANTED,List.of(),
                List.of(new EnemyBelief(new PlayerId(0),zone,1000,1,InfoSource.SIGHT)),List.of(),
                List.of(new EnemyUtilityBelief(0,UtilityKind.FLASH,zone,1000,"SIGHT")),1005);
        assertEquals(TriState.FALSE,new ElapsedRoundTicksAtLeast(100).evaluate(view,null));
        assertEquals(TriState.TRUE,new EnemyUtilityObserved(zone,UtilityKind.FLASH,10).evaluate(view,null));
        assertEquals(TriState.UNKNOWN,new EnemyUtilityObserved(zone,UtilityKind.FLASH,1).evaluate(view,null));
        assertEquals(TriState.TRUE,new EnemyConfidenceInZoneAtLeast(zone,.1).evaluate(view,null));
    }
    @Test void journalReexecutionAndBulkAdvancePreserveEvents() {
        var original=engine(10000);begin(original,false);finishRound(original);begin(original,false);finishRound(original);
        var replay=engine(10000);
        for(int round=0;round<2;round++) {
            // The second call drains the first live round before opening the next barrier.
            replay.advanceToNextDecisionPoint();
            for(var input:original.matchJournal().subList(round*2,round*2+2))
                replay.submit(input.context(),input.team(),input.decision());
        }
        finishRound(replay);
        assertEquals(original.state().eventStream().contentHash(),replay.state().eventStream().contentHash());
        assertThrows(IllegalStateException.class,replay::journal);
    }

    @Test void aLaterRoundWithoutPlantCannotReobserveTheFirstRoundsPlant() {
        var e=engine(10000);begin(e,false);finishRound(e);
        var prior=e.observedTendency();assertEquals(1,prior.opportunities());
        e.advanceToNextDecisionPoint();
        Map<PlayerId,ZoneId> staging=new LinkedHashMap<>();
        for(int i=0;i<5;i++) staging.put(new PlayerId(i),new ZoneId("T_SPAWN"));
        e.submit(e.roundContext(),new TeamId("alpha"),new GameplanChoice(staging));
        e.submit(e.roundContext(),new TeamId("bravo"),new Acknowledge());
        finishRound(e);
        assertEquals(prior,e.observedTendency());
        assertEquals(1,e.state().eventStream().events().stream().filter(BombPlanted.class::isInstance).count());
    }

}
