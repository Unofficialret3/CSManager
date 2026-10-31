package io.github.unofficialret3.cssim.manager.career;
import io.github.unofficialret3.cssim.manager.management.*;
import io.github.unofficialret3.cssim.engine.data.*;
import io.github.unofficialret3.cssim.manager.persistence.*;
import io.github.unofficialret3.cssim.manager.view.*;
import io.github.unofficialret3.cssim.manager.world.*;
import org.junit.jupiter.api.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
public class ManagementServiceTest {
    static final ClubId ME=new ClubId("club-25");
    static CareerState start() throws Exception { return LargeWorldCareerTest.start(Optional.of(ME)); }
    static CareerPlayerId stranger(CareerState c) {
        return c.season().world().players().stream().map(p->p.id()).filter(id->c.season().world().ownerOf(id).filter(o->!o.equals(ME)).isPresent()).findFirst().orElseThrow();
    }
    @Test void aCareerWithoutAClubHasNoScouting() throws Exception {
        var noClub=LargeWorldCareerTest.start(Optional.empty());
        assertFalse(ManagementService.available(noClub));assertFalse(ScoutingView.of(noClub).available());
        assertThrows(IllegalArgumentException.class,()->ManagementService.upgrade(noClub));
    }
    @Test void anOrderCostsMoneyNarrowsTheEstimateEachWeekAndEndsAtTheFloor() throws Exception {
        var c=start();var p=stranger(c);var rules=ManagementService.rules(c);
        assertEquals(rules.startMargin(),ManagementService.marginOf(c,p));
        var second=c.season().world().players().stream().map(x->x.id()).filter(id->!id.equals(p)&&c.season().world().ownerOf(id).filter(o->!o.equals(ME)).isPresent()).findFirst().orElseThrow();
        assertThrows(IllegalArgumentException.class,()->ManagementService.order(ManagementService.order(c,p),second),"level 0 has one slot");
        long cash0=c.season().finance().ledger(ME).cash();
        var up=ManagementService.upgrade(c);
        assertEquals(1,up.management().level());assertEquals(cash0-rules.levelCostCents().get(0),up.season().finance().ledger(ME).cash());
        var ordered=ManagementService.order(up,p);
        assertEquals(1,ordered.management().orders().size());
        assertThrows(IllegalArgumentException.class,()->ManagementService.order(ordered,p),"one order per player");
        var week=ManagementService.advance(ordered);
        assertEquals(rules.startMargin()-rules.stepPerWeekByLevel().get(1),ManagementService.marginOf(week,p));
        var now=week;int guard=0;
        while(!now.management().orders().isEmpty()&&guard++<20)now=ManagementService.advance(now);
        assertEquals(rules.floorMarginByLevel().get(1),ManagementService.marginOf(now,p));
        assertTrue(now.management().reports().getFirst().complete());
        var done=now;assertThrows(IllegalArgumentException.class,()->ManagementService.order(done,p),"nothing left to learn at this level");
    }
    @Test void ownPlayersCannotBeScoutedAndCancelKeepsWhatWasLearned() throws Exception {
        var c=ManagementService.upgrade(start());var mine=c.season().world().players().stream().map(p->p.id()).filter(id->c.season().world().ownerOf(id).equals(Optional.of(ME))).findFirst().orElseThrow();
        assertThrows(IllegalArgumentException.class,()->ManagementService.order(c,mine));
        var p=stranger(c);var o=ManagementService.advance(ManagementService.order(c,p));var cancelled=ManagementService.cancel(o,p);
        assertTrue(cancelled.management().orders().isEmpty());assertEquals(ManagementService.marginOf(o,p),ManagementService.marginOf(cancelled,p));
        assertThrows(IllegalArgumentException.class,()->ManagementService.cancel(cancelled,p));
    }
    @Test void theStateRoundTripsAndTheViewsShowIt() throws Exception {
        var c=ManagementService.upgrade(start());var p=stranger(c);
        var o=ManagementService.advance(ManagementService.order(c,p));
        var m=ManagementCodec.decode(JsonParser.parse(JsonWriter.write(ManagementCodec.encode(o.management()))));
        assertEquals(o.management(),m);
        var inbox=InboxView.of(o,ME);assertTrue(inbox.items().stream().anyMatch(i->i.category().equals("SCOUTING")));assertTrue(inbox.items().stream().anyMatch(i->i.category().equals("RANKING")));
        assertTrue(ScoutingView.of(o).reports().stream().anyMatch(r->r.player().equals(p)));
    }
    @Test void theCoordinatorAppliesTheCommandsOnceAndInTheWeeklyHook() throws Exception {
        var c=start();
        var up=CareerCoordinator.apply(c,new CareerCommand.UpgradeScouting("u1",c.revision()));
        assertEquals(1,up.management().level());
        assertSame(up,CareerCoordinator.apply(up,new CareerCommand.UpgradeScouting("u1",c.revision())),"a repeated id is idempotent");
        assertThrows(IllegalArgumentException.class,()->CareerCoordinator.apply(up,new CareerCommand.UpgradeScouting("u2",c.revision())),"stale revision");
        var p=stranger(up);var ordered=CareerCoordinator.apply(up,new CareerCommand.OrderScouting("o1",up.revision(),p));
        var next=LargeWorldCareerTest.nextWeek(ordered);
        assertTrue(ManagementService.marginOf(next,p)<ManagementService.rules(next).startMargin(),"NextWeek lets the order work");
    }
    @Test void theRuleCardIsFrozenAtTheFirstDecisionAndSurvivesASaveEvenIfTheBundledFileChanges() throws Exception {
        var c=start();assertNull(c.management().frozen(),"nothing decided yet: the bundled card applies");
        var up=ManagementService.upgrade(c);assertNotNull(up.management().frozen());assertEquals(ManagementRules.bundled(),up.management().frozen());
        var wire=JsonParser.parse(JsonWriter.write(ManagementCodec.encode(up.management())));
        var back=ManagementCodec.decode(wire);assertEquals(up.management(),back);
        // a card that differs from the bundled one stays the career's card
        var other=ManagementRules.read(ManagementRules.bundled().write().replace("\"orderCostCents\":5000000","\"orderCostCents\":9000000"));
        var frozenOther=new ManagementState(0,List.of(),List.of(),0,other);
        var career=c.withManagement(frozenOther);
        assertEquals(9_000_000,ManagementService.rules(career).orderCostCents());
        var dec=ManagementCodec.decode(JsonParser.parse(JsonWriter.write(ManagementCodec.encode(frozenOther))));
        assertEquals(9_000_000,dec.rules().orderCostCents(),"the frozen card is what is saved, not the bundled one");
        assertTrue(ManagementCodec.decode(JsonParser.parse(JsonWriter.write(ManagementCodec.encode(ManagementState.initial())))).isInitial());
    }
}
