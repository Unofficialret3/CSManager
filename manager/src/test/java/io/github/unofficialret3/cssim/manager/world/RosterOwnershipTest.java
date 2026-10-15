package io.github.unofficialret3.cssim.manager.world;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
class RosterOwnershipTest {
    /** Eight clubs with five starters each (players 1-40) plus twelve free agents (41-52). */
    static WorldState market() {
        var players=new ArrayList<CareerPlayer>();var clubs=new ArrayList<Club>();
        for(int c=0;c<8;c++) {
            var ids=new ArrayList<CareerPlayerId>();
            for(int j=1;j<=5;j++){var p=WorldStateTest.player(c*5+j);players.add(p);ids.add(p.id());}
            clubs.add(new Club(new ClubId("club-"+(c+1)),"Club "+c,ids,ids.getFirst()));
        }
        for(int n=41;n<=52;n++)players.add(WorldStateTest.player(n));
        return new WorldState(clubs,players);
    }
    static CareerPlayerId id(int n) { return new CareerPlayerId("player-"+n); }
    static ClubId club(int n) { return new ClubId("club-"+n); }
    @Test void aWorldAcceptsMoreThanFortyKnownPlayersAndTwelveFreeAgents() {
        var world=market();assertEquals(52,world.players().size());
        assertEquals(Optional.of(club(1)),world.ownerOf(id(1)));assertEquals(Optional.empty(),world.ownerOf(id(41)));
        assertEquals(Optional.of(club(8)),world.ownerOf(id(40)));
        assertThrows(IllegalArgumentException.class,()->new WorldState(world.clubs(),world.players().subList(0,39)));
    }
    @Test void everyRegisteredPlayerBelongsToAtMostOneClubAndMustBeKnown() {
        var world=market();var one=world.club(club(1));
        var dup=new ArrayList<>(world.clubs());var second=dup.get(1);
        dup.set(1,new Club(second.id(),second.name(),second.activeRoster(),second.designatedIgl(),List.of(id(6),id(7),id(8),id(9),id(10),id(1))));
        assertThrows(IllegalArgumentException.class,()->new WorldState(dup,world.players()));
        var unknown=new ArrayList<>(world.clubs());unknown.set(0,new Club(one.id(),one.name(),one.activeRoster(),one.designatedIgl(),List.of(id(1),id(2),id(3),id(4),id(5),new CareerPlayerId("ghost"))));
        assertThrows(IllegalArgumentException.class,()->new WorldState(unknown,world.players()));
        var ghostActive=new ArrayList<>(world.clubs());ghostActive.set(0,new Club(one.id(),one.name(),List.of(id(1),id(2),id(3),id(4),new CareerPlayerId("ghost")),id(1),one.activeRoster()));
        assertThrows(IllegalArgumentException.class,()->new WorldState(ghostActive,world.players()));
    }
    @Test void aClubRegistersAtMostSevenDistinctPlayersAndRepairStatesMayHaveFewer() {
        var five=List.of(id(1),id(2),id(3),id(4),id(5));
        assertEquals(five,new Club(club(1),"C",five,id(1)).registeredRoster(),"legacy constructor registers the starters");
        assertThrows(IllegalArgumentException.class,()->new Club(club(1),"C",five,id(1),List.of(id(1),id(2),id(3),id(4),id(5),id(6),id(7),id(8))));
        assertThrows(IllegalArgumentException.class,()->new Club(club(1),"C",five,id(1),List.of(id(1),id(1))));
        assertEquals(4,new Club(club(1),"C",five,id(1),List.of(id(1),id(2),id(3),id(4))).registeredRoster().size(),"a stale active slot is a visible repair place");
        assertEquals(7,new Club(club(1),"C",five,id(1),List.of(id(1),id(2),id(3),id(4),id(5),id(6),id(7))).registeredRoster().size());
    }
    @Test void aFreeAgentCanBeRegisteredOnceAndNeverTwice() {
        var world=RosterService.register(market(),club(1),id(41));
        assertEquals(Optional.of(club(1)),world.ownerOf(id(41)));assertEquals(6,world.club(club(1)).registeredRoster().size());
        assertEquals(List.of(id(1),id(2),id(3),id(4),id(5)),world.club(club(1)).activeRoster(),"the signing starts on the bench");
        assertThrows(IllegalArgumentException.class,()->RosterService.register(world,club(2),id(41)));
        assertThrows(IllegalArgumentException.class,()->RosterService.register(world,club(2),id(1)));
        assertThrows(IllegalArgumentException.class,()->RosterService.register(world,club(2),new CareerPlayerId("ghost")));
    }
    @Test void anEighthRegistrantIsRejected() {
        var world=market();world=RosterService.register(world,club(1),id(41));world=RosterService.register(world,club(1),id(42));
        assertEquals(7,world.club(club(1)).registeredRoster().size());var full=world;
        assertThrows(IllegalArgumentException.class,()->RosterService.register(full,club(1),id(43)));
    }
    @Test void activatingABenchPlayerKeepsTheDisplacedPlayerRegistered() {
        var world=RosterService.register(market(),club(1),id(41));
        world=RosterService.setActive(world,club(1),List.of(id(41),id(2),id(3),id(4),id(5)),id(41));
        var club=world.club(club(1));assertEquals(id(41),club.activeRoster().getFirst());assertEquals(id(41),club.designatedIgl());
        assertTrue(club.registeredRoster().contains(id(1)),"displaced starter remains on the bench");assertEquals(Optional.of(club(1)),world.ownerOf(id(1)));
        var w=world;
        assertThrows(IllegalArgumentException.class,()->RosterService.setActive(w,club(1),List.of(id(42),id(2),id(3),id(4),id(5)),id(2)),"unregistered free agent");
        assertThrows(IllegalArgumentException.class,()->RosterService.setActive(w,club(1),List.of(id(41),id(41),id(3),id(4),id(5)),id(3)),"duplicate");
        assertThrows(IllegalArgumentException.class,()->RosterService.setActive(w,club(1),List.of(id(41),id(2),id(3),id(4),id(5)),id(1)),"caller must be active");
        assertThrows(IllegalArgumentException.class,()->RosterService.setActive(w,club(1),List.of(id(6),id(2),id(3),id(4),id(5)),id(2)),"other club's player");
    }
    @Test void releasingAnActivePlayerNeedsAReplacementFirst() {
        var world=RosterService.register(market(),club(1),id(41));
        assertThrows(IllegalArgumentException.class,()->RosterService.release(market(),club(1),id(1)));
        var released=RosterService.release(world,club(1),id(41));
        assertEquals(Optional.empty(),released.ownerOf(id(41)));assertEquals(52,released.players().size(),"identity is never deleted");
        assertThrows(IllegalArgumentException.class,()->RosterService.release(released,club(1),id(41)),"no longer registered");
        var swapped=RosterService.setActive(world,club(1),List.of(id(41),id(2),id(3),id(4),id(5)),id(41));
        assertEquals(Optional.empty(),RosterService.release(swapped,club(1),id(1)).ownerOf(id(1)));
    }
    @Test void contractExpiryRemovesRegistrationButKeepsTheVisibleRepairSlot() {
        var world=RosterService.unregisterForRepair(market(),club(1),id(1));
        assertEquals(Optional.empty(),world.ownerOf(id(1)));assertEquals(id(1),world.club(club(1)).activeRoster().getFirst());
        assertEquals(List.of(id(1)),RosterService.ineligibleActive(world,club(1)));assertEquals(List.of(),RosterService.ineligibleActive(market(),club(1)));
    }
    @Test void theLegacyLineupPathStillKeepsThePlayerSetAndTheBench() {
        var world=RosterService.register(market(),club(1),id(41));var old=world.club(club(1));
        var reordered=world.withClub(new Club(old.id(),old.name(),List.of(id(2),id(1),id(3),id(4),id(5)),id(2),old.registeredRoster()));
        assertEquals(id(2),reordered.club(club(1)).activeRoster().getFirst());
        assertThrows(IllegalArgumentException.class,()->world.withClub(new Club(old.id(),old.name(),List.of(id(41),id(2),id(3),id(4),id(5)),id(41),old.registeredRoster())));
        assertThrows(IllegalArgumentException.class,()->world.withClub(new Club(old.id(),old.name(),old.activeRoster(),old.designatedIgl())),"registration may not change here");
    }
}
