package io.github.unofficialret3.cssim.batch;

import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.igl.*;
import io.github.unofficialret3.cssim.engine.map.*;
import io.github.unofficialret3.cssim.engine.tactics.*;
import io.github.unofficialret3.cssim.engine.replay.*;
import java.nio.file.Path;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Exercises the public production path rather than a manually assembled phase executor. */
class PreJIntegrationTest {
    private static Roster designated(boolean a) {
        var r=Inputs.roster("",a);
        var members=r.players().stream().map(p -> new Roster.Member(p.name(),
                new Attributes(50,50,50,50,50,50,50,100,100),p.disposition(),p.role(),p.zone(),
                new IglProfile(List.of(TacticArchetype.SLOW_TEMPO),0,0.8))).toList();
        return new Roster(r.name(),members,members.getFirst().name());
    }
    private static Scenario scenario() {
        var map=Inputs.map("arena_01");
        var start=definition(map,"slow", "T_SPAWN",Optional.of(new UtilityObjective(UtilityKind.SMOKE,new ZoneId("MID"))));
        var end=definition(map,"execute","A_SITE",Optional.empty());
        var graph=new GameplanPlan("slow","1",map.mapId(),Side.T,"Slow",List.of(
                new GameplanPhase("stage",start,List.of(new PhaseTransition("execute",new ElapsedRoundTicksAtLeast(55),TransitionKind.PRE_AGREED))),
                new GameplanPhase("execute",end,List.of())),"stage");
        var fast=RoundTactics.single(definition(map,"fast","B_SITE",Optional.empty()));
        return new Scenario(designated(true),designated(false),map,Inputs.weapons(""),"ak_47",Side.T,Inputs.aiWeights(""),List.of(),List.of(graph,fast));
    }
    private static GameplanDefinition definition(GridMap map,String id,String zone,Optional<UtilityObjective> utility) {
        var slots=new ArrayList<GameplanSlot>();
        for(int i=0;i<5;i++) slots.add(new GameplanSlot("",new ZoneId(zone),i==0?utility:Optional.empty()));
        return new GameplanDefinition(id,"1",map.mapId(),Side.T,id,Set.of(TacticArchetype.SLOW_TEMPO),slots);
    }
    private static Engine pending(RoundSetup setup,long seed) {
        var e=new Engine(setup,seed); e.advanceToNextDecisionPoint();e.submit(new Acknowledge());e.advanceToNextDecisionPoint();return e;
    }
    private static void finish(Engine e) { while(!e.isFinished()) e.advanceOneTick(); }

    @Test void designationRecommendationsAndPhasesReachTheProductionEngine() {
        var s=scenario();var e=pending(s.toRoundSetup(),42);
        assertEquals(2,s.toRoundSetup().players().stream().filter(RoundSetup.PlayerSetup::isDesignatedIgl).count());
        assertFalse(e.recommendations().isEmpty());
        var rec=e.recommendations();assertSame(rec,e.recommendations());
        e.submit(Side.CT,new Acknowledge()); e.submit(Side.T,GameplanChoice.select("slow"));finish(e);
        assertEquals(2,e.round().players().stream().filter(Player::isDesignatedIgl).count());
        assertTrue(e.state().eventStream().events().stream().anyMatch(x -> x instanceof TacticEvent t && t.kind()==TacticEvent.Kind.CALL_DELIVERED && t.detail().equals("execute")));
        assertTrue(e.state().eventStream().events().stream().anyMatch(x -> x instanceof TacticEvent t && t.kind()==TacticEvent.Kind.UTILITY_INFEASIBLE));
    }
    @Test void recommendationsAndOverridesSurviveDiskCodecReplayAndSubmissionOrder() {
        var s=scenario();var setup=s.toRoundSetup();
        for(long seed=41;seed<45;seed++) {
            var live=pending(setup,seed);
            // Deliberately choose another plan after consuming the real cached recommendation.
            var choice=GameplanChoice.select(live.recommendations().get(Side.T).selected().id().equals("slow") ? "fast" : "slow");
            live.submit(Side.CT,new Acknowledge());live.submit(Side.T,choice);finish(live);
            var encoded=ReplayWriter.write(setup,seed,live.journal(),Inputs.roles().revision(),s.aiWeights().revision(),s.weapons().revision());
            var decoded=ReplayLoader.load(encoded,s.map(),s.weapons(),Inputs.roles(),s.aiWeights());
            var replay=pending(decoded.roundSetup(),decoded.seed());
            for(var input:decoded.journal()) replay.submit(input.side(),input.decision());
            finish(replay);
            assertEquals(live.state().eventStream().contentHash(),replay.state().eventStream().contentHash());
        }
    }
    @Test void unknownChoiceIsAtomicAndPlanContentChangesFingerprint() {
        var s=scenario();var e=pending(s.toRoundSetup(),42);var untouched=pending(s.toRoundSetup(),42);
        assertThrows(IllegalArgumentException.class,() -> e.submit(Side.T,GameplanChoice.select("missing")));
        assertTrue(e.journal().isEmpty());assertEquals(0,e.state().tickIndex());
        e.submit(Side.T,new Acknowledge());e.submit(Side.CT,new Acknowledge());finish(e);
        untouched.submit(Side.CT,new Acknowledge());untouched.submit(Side.T,new Acknowledge());finish(untouched);
        assertEquals(untouched.state().eventStream().contentHash(),e.state().eventStream().contentHash());
        var altered=new Scenario(s.a(),s.b(),s.map(),s.weapons(),s.weaponId(),s.aSide(),s.aiWeights(),List.of(),List.of(s.planGraphs().getFirst()));
        assertNotEquals(s.fingerprint(),altered.fingerprint());
    }
    @Test void automaticBatchAcceptanceMatchesEngine() throws Exception {
        var s=scenario();var e=pending(s.toRoundSetup(),42);
        e.submit(Side.T,new Acknowledge());e.submit(Side.CT,new Acknowledge());finish(e);
        BatchRunner.runWithEvents(s,1,42,(index,seed,events) -> assertEquals(e.state().eventStream().contentHash(),events.contentHash()));
    }
    @Test void configuredParallelRoundsMatchSerialAndChangedWeightsInvalidateReplay() {
        var s=scenario();
        assertEquals(BatchRunner.run(s,8,2100200,false),BatchRunner.run(s,8,2100200,true));
        var engine=pending(s.toRoundSetup(),42);
        engine.submit(Side.T,new Acknowledge());engine.submit(Side.CT,new Acknowledge());
        var encoded=ReplayWriter.write(s.toRoundSetup(),42,engine.journal(),Inputs.roles().revision(),s.aiWeights().revision(),s.weapons().revision());
        var weights=new LinkedHashMap<>(s.aiWeights().weightsByAction());
        var hold=new LinkedHashMap<>(weights.get("Hold"));hold.put("beliefMatch",123.0);weights.put("Hold",hold);
        var edited=new io.github.unofficialret3.cssim.engine.ai.AiWeights(s.aiWeights().revision(),weights);
        assertThrows(IllegalArgumentException.class,() -> ReplayLoader.load(encoded,s.map(),s.weapons(),Inputs.roles(),edited));
    }
    @Test void unknownEvidenceZonesAreRejectedBeforeAnyRoundStarts() {
        var s=scenario();var original=s.planGraphs().getFirst();
        var start=new GameplanPhase("stage",original.phases().getFirst().definition(),List.of(
                new PhaseTransition("execute",new EnemyUtilityObserved(new ZoneId("MISSPELLED"),UtilityKind.FLASH,20),TransitionKind.CALLER_ISSUED)));
        var graph=new GameplanPlan(original.id(),original.revision(),original.mapId(),original.side(),original.displayName(),
                List.of(start,original.phases().getLast()),"stage");
        var invalid=new Scenario(s.a(),s.b(),s.map(),s.weapons(),s.weaponId(),s.aSide(),s.aiWeights(),List.of(),List.of(graph));
        assertThrows(IllegalArgumentException.class,() -> new Engine(invalid.toRoundSetup(),42));
    }
    @Test void utilityWaitRequiresARealDeadlineFallbackInTheContentCodec() {
        var s=scenario();var graph=s.planGraphs().getFirst();var phase=graph.phases().getFirst();
        var unsafe=new GameplanPlan(graph.id(),graph.revision(),graph.mapId(),graph.side(),graph.displayName(),List.of(
                new GameplanPhase(phase.id(),phase.definition(),List.of(new PhaseTransition("execute",new UtilityEffectReady(0),TransitionKind.PRE_AGREED))),graph.phases().getLast()),phase.id());
        var config=new RoundTactics(List.of(unsafe),s.tactics(Optional.empty()).profiles(),Optional.empty(),Inputs.roles());
        assertThrows(IllegalArgumentException.class,() -> TacticsJson.decode(TacticsJson.encode(config),s.map(),Inputs.roles()));
        var base=s.toRoundSetup();
        var unsafeSetup=new RoundSetup(base.map(),base.weapon(),base.players(),base.roleAssignments(),base.aiWeights(),base.gameplanZoneObjectives(),config);
        assertThrows(IllegalArgumentException.class,() -> new Engine(unsafeSetup,42));
    }
}
