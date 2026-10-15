package io.github.unofficialret3.cssim.manager.match;

import io.github.unofficialret3.cssim.manager.development.*;
import io.github.unofficialret3.cssim.manager.data.PrototypeRulesJson;
import io.github.unofficialret3.cssim.manager.training.*;
import io.github.unofficialret3.cssim.manager.training.TrainingTarget.*;
import io.github.unofficialret3.cssim.manager.world.*;
import io.github.unofficialret3.cssim.manager.tournament.FixtureId;
import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.batch.MatchStatistics;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DevelopmentServiceTest {
    private static final List<String> MAPS=List.of("Map1","Map2","Map3","Map4","Map5","Map6","Map7");
    @Test void settlesAllPlayersAtomicallyAndKeepsReportsCanonicalAndRepeatable() throws Exception {
        var world=WorldGenerator.generate(42,PrototypeRulesJson.bundled()); var rules=DevelopmentRulesJson.bundled();
        var state=DevelopmentState.initial(world,42,MAPS,rules); var orders=orders(world,1);
        var results=List.of(result(world,0,1,"a",true),result(world,0,2,"b",true),result(world,0,3,"c",false));
        var next=DevelopmentService.closeWeek(world,state,orders,results,1,42,rules,List.of());
        var id=world.clubs().getFirst().activeRoster().getFirst();
        assertEquals(26,next.development().player(id).load()); assertEquals(53,next.development().player(id).morale());
        assertEquals(52,next.report().players().size()); assertEquals(1,next.development().reports().size());
        assertEquals(next.report(),next.development().reports().getFirst());
        assertEquals(state.player(id),next.report().players().stream().filter(p->p.player().equals(id)).findFirst().orElseThrow().developmentBefore());
        assertEquals(state.player(id).mapKnowledge().subList(1,7),next.development().player(id).mapKnowledge().subList(1,7));
        var row=next.report().players().stream().filter(p->p.player().equals(id)).findFirst().orElseThrow();
        assertEquals(3,row.seriesPlayed()); assertEquals(2,row.wins()); assertEquals(1,row.losses()); assertEquals(10,row.attributes().size());
        assertEquals(world.player(id),row.before()); assertEquals(next.world().player(id),row.after());
        assertEquals(0,state.player(id).load()); assertEquals(world.player(id).name(),next.world().player(id).name());
        assertEquals(world.player(id).personality(),next.world().player(id).personality()); assertEquals(world.player(id).iglProfile(),next.world().player(id).iglProfile());
        var reversedWorld=new WorldState(world.clubs().reversed(),world.players().reversed());
        var repeated=DevelopmentService.closeWeek(reversedWorld,state,orders.reversed(),results.reversed(),1,42,rules,List.of());
        assertEquals(next.report(),repeated.report()); assertEquals(next.development(),repeated.development());
        var duplicate=DevelopmentService.closeWeek(next.world(),next.development(),orders,results,1,42,rules,List.of());
        assertSame(next.world(),duplicate.world()); assertSame(next.development(),duplicate.development()); assertSame(next.report(),duplicate.report());
        assertThrows(UnsupportedOperationException.class,()->next.report().players().clear());
        assertEquals(next.report().players().stream().map(p->p.player().value()).sorted().toList(),next.report().players().stream().map(p->p.player().value()).toList());
    }
    @Test void emptyWeeksRecoverAndPublishedAgeUsesGenerationReference() throws Exception {
        var world=WorldGenerator.generate(42,PrototypeRulesJson.bundled()); var r=DevelopmentRulesJson.bundled(); var initial=DevelopmentState.initial(world,42,MAPS,r);
        var state=initial.withPlayers(world,initial.players().stream().map(p->new PlayerDevelopment(p.id(),p.startAge(),1,p.targets(),p.mapKnowledge(),50,50)).toList());
        var orders=world.clubs().stream().map(c->new WeeklyTrainingOrder(c.id(),53,TrainingPlan.empty(1),List.of())).toList();
        var next=DevelopmentService.closeWeek(world,state,orders,List.of(),53,42,r,List.of());
        for(var p:next.world().players()) {assertEquals(world.player(p.id()).age()+1,p.age()); assertEquals(25,next.development().player(p.id()).load());}
        assertTrue(next.report().players().stream().allMatch(p->p.order().allocation().total()==0));
    }
    @Test void rejectsIncompleteUnknownAndConflictingInputsBeforePublishingAnyChange() throws Exception {
        var w=WorldGenerator.generate(42,PrototypeRulesJson.bundled()); var r=DevelopmentRulesJson.bundled(); var s=DevelopmentState.initial(w,42,MAPS,r); var o=orders(w,1);
        assertThrows(IllegalArgumentException.class,()->DevelopmentService.closeWeek(w,s,o.subList(0,7),List.of(),1,42,r,List.of()));
        assertThrows(IllegalArgumentException.class,()->DevelopmentService.closeWeek(w,s,o,List.of(),2,42,r,List.of()));
        assertThrows(IllegalArgumentException.class,()->DevelopmentService.closeWeek(w,s,o,List.of(),1,43,r,List.of()));
        var coach=new DevelopmentService.CoachAssignment(w.clubs().getFirst().id(),100,Optional.of(TrainingAllocation.Category.MAP_KNOWLEDGE),50);
        assertThrows(IllegalArgumentException.class,()->DevelopmentService.closeWeek(w,s,o,List.of(),1,42,r,List.of(coach,coach)));
        var result=result(w,0,1,"a",true);
        assertThrows(IllegalArgumentException.class,()->DevelopmentService.closeWeek(w,s,o,List.of(result,result),1,42,r,List.of()));
        var foreign=new CompletedSeries(result.fixtureId(),result.snapshotHash(),w.clubs().get(2).id(),2,0,result.players(),result.eventHash(),result.replayJson());
        assertThrows(IllegalArgumentException.class,()->DevelopmentService.closeWeek(w,s,o,List.of(foreign),1,42,r,List.of()));
        var mixed=new ArrayList<>(result.players()); var stat=mixed.getFirst().stats(); mixed.set(0,new CompletedSeries.PlayerResult(w.clubs().get(2).activeRoster().getFirst(),stat));
        var bad=new CompletedSeries(new FixtureId("mixed"),result.snapshotHash(),result.winner(),2,0,mixed,result.eventHash(),result.replayJson());
        assertThrows(IllegalArgumentException.class,()->DevelopmentService.closeWeek(w,s,o,List.of(bad),1,42,r,List.of()));
        var settled=DevelopmentService.closeWeek(w,s,o,List.of(result),1,42,r,List.of());
        assertThrows(IllegalArgumentException.class,()->DevelopmentService.closeWeek(settled.world(),settled.development(),o,List.of(),1,42,r,List.of()));
        assertEquals(0,s.reports().size());
    }
    @Test void coachSpecialtyOnlyAffectsItsCategoryAndOldWellbeingControlsTraining() throws Exception {
        var w=WorldGenerator.generate(42,PrototypeRulesJson.bundled()); var r=DevelopmentRulesJson.bundled(); var s=DevelopmentState.initial(w,42,MAPS,r); var o=orders(w,1);
        var neutral=DevelopmentService.closeWeek(w,s,o,List.of(),1,42,r,List.of());
        var coach=new DevelopmentService.CoachAssignment(w.clubs().getFirst().id(),100,Optional.of(TrainingAllocation.Category.MAP_KNOWLEDGE),50);
        var coached=DevelopmentService.closeWeek(w,s,o,List.of(),1,42,r,List.of(coach)); var id=w.clubs().getFirst().activeRoster().getFirst();
        assertEquals(1.25*(neutral.development().player(id).mapKnowledge().getFirst()-50),coached.development().player(id).mapKnowledge().getFirst()-50,1e-12);
        var a=neutral.report().players().stream().filter(p->p.player().equals(id)).findFirst().orElseThrow(); var b=coached.report().players().stream().filter(p->p.player().equals(id)).findFirst().orElseThrow();
        assertEquals(1.2*a.attributes().getFirst().training(),b.attributes().getFirst().training(),1e-12);
    }
    @Test void frozenTrainingRosterDoesNotGiveMidweekArrivalSlotsOrRecoveryBenefits() throws Exception {
        var frozen=WorldGenerator.generate(42,PrototypeRulesJson.bundled()); var r=DevelopmentRulesJson.bundled();
        var old=frozen.players().getFirst(); var id=new CareerPlayerId("midweek-arrival");
        var arrival=new CareerPlayer(id,"Arrival",21,old.attributes(),old.disposition(),old.personality(),old.iglProfile());
        var clubs=frozen.clubs().stream().map(c->new Club(c.id(),c.name(),c.activeRoster().stream().map(p->p.equals(old.id())?id:p).toList(),c.designatedIgl().equals(old.id())?id:c.designatedIgl())).toList();
        var current=new WorldState(clubs,frozen.players().stream().map(p->p.id().equals(old.id())?arrival:p).toList());
        var state=DevelopmentState.initial(current,42,MAPS,r);
        var next=DevelopmentService.closeWeek(current,frozen,state,orders(frozen,1),List.of(),1,42,r,List.of());
        var row=next.report().players().stream().filter(p->p.player().equals(id)).findFirst().orElseThrow();
        assertEquals(0,row.order().allocation().total()); assertEquals(50,next.development().player(id).morale());
        assertEquals(Collections.nCopies(7,50.0),next.development().player(id).mapKnowledge());
        assertTrue(row.attributes().stream().allMatch(a->a.training()==0));
        assertEquals(50,next.development().player(id).morale());
        assertThrows(IllegalArgumentException.class,()->DevelopmentService.closeWeek(current,state,orders(frozen,1),List.of(),1,42,r,List.of()));
    }
    @Test void coachingChangesOnlySelectedAxisAndMapAndExposesFailedProgress() throws Exception {
        var w=WorldGenerator.generate(42,PrototypeRulesJson.bundled());var r=DevelopmentRulesJson.bundled();var s=DevelopmentState.initial(w,42,MAPS,r);
        var plan=new TrainingPlan(1,List.of(new TrainingAllocation(TrainingAllocation.Category.DISPOSITION,1),new TrainingAllocation(TrainingAllocation.Category.MAP_KNOWLEDGE,1)));
        var orders=w.clubs().stream().map(c->new WeeklyTrainingOrder(c.id(),1,plan,c.activeRoster().stream().flatMap(id->java.util.stream.Stream.<TrainingTarget>of(
                new DispositionTarget(id,Disposition.DispositionAxis.INDEPENDENCE,0.5),new MapTarget(id,"Map3"))).toList())).toList();
        var next=DevelopmentService.closeWeek(w,s,orders,List.of(),1,42,r,List.of());
        for(var row:next.report().players()) {
            assertEquals(row.before().disposition().aggression(),row.after().disposition().aggression());
            assertEquals(row.before().disposition().utilityFocus(),row.after().disposition().utilityFocus());
            for(int i:new int[]{0,1,3,4,5,6}) assertEquals(50,row.developmentAfter().mapKnowledge().get(i));
            if(w.ownerOf(row.player()).isPresent())assertTrue(row.developmentAfter().mapKnowledge().get(2)>50);else assertEquals(50,row.developmentAfter().mapKnowledge().get(2),"free agents have no training roster");
            if(w.ownerOf(row.player()).isPresent())assertEquals(row.before().disposition().independence()==row.after().disposition().independence(),row.dispositionZeroProgress());
        }
        assertTrue(next.report().players().stream().anyMatch(DevelopmentReport.PlayerReport::dispositionZeroProgress));
    }
    @Test void capsPerPlayerPracticeAndKeepsResultIdentityInRetryDigest() throws Exception {
        var w=WorldGenerator.generate(42,PrototypeRulesJson.bundled());var r=DevelopmentRulesJson.bundled();var s=DevelopmentState.initial(w,42,MAPS,r);
        var results=List.of(result(w,0,1,"a",true),result(w,0,2,"b",true),result(w,0,3,"c",true),result(w,0,4,"d",true));
        var next=DevelopmentService.closeWeek(w,s,orders(w,1),results,1,42,r,List.of());
        var row=next.report().players().stream().filter(p->p.player().equals(w.clubs().getFirst().activeRoster().getFirst())).findFirst().orElseThrow();
        assertEquals(3,row.seriesPlayed()); assertEquals(26,row.developmentAfter().load()); assertEquals(59,row.developmentAfter().morale());
        var changed=new ArrayList<>(results);var first=changed.getFirst();changed.set(0,new CompletedSeries(first.fixtureId(),first.snapshotHash(),first.winner(),first.scoreA(),first.scoreB(),first.players(),"c".repeat(64),first.replayJson()));
        assertThrows(IllegalArgumentException.class,()->DevelopmentService.closeWeek(next.world(),next.development(),orders(w,1),changed,1,42,r,List.of()));
    }
    @Test void retryRejectsChangedKnowledgePoolOrderInsteadOfSilentlyReusingOldReport() throws Exception {
        var w=WorldGenerator.generate(42,PrototypeRulesJson.bundled());var r=DevelopmentRulesJson.bundled();var s=DevelopmentState.initial(w,42,MAPS,r);
        var o=orders(w,1);var next=DevelopmentService.closeWeek(w,s,o,List.of(),1,42,r,List.of());
        var changed=new DevelopmentState(s.schemaVersion(),s.rulesHash(),s.worldSeed(),MAPS.reversed(),next.development().players(),next.development().reports());
        assertThrows(IllegalArgumentException.class,()->DevelopmentService.closeWeek(next.world(),changed,o,List.of(),1,42,r,List.of()));
    }
    @Test void digestFramesEachContentMapIdentityEvenWhenListDisplaysAreAmbiguous() throws Exception {
        var w=WorldGenerator.generate(42,PrototypeRulesJson.bundled());var r=DevelopmentRulesJson.bundled();
        var a=List.of("a, b","c","d","e","f","g","h");var b=List.of("a","b, c","d","e","f","g","h");
        var s=DevelopmentState.initial(w,42,a,r);
        var o=w.clubs().stream().map(c->new WeeklyTrainingOrder(c.id(),1,TrainingPlan.empty(1),List.of())).toList();
        var next=DevelopmentService.closeWeek(w,s,o,List.of(),1,42,r,List.of());
        var changed=new DevelopmentState(s.schemaVersion(),s.rulesHash(),s.worldSeed(),b,next.development().players(),next.development().reports());
        assertThrows(IllegalArgumentException.class,()->DevelopmentService.closeWeek(next.world(),changed,o,List.of(),1,42,r,List.of()));
    }
    private static List<WeeklyTrainingOrder> orders(WorldState w,int week) {
        var plan=new TrainingPlan((week-1)%4+1,List.of(new TrainingAllocation(TrainingAllocation.Category.ATTRIBUTE,3),new TrainingAllocation(TrainingAllocation.Category.MAP_KNOWLEDGE,1),new TrainingAllocation(TrainingAllocation.Category.RECOVERY,1)));
        return w.clubs().stream().map(c->WeeklyTrainingOrder.fromLegacy(c.id(),week,plan,w,MAPS)).toList();
    }
    // Test-only official evidence: constructor stays package restricted and production never fabricates results.
    private static CompletedSeries result(WorldState w,int a,int b,String fixture,boolean aWins) {
        var players=new ArrayList<CompletedSeries.PlayerResult>();
        for(int i=0;i<10;i++) {
            var club=w.clubs().get(i<5?a:b); var stats=new MatchStatistics.PlayerMatchStats(new PlayerId(i),new TeamId(i<5?"manager_a":"manager_b"),1,0,0,0,0,0,1,0,Map.of(),0,0,Optional.empty());
            players.add(new CompletedSeries.PlayerResult(club.activeRoster().get(i%5),stats));
        }
        return new CompletedSeries(new FixtureId(fixture),"a".repeat(64),w.clubs().get(aWins?a:b).id(),aWins?2:0,aWins?0:2,players,"b".repeat(64),"test-scope fixture");
    }
}
