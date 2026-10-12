package io.github.unofficialret3.cssim.manager.season;

import io.github.unofficialret3.cssim.batch.*;
import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.manager.data.PrototypeRulesJson;
import io.github.unofficialret3.cssim.manager.development.*;
import io.github.unofficialret3.cssim.manager.match.*;
import io.github.unofficialret3.cssim.manager.training.*;
import io.github.unofficialret3.cssim.manager.training.TrainingAllocation.Category;
import io.github.unofficialret3.cssim.manager.world.*;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class TrainingOrderLifecycleTest {
    private static MatchInputs content() throws Exception {
        var base=MatchInputs.load("diagnostic",3);var s=base.setup();
        return base.withSetup(new FullMatchSetup(s.teamA(),s.teamB(),s.mapPool(),new MatchFormat(3,1,1,120,500_000)));
    }
    private static SeasonState human() throws Exception {
        var rules=PrototypeRulesJson.bundled();var club=SeasonState.initial(42,rules,Optional.empty()).world().clubs().getFirst().id();
        var input=content();
        return SeasonState.initial(42,rules,Optional.of(club),false,DevelopmentRulesJson.bundled(),input.setup().mapPool().stream().map(m->m.map().mapId().value()).toList());
    }
    private static PreparedMatch prepare(SeasonState state,MatchInputs input) {
        state=SeasonCoordinator.reconcileMapPool(state,input.setup().mapPool().stream().map(m->m.map().mapId().value()).toList());
        return ManagerMatchAdapter.prepare(state.world(),state.development(),state.nextFixture().orElseThrow(),state.controlledClub(),input,state.revision());
    }
    private static SeasonState begin(SeasonState state,MatchInputs input) {
        return SeasonCoordinator.apply(state,new SeasonCommand.BeginMatch("begin-"+state.nextFixture().orElseThrow().id().value(),state.revision(),prepare(state,input)));
    }
    private static SeasonState finish(SeasonState state) {
        var p=state.activeMatch().orElseThrow();var session=new MatchSession(p.inputs(),p.seed());
        while(!session.engine().isFinished())session.advance(10000,true);
        return SeasonCoordinator.complete(state,p,ManagerMatchAdapter.complete(p,session));
    }

    @Test void explicitHumanOrdersAreEditableUntilFirstBeginAndDuplicateCommandsAreNoOps() throws Exception {
        var s=human();var club=s.controlledClub().orElseThrow();
        var order=WeeklyTrainingOrder.fromLegacy(club,1,new TrainingPlan(1,List.of(new TrainingAllocation(Category.ATTRIBUTE,2))),s.world(),s.mapIds());
        var cmd=new SeasonCommand.SetTrainingOrder("order-1",s.revision(),order);
        var planned=SeasonCoordinator.apply(s,cmd);assertSame(planned,SeasonCoordinator.apply(planned,cmd));
        var empty=new WeeklyTrainingOrder(club,1,TrainingPlan.empty(1),List.of());
        var changed=SeasonCoordinator.apply(planned,new SeasonCommand.SetTrainingOrder("order-2",planned.revision(),empty));
        assertEquals(List.of(empty),changed.trainingOrders());
        var running=begin(changed,content());
        assertTrue(running.trainingFrozen());assertEquals(8,running.trainingOrders().size());
        assertSame(changed.world(),running.trainingWorld().orElseThrow());assertEquals(List.of(),running.trainingCoaches());
        assertThrows(IllegalArgumentException.class,()->SeasonCoordinator.apply(running,new SeasonCommand.SetTrainingOrder("late",running.revision(),order)));
        assertThrows(IllegalArgumentException.class,()->SeasonCoordinator.apply(running,new SeasonCommand.SetTraining("late-legacy",running.revision(),TrainingPlan.empty(1))));
        var pending=finish(running);
        assertThrows(IllegalArgumentException.class,()->SeasonCoordinator.apply(pending,new SeasonCommand.SetTrainingOrder("late-pending",pending.revision(),order)));
        assertEquals(running.trainingOrders(),pending.trainingOrders());
    }

    @Test void beginFreezesOrdersEvenWhenTheEngineAbortsWithoutAWinner() throws Exception {
        var s=human();var base=content();var setup=base.setup();
        var input=base.withSetup(new FullMatchSetup(setup.teamA(),setup.teamB(),setup.mapPool(),new MatchFormat(3,1,1,120,1)));
        var running=begin(s,input);var p=running.activeMatch().orElseThrow();var session=new MatchSession(p.inputs(),p.seed());
        while(!session.engine().isFinished())session.advance(10000,true);
        assertTrue(session.engine().isAborted());assertTrue(running.currentTournament().fixtures().stream().noneMatch(f->f.winner().isPresent()));
        assertTrue(running.trainingFrozen());assertEquals(8,running.trainingOrders().size());
        assertThrows(IllegalArgumentException.class,()->ManagerMatchAdapter.complete(p,session));
        assertThrows(IllegalArgumentException.class,()->SeasonCoordinator.apply(running,new SeasonCommand.SetTraining("aborted-edit",running.revision(),TrainingPlan.empty(1))));
        // A recovered pending boundary still has no accepted winner and must retain the first-start lock.
        var pending=running.replace(1,SeasonPhase.MATCH_PENDING,running.tournaments(),running.ranking(),Optional.empty(),running.results(),running.commands(),running.finance());
        assertThrows(IllegalArgumentException.class,()->SeasonCoordinator.apply(pending,new SeasonCommand.SetTraining("recovered-edit",pending.revision(),TrainingPlan.empty(1))));
    }

    @Test void headlessDefaultReconcilesActualDiagnosticPoolBeforePlanningAllEightOrders() throws Exception {
        var s=SeasonState.initial(42,PrototypeRulesJson.bundled(),Optional.empty());var input=content();
        var running=begin(s,input);var ids=input.setup().mapPool().stream().map(m->m.map().mapId().value()).toList();
        assertEquals(ids,running.mapIds());assertEquals(ids,running.development().mapIds());
        assertEquals(8,running.trainingOrders().size());
        for(var order:running.trainingOrders()) {
            assertEquals(5,order.allocation().total());order.validate(running.trainingWorld().orElseThrow(),ids);
            assertTrue(order.targets().stream().filter(TrainingTarget.MapTarget.class::isInstance).map(TrainingTarget.MapTarget.class::cast).allMatch(t->t.mapId().equals(ids.getFirst())));
        }
        assertTrue(running.development().players().stream().allMatch(p->p.mapKnowledge().equals(Collections.nCopies(7,50.))));
        assertThrows(UnsupportedOperationException.class,()->running.trainingOrders().clear());
    }

    @Test void missingHumanOrderAndLegacyTacticsFreezeAsUnusedSlots() throws Exception {
        var s=human();var running=begin(s,content());var club=s.controlledClub().orElseThrow();
        assertEquals(0,running.trainingOrders().stream().filter(o->o.club().equals(club)).findFirst().orElseThrow().allocation().total());
        var legacy=new TrainingPlan(1,List.of(new TrainingAllocation(Category.TACTICS,2),new TrainingAllocation(Category.DISPOSITION,1),new TrainingAllocation(Category.MAP_KNOWLEDGE,1)));
        var planned=SeasonCoordinator.apply(s,new SeasonCommand.SetTraining("legacy",s.revision(),legacy));
        var frozen=begin(planned,content());var order=frozen.trainingOrders().stream().filter(o->o.club().equals(club)).findFirst().orElseThrow();
        assertEquals(Optional.of(legacy),frozen.trainingPlan(1));assertEquals(2,order.allocation().total());assertEquals(0,order.allocation().slotsFor(Category.TACTICS));
        assertTrue(order.targets().stream().filter(TrainingTarget.DispositionTarget.class::isInstance).map(TrainingTarget.DispositionTarget.class::cast).allMatch(t->t.axis()==Disposition.DispositionAxis.AGGRESSION&&t.target()==0));
        assertTrue(order.targets().stream().filter(TrainingTarget.MapTarget.class::isInstance).map(TrainingTarget.MapTarget.class::cast).allMatch(t->t.mapId().equals(frozen.mapIds().getFirst())));
    }

    @Test void illegalHumanOrdersAndIncompatibleSelectedMapsRejectAtomically() throws Exception {
        var s=human();var club=s.controlledClub().orElseThrow();
        var tactics=new WeeklyTrainingOrder(club,1,new TrainingPlan(1,List.of(new TrainingAllocation(Category.TACTICS,1))),List.of());
        assertThrows(IllegalArgumentException.class,()->SeasonCoordinator.apply(s,new SeasonCommand.SetTrainingOrder("tactics",s.revision(),tactics)));
        var missing=new WeeklyTrainingOrder(club,1,new TrainingPlan(1,List.of(new TrainingAllocation(Category.ATTRIBUTE,1))),List.of());
        assertThrows(IllegalArgumentException.class,()->SeasonCoordinator.apply(s,new SeasonCommand.SetTrainingOrder("missing",s.revision(),missing)));
        var foreign=new WeeklyTrainingOrder(s.world().clubs().get(1).id(),1,TrainingPlan.empty(1),List.of());
        assertThrows(IllegalArgumentException.class,()->SeasonCoordinator.apply(s,new SeasonCommand.SetTrainingOrder("foreign",s.revision(),foreign)));
        var defaultState=SeasonState.initial(42,PrototypeRulesJson.bundled(),Optional.of(club));
        var mapOrder=WeeklyTrainingOrder.fromLegacy(club,1,new TrainingPlan(1,List.of(new TrainingAllocation(Category.MAP_KNOWLEDGE,1))),defaultState.world(),defaultState.mapIds());
        var planned=SeasonCoordinator.apply(defaultState,new SeasonCommand.SetTrainingOrder("selected",defaultState.revision(),mapOrder));
        assertThrows(IllegalArgumentException.class,()->begin(planned,content()));assertFalse(planned.trainingFrozen());assertEquals(1,planned.commands().size());
    }

    @Test void poolReconciliationPreservesKnownKnowledgeByIdentityAndRejectsUnknownMaps() throws Exception {
        var s=human();var input=content();var actual=input.setup().mapPool().stream().map(m->m.map().mapId().value()).toList();
        var oldMaps=new ArrayList<>(actual);Collections.reverse(oldMaps);
        var initial=DevelopmentState.initial(s.world(),s.seed(),oldMaps,s.developmentRules());
        var development=initial.withPlayers(s.world(),initial.players().stream().map(p->new PlayerDevelopment(p.id(),p.startAge(),p.startWeek(),p.targets(),List.of(10.,20.,30.,40.,50.,60.,70.),p.load(),p.morale())).toList());
        var modified=new SeasonState(s.world(),s.seed(),s.rules(),s.controlledClub(),s.week(),s.phase(),s.revision(),s.tournaments(),s.ranking(),s.activeMatch(),s.results(),s.commands(),s.finance(),s.trainingPlans(),development,s.developmentRules(),oldMaps,s.trainingOrders(),s.trainingWorld(),s.trainingCoaches(),s.trainingFrozen());
        var running=begin(modified,input);
        assertEquals(List.of(70.,60.,50.,40.,30.,20.,10.),running.development().players().getFirst().mapKnowledge());
        var unknown=new ArrayList<>(oldMaps);unknown.set(0,"old-only");
        var unknownDevelopment=new DevelopmentState(development.schemaVersion(),development.rulesHash(),development.worldSeed(),unknown,development.players());
        var unknownState=new SeasonState(s.world(),s.seed(),s.rules(),s.controlledClub(),s.week(),s.phase(),s.revision(),s.tournaments(),s.ranking(),s.activeMatch(),s.results(),s.commands(),s.finance(),s.trainingPlans(),unknownDevelopment,s.developmentRules(),unknown,s.trainingOrders(),s.trainingWorld(),s.trainingCoaches(),s.trainingFrozen());
        assertThrows(IllegalArgumentException.class,()->begin(unknownState,input));assertFalse(unknownState.trainingFrozen());
        assertEquals(development.players().getFirst().targets(),running.development().players().getFirst().targets());
        var next=finish(running);
        var reverse=input.setup();var reversed=new ArrayList<>(reverse.mapPool());Collections.reverse(reversed);
        var incompatible=input.withSetup(new FullMatchSetup(reverse.teamA(),reverse.teamB(),reversed,reverse.format()));
        assertThrows(IllegalArgumentException.class,()->begin(next,incompatible));
        assertEquals(actual,next.mapIds());assertEquals(running.trainingOrders(),next.trainingOrders());
    }

    @Test void failedBeginAndStaleOrConflictingOrdersDoNotFreezeOrChangePlanning() throws Exception {
        var s=human();var club=s.controlledClub().orElseThrow();var order=new WeeklyTrainingOrder(club,1,TrainingPlan.empty(1),List.of());
        var cmd=new SeasonCommand.SetTrainingOrder("order",s.revision(),order);var planned=SeasonCoordinator.apply(s,cmd);
        assertThrows(IllegalArgumentException.class,()->SeasonCoordinator.apply(planned,new SeasonCommand.SetTrainingOrder("stale",s.revision(),order)));
        assertThrows(IllegalArgumentException.class,()->SeasonCoordinator.apply(planned,new SeasonCommand.SetTrainingOrder("order",planned.revision(),order)));
        var stale=prepare(s,content());
        assertThrows(IllegalArgumentException.class,()->SeasonCoordinator.apply(planned,new SeasonCommand.BeginMatch("stale-start",planned.revision(),stale)));
        assertFalse(planned.trainingFrozen());assertTrue(planned.trainingWorld().isEmpty());assertEquals(List.of(order),planned.trainingOrders());
        var p=prepare(planned,content());var begin=new SeasonCommand.BeginMatch("start",planned.revision(),p);var running=SeasonCoordinator.apply(planned,begin);
        assertSame(running,SeasonCoordinator.apply(running,begin));
    }

    @Test void eliminatedClubKeepsItsFrozenOrderAndLineupChangesKeepTrainingWorld() throws Exception {
        var s=human();var input=content();var frozen=begin(s,input);var orders=frozen.trainingOrders();var world=frozen.trainingWorld();
        var current=finish(frozen);var club=s.controlledClub().orElseThrow();var roster=new ArrayList<>(current.world().club(club).activeRoster());Collections.reverse(roster);
        current=SeasonCoordinator.apply(current,new SeasonCommand.SetLineup("lineup",current.revision(),club,roster,roster.getFirst()));
        assertEquals(world,current.trainingWorld());assertEquals(orders,current.trainingOrders());
        while(current.phase()==SeasonPhase.MATCH_PENDING)current=finish(begin(current,input));
        assertEquals(orders,current.trainingOrders());assertEquals(8,current.trainingOrders().size());assertEquals(world,current.trainingWorld());
        var next=SeasonCoordinator.apply(current,new SeasonCommand.NextWeek("next",current.revision()));
        assertFalse(next.trainingFrozen());assertTrue(next.trainingWorld().isEmpty());assertEquals(orders,next.trainingOrders());
        var nextRunning=begin(next,input);assertEquals(16,nextRunning.trainingOrders().size());assertTrue(nextRunning.trainingOrders().stream().filter(o->o.absoluteWeek()==2).count()==8);
    }
}
