package io.github.unofficialret3.cssim.viewer;

import io.github.unofficialret3.cssim.engine.core.Disposition.DispositionAxis;
import io.github.unofficialret3.cssim.manager.data.PrototypeRulesJson;
import io.github.unofficialret3.cssim.manager.development.DevelopmentRulesJson;
import io.github.unofficialret3.cssim.manager.season.*;
import io.github.unofficialret3.cssim.manager.training.*;
import io.github.unofficialret3.cssim.manager.training.TrainingTarget.*;
import io.github.unofficialret3.cssim.manager.tournament.TournamentState.Placement;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class TrainingDevelopmentControllerTest {
    private static ManagerController controller() throws Exception {
        var content=ManagerControllerTest.content();var rules=PrototypeRulesJson.bundled();var human=SeasonState.initial(42,rules,Optional.empty()).world().clubs().getFirst().id();
        return new ManagerController(SeasonState.initial(42,rules,Optional.of(human),false,DevelopmentRulesJson.bundled(),content.setup().mapPool().stream().map(m->m.map().mapId().value()).toList()),content);
    }
    private static WeeklyTrainingOrder order(ManagerController c) {
        var s=c.state();var human=s.controlledClub().orElseThrow();var targets=new ArrayList<TrainingTarget>();
        for(var id:s.world().club(human).activeRoster()) {targets.add(new AttributeTarget(id,AttributeKey.COMPOSURE));targets.add(new DispositionTarget(id,DispositionAxis.INDEPENDENCE,0.75));targets.add(new MapTarget(id,s.mapIds().get(2)));}
        return new WeeklyTrainingOrder(human,s.week(),new TrainingPlan(s.week(),List.of(new TrainingAllocation(TrainingAllocation.Category.ATTRIBUTE,2),new TrainingAllocation(TrainingAllocation.Category.DISPOSITION,1),new TrainingAllocation(TrainingAllocation.Category.MAP_KNOWLEDGE,1),new TrainingAllocation(TrainingAllocation.Category.RECOVERY,1))),targets);
    }
    @Test void fiveSlotsKeepTargetsAndRejectedOrFrozenEditsChangeNothing() throws Exception {
        var c=controller();assertTrue(c.trainingEditable());var order=order(c);c.setTrainingOrder(order);
        assertEquals(order,c.state().trainingOrders().getFirst());assertEquals(5,order.allocation().total());var before=c.state();
        assertTrue(assertThrows(IllegalArgumentException.class,()->c.setTrainingOrder(new WeeklyTrainingOrder(order.club(),1,order.allocation(),List.of()))).getMessage().contains("Missing"));assertSame(before,c.state());
        var tactics=new WeeklyTrainingOrder(order.club(),1,new TrainingPlan(1,List.of(new TrainingAllocation(TrainingAllocation.Category.TACTICS,1))),List.of());
        assertTrue(assertThrows(IllegalArgumentException.class,()->c.setTrainingOrder(tactics)).getMessage().contains("Tactics"));
        var foreign=new WeeklyTrainingOrder(c.state().world().clubs().get(1).id(),1,TrainingPlan.empty(1),List.of());assertThrows(IllegalArgumentException.class,()->c.setTrainingOrder(foreign));
        assertThrows(IllegalArgumentException.class,()->new DispositionTarget(order.targets().getFirst().player(),DispositionAxis.AGGRESSION,Double.NaN));
        c.startFixture(c.state().nextFixture().orElseThrow().id(),MatchMode.INSTANT);assertFalse(c.trainingEditable());var frozen=c.state();
        assertThrows(IllegalArgumentException.class,()->c.setTrainingOrder(order));assertSame(frozen,c.state());
        ManagerControllerTest.drain(c.active().orElseThrow().session());c.complete();assertEquals(SeasonPhase.MATCH_PENDING,c.state().phase());assertFalse(c.trainingEditable());
        assertThrows(IllegalArgumentException.class,()->c.setTrainingOrder(order));
    }
    @Test void recoveryAndUnusedSlotsCanReplaceTargetsAndInvalidMapsReject() throws Exception {
        var c=controller();var chosen=order(c);c.setTrainingOrder(chosen);
        var invalid=new ArrayList<TrainingTarget>(chosen.targets());var t=(MapTarget)invalid.get(2);invalid.set(2,new MapTarget(t.player(),"outside-pool"));var before=c.state();
        assertThrows(IllegalArgumentException.class,()->c.setTrainingOrder(new WeeklyTrainingOrder(chosen.club(),1,chosen.allocation(),invalid)));assertSame(before,c.state());
        assertThrows(IllegalArgumentException.class,()->new TrainingPlan(1,List.of(new TrainingAllocation(TrainingAllocation.Category.ATTRIBUTE,5),new TrainingAllocation(TrainingAllocation.Category.RECOVERY,1))));
        var recovery=new WeeklyTrainingOrder(chosen.club(),1,new TrainingPlan(1,List.of(new TrainingAllocation(TrainingAllocation.Category.RECOVERY,2))),List.of());c.setTrainingOrder(recovery);
        assertEquals(2,c.state().trainingOrders().getFirst().allocation().total());assertTrue(c.state().trainingOrders().getFirst().targets().isEmpty());
        c.setTrainingOrder(new WeeklyTrainingOrder(chosen.club(),1,TrainingPlan.empty(1),List.of()));assertEquals(0,c.state().trainingOrders().getFirst().allocation().total());
    }
    @Test void genuineMonthShowsWeekFourAndQuarterfinalLoserPractice() throws Exception {
        var c=controller();
        for(int week=1;week<=4;week++) {
            c.setTrainingOrder(order(c));
            while(c.state().phase()==SeasonPhase.MATCH_PENDING) {var live=c.startFixture(c.state().nextFixture().orElseThrow().id(),MatchMode.INSTANT);ManagerControllerTest.drain(live.session());c.complete();}
            var v=c.development();assertEquals(week,v.weeks().size());assertEquals(week,v.weeks().getLast().weekInSeason());assertEquals(5,v.weeks().getLast().players().size());
            for(var p:v.weeks().getLast().players()) {assertEquals(3,p.targets().size());assertTrue(p.after().mapKnowledge().get(2)>p.before().mapKnowledge().get(2));assertEquals(0,p.attributes().getFirst().training());}
            if(week<4){c.nextWeek();assertTrue(c.trainingEditable());}
        }
        assertEquals(SeasonPhase.SEASON_FINISHED,c.state().phase());assertFalse(c.trainingEditable());assertEquals(4,c.roster().development().orElseThrow().weeks().size());
        // Authorization fixture selects a genuine loser; it never fabricates series or development.
        var s=c.state();var loser=s.currentTournament().seeding().stream().filter(id->s.currentTournament().placements().get(id)==Placement.QUARTERFINALIST).findFirst().orElseThrow();
        var own=new SeasonState(s.world(),s.seed(),s.rules(),Optional.of(loser),s.week(),s.phase(),s.revision(),s.tournaments(),s.ranking(),s.activeMatch(),s.results(),s.commands(),s.finance(),List.of(),s.development(),s.developmentRules(),s.mapIds(),s.trainingOrders(),s.trainingWorld(),s.trainingCoaches(),s.trainingFrozen());
        var view=io.github.unofficialret3.cssim.manager.view.DevelopmentView.of(own,loser);
        assertTrue(view.weeks().getLast().players().stream().allMatch(p->p.seriesPlayed()==1));assertTrue(view.weeks().getLast().players().stream().flatMap(p->p.attributes().stream()).anyMatch(a->a.practice()>0));
        assertTrue(view.players().stream().allMatch(p->!p.seasonBefore().equals(p.current())));
    }
}
