package io.github.unofficialret3.cssim.manager.world;
import io.github.unofficialret3.cssim.engine.core.Attributes;
import io.github.unofficialret3.cssim.manager.career.*;
import io.github.unofficialret3.cssim.manager.contracts.*;
import io.github.unofficialret3.cssim.manager.data.PrototypeRulesJson;
import io.github.unofficialret3.cssim.manager.development.*;
import io.github.unofficialret3.cssim.manager.season.*;
import io.github.unofficialret3.cssim.manager.transfer.*;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
class ProspectLifecycleTest {
    static final List<String> MAPS=List.of("Map1","Map2","Map3","Map4","Map5","Map6","Map7");
    static CareerState fresh() throws Exception { return CareerState.initial(42,PrototypeRulesJson.bundled(),Optional.empty(),DevelopmentRulesJson.bundled(),MAPS); }
    static CareerPlayer aged(CareerPlayer p,int age) { return new CareerPlayer(p.id(),p.name(),age,p.attributes(),p.disposition(),p.personality(),p.iglProfile()); }
    /** Rebuilds the first season around changed players, keeping contracts, finance and development membership consistent. */
    static CareerState withPlayer(CareerState c,CareerPlayerId id,int age) {
        var s=c.season();var players=new ArrayList<CareerPlayer>();for(var p:s.world().players())players.add(p.id().equals(id)?aged(p,age):p);
        return new CareerState(s.withMarketInPlace(new WorldState(s.world().clubs(),players),s.contracts(),s.finance()),c.archive(),c.commands(),c.transfers());
    }
    /** The first forty players rendered the way they were before names existed ("Player n"), so the frozen hash still pins their skills, ages and character. */
    static String beforeNames(WorldState w) {
        var parts=new java.util.ArrayList<String>();int n=1;
        for(var p:w.players().subList(0,40))parts.add("CareerPlayer[id="+p.id()+", name=Player "+(n++)+", age="+p.age()+", attributes="+p.attributes()+", disposition="+p.disposition()+", personality="+p.personality()+", iglProfile="+p.iglProfile()+"]");
        return parts.toString();
    }
    @Test void theOriginalFortyPlayersAreUnchangedAndTwelveFreeAgentsAreAppended() throws Exception {
        var w=WorldGenerator.generate(42,PrototypeRulesJson.bundled());
        assertEquals(52,w.players().size());assertEquals(-1558325225,beforeNames(w).hashCode(),"season-one generation is frozen: skills, ages and character are exactly what they were before names existed");
        assertEquals(1738941063,beforeNames(WorldGenerator.generate(7,PrototypeRulesJson.bundled())).hashCode());
        var free=w.players().subList(40,52);assertEquals("free-agent-01",free.getFirst().id().value());assertEquals("free-agent-12",free.getLast().id().value());
        assertTrue(free.stream().allMatch(p->w.ownerOf(p.id()).isEmpty()));assertEquals(24,TransferRulesJson.bundled().freeAgentPool());
        assertEquals(w,WorldGenerator.generate(42,PrototypeRulesJson.bundled()));
        var taken=new java.util.LinkedHashSet<String>();w.players().subList(0,40).forEach(p->taken.add(p.name().toLowerCase(java.util.Locale.ROOT)));
        assertEquals(free,ProspectGenerator.freeAgents(42,12,taken));assertNotEquals(free,ProspectGenerator.freeAgents(43,12));
    }
    @Test void prospectsAreSixteenToTwentyWithStableSeasonIdentities() {
        var batch=ProspectGenerator.generate(42,2,4);
        assertEquals(List.of("prospect-s2-1","prospect-s2-2","prospect-s2-3","prospect-s2-4"),batch.stream().map(p->p.id().value()).toList());
        assertTrue(batch.stream().allMatch(p->p.age()>=16&&p.age()<=20));assertEquals(batch,ProspectGenerator.generate(42,2,4));
        assertNotEquals(batch.getFirst().attributes(),ProspectGenerator.generate(42,3,4).getFirst().attributes());
        assertEquals(batch.subList(0,2),ProspectGenerator.generate(42,2,2),"a smaller batch is a prefix");
    }
    @Test void aWindowAddsFourProspectsExactlyOnceWithOneDevelopmentEntryEach() throws Exception {
        var c=fresh();var opened=WindowService.openWindow(c,4);
        assertEquals(64,opened.season().world().players().size());assertEquals(64,opened.season().development().players().size());
        var id=new CareerPlayerId("prospect-s1-1");var dev=opened.season().development().player(id);
        assertEquals(5,dev.startWeek(),"development starts when the prospect first exists");assertEquals(opened.season().world().player(id).age(),dev.ageAt(5));
        assertEquals(1,opened.season().development().players().stream().filter(p->p.id().equals(id)).count());
        assertTrue(opened.season().world().ownerOf(id).isEmpty());
        assertEquals(opened,WindowService.openWindow(opened,4),"repeating the same window creates no duplicate");
    }
    @Test void aFortyYearOldRetiresOnlyInTheWindowAndLeavesAVisibleRepairSlot() throws Exception {
        var base=fresh();var club=base.season().world().clubs().getFirst();var igl=club.designatedIgl();var c=withPlayer(base,igl,40);
        assertTrue(c.season().world().ownerOf(igl).isPresent());assertEquals(Optional.empty(),c.archivedPlayer(igl));
        var w=WindowService.openWindow(c,4);
        assertEquals(Optional.empty(),w.season().world().ownerOf(igl));assertTrue(w.season().world().club(club.id()).activeRoster().contains(igl),"stale slot stays visible");
        assertTrue(w.archivedPlayer(igl).isPresent());assertEquals(igl,w.season().world().player(igl).id(),"identity is never deleted");
        assertTrue(w.season().contracts().ended().stream().anyMatch(x->x.player().equals(igl)));assertTrue(w.season().contracts().active().stream().noneMatch(x->x.player().equals(igl)));
        assertFalse(w.rosterReady(club.id()),"the caller must be replaced before the next season");
        assertEquals(c.season().development().player(igl).startAge(),w.season().development().player(igl).startAge(),"history is kept");
        assertEquals(c.season().world().club(club.id()).registeredRoster().size()-1,w.season().world().club(club.id()).registeredRoster().size());
        var thirtyNine=WindowService.openWindow(withPlayer(base,igl,39),4);assertEquals(Optional.empty(),thirtyNine.archivedPlayer(igl));
    }
    @Test void aFreeAgentLeavesTheMarketAfterFiftyTwoContractlessWeeksAndANewContractResetsTheClock() throws Exception {
        var c=fresh();var fa=new CareerPlayerId("free-agent-01");
        assertEquals(1,c.freeSinceWeek(fa));
        assertEquals(Optional.empty(),WindowService.openWindow(c,51).archivedPlayer(fa),"51 free weeks are not enough");
        assertTrue(WindowService.openWindow(c,52).archivedPlayer(fa).isPresent());
        // A contract that ended in week 30 restarts the clock there.
        var s=c.season();var contracts=ContractService.sign(s.contracts(),new PlayerContract("old",fa,s.world().clubs().getFirst().id(),1,30,100_000));
        var world=RosterService.register(s.world(),s.world().clubs().getFirst().id(),fa);
        var signed=new CareerState(s.withMarketInPlace(world,contracts,s.finance()),c.archive(),c.commands(),c.transfers());
        assertThrows(IllegalArgumentException.class,()->signed.freeSinceWeek(fa),"someone under contract is not free");
        var club=s.world().clubs().getFirst().id();
        var freed=new CareerState(s.withMarketInPlace(RosterService.unregisterForRepair(world,club,fa),ContractService.terminate(contracts,fa,club,30),s.finance()),c.archive(),c.commands(),c.transfers());
        assertEquals(30,freed.freeSinceWeek(fa));assertEquals(Optional.empty(),WindowService.openWindow(freed,80).archivedPlayer(fa));assertTrue(WindowService.openWindow(freed,81).archivedPlayer(fa).isPresent());
    }
    @Test void aRetiredCareerIsNeverOfferedAContractAgain() throws Exception {
        var w=WindowService.openWindow(withPlayer(fresh(),new CareerPlayerId("free-agent-01"),40),4);var fa=new CareerPlayerId("free-agent-01");
        var offer=new ContractOffer("o",w.season().world().clubs().getFirst().id(),fa,500_000,8,Optional.empty(),0,w.season().absoluteWeek(),w.season().absoluteWeek()+1,w.revision());
        assertFalse(OfferService.preview(w,offer).accepted());assertEquals("player left the market",OfferService.preview(w,offer).reason());
    }
}
