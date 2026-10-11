package io.github.unofficialret3.cssim.manager.view;

import io.github.unofficialret3.cssim.manager.data.PrototypeRulesJson;
import io.github.unofficialret3.cssim.manager.development.*;
import io.github.unofficialret3.cssim.manager.season.*;
import io.github.unofficialret3.cssim.manager.training.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DevelopmentViewTest {
    private static SeasonState initial() throws Exception {
        var s=SeasonState.initial(42,PrototypeRulesJson.bundled(),Optional.empty());
        return SeasonState.initial(42,s.rules(),Optional.of(s.world().clubs().getFirst().id()));
    }
    private static SeasonState withDevelopment(SeasonState s,DevelopmentState d,io.github.unofficialret3.cssim.manager.world.WorldState world) {
        return new SeasonState(world,s.seed(),s.rules(),s.controlledClub(),s.week(),s.phase(),s.revision(),s.tournaments(),s.ranking(),s.activeMatch(),s.results(),s.commands(),s.finance(),s.trainingPlans(),d,s.developmentRules(),s.mapIds(),s.trainingOrders(),s.trainingWorld(),s.trainingCoaches(),s.trainingFrozen());
    }
    @Test void ownProjectionPreservesPrecisionSeparatesReasonsAndFiltersPrivateData() throws Exception {
        var s=initial();var club=s.controlledClub().orElseThrow();
        var plan=new TrainingPlan(1,List.of(new TrainingAllocation(TrainingAllocation.Category.ATTRIBUTE,3),new TrainingAllocation(TrainingAllocation.Category.MAP_KNOWLEDGE,1),new TrainingAllocation(TrainingAllocation.Category.RECOVERY,1)));
        var orders=s.world().clubs().stream().map(c->WeeklyTrainingOrder.fromLegacy(c.id(),1,plan,s.world(),s.mapIds())).toList();
        // No-match close is genuine domain behavior, with no fabricated official results.
        var u=DevelopmentService.closeWeek(s.world(),s.development(),orders,List.of(),1,s.seed(),s.developmentRules(),List.of());
        var done=withDevelopment(s,u.development(),u.world());var v=DevelopmentView.of(done,club);
        assertEquals(5,v.players().size());assertEquals(1,v.weeks().size());assertFalse(v.mapMatchEffectActive());
        var week=v.weeks().getFirst();assertEquals(1,week.absoluteWeek());assertEquals(1,week.seasonIndex());assertEquals(1,week.weekInSeason());
        for(var p:week.players()) {
            assertTrue(s.world().club(club).activeRoster().contains(p.player()));assertEquals(0,p.seriesPlayed());
            assertEquals(0,p.before().load());assertEquals(2,p.after().load());assertEquals(51,p.after().morale());
            assertEquals(2,p.targets().size());assertTrue(p.targets().stream().allMatch(t->t.player().equals(p.player())));
            assertTrue(p.attributes().stream().allMatch(a->a.practice()==0));
            assertEquals(u.report().players().stream().filter(r->r.player().equals(p.player())).findFirst().orElseThrow().attributes(),p.attributes());
            assertEquals(done.world().player(p.player()).attributes(),p.after().attributes());
            assertEquals(done.development().player(p.player()).mapKnowledge(),p.after().mapKnowledge());
        }
        assertTrue(week.players().stream().flatMap(p->p.attributes().stream()).anyMatch(a->a.training()==0));
        assertTrue(week.players().stream().flatMap(p->p.attributes().stream()).anyMatch(a->a.training()>0&&a.training()!=Math.rint(a.training()*100)/100));
        assertEquals(v,RosterView.own(done,club).development().orElseThrow());
        assertThrows(UnsupportedOperationException.class,()->v.weeks().clear());
        var foreign=s.world().clubs().get(1).id();assertThrows(IllegalArgumentException.class,()->DevelopmentView.of(done,foreign));
        assertThrows(IllegalArgumentException.class,()->RosterView.own(done,foreign));assertTrue(RosterView.publicView(done,foreign).development().isEmpty());
        var headless=SeasonState.initial(42,s.rules(),Optional.empty());assertThrows(IllegalArgumentException.class,()->DevelopmentView.of(headless,club));
    }
    @Test void finiteBoundariesArePreservedAndNaNCannotEnterDomain() throws Exception {
        var s=initial();var id=s.world().club(s.controlledClub().orElseThrow()).activeRoster().getFirst();var old=s.development().player(id);
        assertThrows(IllegalArgumentException.class,()->new PlayerDevelopment(id,old.startAge(),1,old.targets(),old.mapKnowledge(),Double.NaN,50));
        assertThrows(IllegalArgumentException.class,()->new AttributeChange(TrainingTarget.AttributeKey.AIM,100,Double.NaN,0,0,100));
        var bounded=new PlayerDevelopment(id,old.startAge(),1,old.targets(),Collections.nCopies(7,100.0),100,0);
        var d=s.development().withPlayers(s.world(),s.development().players().stream().map(p->p.id().equals(id)?bounded:p).toList());
        var row=DevelopmentView.of(withDevelopment(s,d,s.world()),s.controlledClub().orElseThrow()).players().stream().filter(p->p.player().equals(id)).findFirst().orElseThrow();
        assertEquals(100,row.current().load());assertEquals(0,row.current().morale());assertEquals(Collections.nCopies(7,100.0),row.current().mapKnowledge());
    }
}
