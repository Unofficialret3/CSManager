package io.github.unofficialret3.cssim.manager.training;
import io.github.unofficialret3.cssim.manager.data.PrototypeRulesJson;
import io.github.unofficialret3.cssim.manager.season.*;
import io.github.unofficialret3.cssim.manager.training.TrainingAllocation.Category;
import io.github.unofficialret3.cssim.manager.view.RosterView;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
class TrainingPlanTest {
    @Test void oversizedAllocationsCannotOverflowTheClubSlotBudget() {
        assertThrows(IllegalArgumentException.class, () -> new TrainingPlan(1, List.of(
                new TrainingAllocation(Category.ATTRIBUTE, Integer.MAX_VALUE),
                new TrainingAllocation(Category.RECOVERY, Integer.MAX_VALUE))));
    }
    @Test void planAllowsZeroToFiveSlotsAcrossDistinctCategories() {
        assertEquals(0,TrainingPlan.empty(1).total());
        var plan=new TrainingPlan(2,List.of(new TrainingAllocation(Category.ATTRIBUTE,2),new TrainingAllocation(Category.RECOVERY,3)));
        assertEquals(5,plan.total());assertEquals(2,plan.slotsFor(Category.ATTRIBUTE));assertEquals(0,plan.slotsFor(Category.TACTICS));
        assertThrows(IllegalArgumentException.class,()->new TrainingPlan(2,List.of(new TrainingAllocation(Category.ATTRIBUTE,3),new TrainingAllocation(Category.RECOVERY,3))));
        assertThrows(IllegalArgumentException.class,()->new TrainingPlan(2,List.of(new TrainingAllocation(Category.ATTRIBUTE,1),new TrainingAllocation(Category.ATTRIBUTE,1))));
        assertThrows(IllegalArgumentException.class,()->new TrainingAllocation(Category.TACTICS,0));
        assertThrows(IllegalArgumentException.class,()->TrainingPlan.empty(27));assertEquals(5,TrainingPlan.empty(5).week(),"the large-world season has 26 weeks");
    }
    @Test void planIsFixedBeforeTheFirstSeriesAndOnlyForTheCurrentWeek() throws Exception {
        var rules=PrototypeRulesJson.bundled();var probe=SeasonState.initial(4,rules,Optional.empty());var human=probe.world().clubs().get(0).id();
        var s=SeasonState.initial(4,rules,Optional.of(human));var plan=new TrainingPlan(1,List.of(new TrainingAllocation(Category.TACTICS,2)));
        var planned=SeasonCoordinator.apply(s,new SeasonCommand.SetTraining("t1",s.revision(),plan));
        assertEquals(Optional.of(plan),planned.trainingPlan(1));
        var changed=SeasonCoordinator.apply(planned,new SeasonCommand.SetTraining("t2",planned.revision(),TrainingPlan.empty(1)));
        assertEquals(Optional.of(TrainingPlan.empty(1)),changed.trainingPlan(1));assertEquals(1,changed.trainingPlans().size());
        assertThrows(IllegalArgumentException.class,()->SeasonCoordinator.apply(s,new SeasonCommand.SetTraining("t3",s.revision(),TrainingPlan.empty(2))));
        var noHuman=SeasonState.initial(4,rules,Optional.empty());
        assertThrows(IllegalArgumentException.class,()->SeasonCoordinator.apply(noHuman,new SeasonCommand.SetTraining("t4",noHuman.revision(),plan)));
    }
    @Test void lineupKeepsTheSamePlayersAndIsValidated() throws Exception {
        var rules=PrototypeRulesJson.bundled();var probe=SeasonState.initial(4,rules,Optional.empty());var human=probe.world().clubs().get(0).id();
        var s=SeasonState.initial(4,rules,Optional.of(human));var roster=new ArrayList<>(s.world().club(human).activeRoster());Collections.reverse(roster);
        var moved=SeasonCoordinator.apply(s,new SeasonCommand.SetLineup("l1",s.revision(),human,roster,roster.get(2)));
        assertEquals(roster,moved.world().club(human).activeRoster());assertEquals(roster.get(2),moved.world().club(human).designatedIgl());
        assertEquals(roster.get(2),RosterView.own(moved,human).players().stream().filter(RosterView.Line::igl).findFirst().orElseThrow().id());
        var foreign=probe.world().club(probe.world().clubs().get(1).id()).activeRoster().get(0);
        var bad=new ArrayList<>(roster);bad.set(0,foreign);
        assertThrows(IllegalArgumentException.class,()->SeasonCoordinator.apply(s,new SeasonCommand.SetLineup("l2",s.revision(),human,bad,foreign)));
        assertThrows(IllegalArgumentException.class,()->SeasonCoordinator.apply(s,new SeasonCommand.SetLineup("l3",s.revision(),probe.world().clubs().get(1).id(),probe.world().clubs().get(1).activeRoster(),probe.world().clubs().get(1).designatedIgl())));
    }
    @Test void opponentsExposeNamesButNoHiddenSkills() throws Exception {
        var rules=PrototypeRulesJson.bundled();var probe=SeasonState.initial(4,rules,Optional.empty());var human=probe.world().clubs().get(0).id();
        var s=SeasonState.initial(4,rules,Optional.of(human));var other=s.world().clubs().get(1).id();
        assertTrue(RosterView.publicView(s,other).players().stream().allMatch(l->l.attributes()==null&&l.disposition()==null&&l.age()==null));
        assertThrows(IllegalArgumentException.class,()->RosterView.own(s,other));
        assertTrue(RosterView.own(s,human).players().stream().allMatch(l->l.attributes()!=null));
    }
}
