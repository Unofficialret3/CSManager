package io.github.unofficialret3.cssim.manager.calendar;
import io.github.unofficialret3.cssim.manager.ranking.*;
import io.github.unofficialret3.cssim.manager.world.ClubId;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
class TiersTest {
    @Test void tiersAreConsecutiveBlocksOfTheCurrentRankingAndFollowItImmediately() throws Exception {
        var rules=InvitationServiceTest.rules();var table=InvitationServiceTest.ranking();
        assertEquals(0,Tiers.tierOf(table,rules,InvitationServiceTest.c(1)));assertEquals(0,Tiers.tierOf(table,rules,InvitationServiceTest.c(10)));assertEquals(1,Tiers.tierOf(table,rules,InvitationServiceTest.c(11)));assertEquals(4,Tiers.tierOf(table,rules,InvitationServiceTest.c(50)));
        assertEquals(10,Tiers.clubsOf(table,rules,3).size());assertEquals(InvitationServiceTest.c(31),Tiers.clubsOf(table,rules,3).getFirst());
        // club 11 beats club 10 many times: it climbs into S once it passes the tenth place
        var t=table;
        for(int i=0;i<40;i++)t=t.apply(new io.github.unofficialret3.cssim.manager.tournament.FixtureId("x"+i),InvitationServiceTest.c(11),InvitationServiceTest.c(10)).table();
        assertEquals(0,Tiers.tierOf(t,rules,InvitationServiceTest.c(11)),"tiers follow the ranking right away");assertTrue(Tiers.tierOf(t,rules,InvitationServiceTest.c(10))>=1,"the loser drops out of S");
        assertThrows(IllegalArgumentException.class,()->Tiers.clubsOf(table,rules,5));assertThrows(IllegalArgumentException.class,()->Tiers.tierOf(table,rules,new ClubId("nobody")));
        assertEquals("S",Tiers.name(0));assertEquals("Tier 3",Tiers.name(3));
    }
}
