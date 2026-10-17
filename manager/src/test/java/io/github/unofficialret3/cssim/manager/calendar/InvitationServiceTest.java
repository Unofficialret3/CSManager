package io.github.unofficialret3.cssim.manager.calendar;
import io.github.unofficialret3.cssim.manager.data.*;
import io.github.unofficialret3.cssim.manager.ranking.*;
import io.github.unofficialret3.cssim.manager.tournament.*;
import io.github.unofficialret3.cssim.manager.tournament.TournamentState.Kind;
import io.github.unofficialret3.cssim.manager.world.ClubId;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
class InvitationServiceTest {
    static WorldRules rules() throws Exception { return PrototypeRulesJson.bundledWorld().world().orElseThrow(); }
    static ClubId c(int i) { return new ClubId(String.format("club-%02d",i)); }
    static RankingTable ranking() throws Exception {
        var clubs=new ArrayList<ClubId>();for(int i=1;i<=50;i++)clubs.add(c(i));
        return RankingTable.spread(clubs,new RankingRules(1000,60,400,1000,true),100);
    }
    static int tier(int club) { return (club-1)/10; }
    static ScheduledTournament std(int tier) throws Exception { return new ScheduledTournament(5,Kind.STANDARD,tier,rules().tierBlocks().get(tier)); }
    @Test void aMiddleTierStandardEventTakesNineOrTenOwnClubsOneGuestFromAboveAndTheRestFromBelow() throws Exception {
        for(long seed=1;seed<=40;seed++) {
            var t=InvitationService.invite(std(2),1,ranking(),rules(),Set.of(),seed);
            assertEquals(12,t.seeding().size());
            long own=t.seeding().stream().filter(x->tier(Integer.parseInt(x.value().substring(5)))==2).count();
            long above=t.seeding().stream().filter(x->tier(Integer.parseInt(x.value().substring(5)))==1).count();
            long below=t.seeding().stream().filter(x->tier(Integer.parseInt(x.value().substring(5)))==3).count();
            assertTrue(own==9||own==10,"own "+own);assertEquals(1,above);assertEquals(12-own-1,below);assertTrue(below>=1&&below<=2);
        }
    }
    @Test void theTopTierTakesTwoGuestsFromBelowAndTheBottomTierTwoFromAbove() throws Exception {
        var s=InvitationService.invite(std(0),1,ranking(),rules(),Set.of(),3);
        assertEquals(10,s.seeding().stream().filter(x->tier(Integer.parseInt(x.value().substring(5)))==0).count());assertEquals(2,s.seeding().stream().filter(x->tier(Integer.parseInt(x.value().substring(5)))==1).count());
        var b=InvitationService.invite(std(4),1,ranking(),rules(),Set.of(),3);
        assertEquals(10,b.seeding().stream().filter(x->tier(Integer.parseInt(x.value().substring(5)))==4).count());assertEquals(2,b.seeding().stream().filter(x->tier(Integer.parseInt(x.value().substring(5)))==3).count());
    }
    @Test void guestsAreAlwaysInvitedAndTheFieldIsSeededByRankingAndReproducible() throws Exception {
        var a=InvitationService.invite(std(1),1,ranking(),rules(),Set.of(),9);var b=InvitationService.invite(std(1),1,ranking(),rules(),Set.of(),9);
        assertEquals(a,b);assertNotEquals(a.seeding(),InvitationService.invite(std(1),1,ranking(),rules(),Set.of(),10).seeding(),"another planning seed draws another field");
        var order=ranking().ordered().stream().map(RankingEntry::club).toList();
        for(int i=1;i<a.seeding().size();i++)assertTrue(order.indexOf(a.seeding().get(i-1))<order.indexOf(a.seeding().get(i)),"seed order follows the ranking");
        assertTrue(a.seeding().stream().anyMatch(x->tier(Integer.parseInt(x.value().substring(5)))==0),"a guest from S");assertTrue(a.seeding().stream().anyMatch(x->tier(Integer.parseInt(x.value().substring(5)))==2),"a guest from Tier 2");
        assertEquals(Kind.STANDARD,a.kind());assertEquals(1,a.tier());assertEquals(5,a.week());assertEquals(1,a.block());assertEquals("s1/w05-std-t1",a.id().value());
    }
    @Test void clubsBookedInAnOverlappingBlockAreSkippedAndTheShortageIsFilledFromTheNearestTiers() throws Exception {
        var busy=new HashSet<ClubId>();for(int i=11;i<=20;i++)busy.add(c(i));
        var t=InvitationService.invite(std(1),1,ranking(),rules(),busy,4);
        assertEquals(12,t.seeding().size());assertTrue(t.seeding().stream().noneMatch(busy::contains));
        assertTrue(t.seeding().stream().allMatch(x->!busy.contains(x)));
        var tooBusy=new HashSet<ClubId>();for(int i=1;i<=45;i++)tooBusy.add(c(i));
        assertThrows(IllegalStateException.class,()->InvitationService.invite(std(1),1,ranking(),rules(),tooBusy,4));
    }
    @Test void sixteenAndTwentyFourTeamEventsTakeTheHostTierPlusNeighbours() throws Exception {
        var big16=InvitationService.invite(new ScheduledTournament(7,Kind.BIG16,0,0),1,ranking(),rules(),Set.of(),2);
        assertEquals(16,big16.seeding().size());assertEquals(10,big16.seeding().stream().filter(x->tier(Integer.parseInt(x.value().substring(5)))==0).count());assertEquals(6,big16.seeding().stream().filter(x->tier(Integer.parseInt(x.value().substring(5)))==1).count());
        var big24=InvitationService.invite(new ScheduledTournament(11,Kind.BIG24,0,0),1,ranking(),rules(),Set.of(),2);
        assertEquals(24,big24.seeding().size());assertEquals(10,big24.seeding().stream().filter(x->tier(Integer.parseInt(x.value().substring(5)))==0).count());
        assertEquals(10,big24.seeding().stream().filter(x->tier(Integer.parseInt(x.value().substring(5)))==1).count(),"all of Tier 1");assertEquals(4,big24.seeding().stream().filter(x->tier(Integer.parseInt(x.value().substring(5)))==2).count());
        var lower=InvitationService.invite(new ScheduledTournament(8,Kind.BIG24,3,1),1,ranking(),rules(),Set.of(),2);
        assertEquals(10,lower.seeding().stream().filter(x->tier(Integer.parseInt(x.value().substring(5)))==3).count());assertEquals(7,lower.seeding().stream().filter(x->tier(Integer.parseInt(x.value().substring(5)))==2).count());assertEquals(7,lower.seeding().stream().filter(x->tier(Integer.parseInt(x.value().substring(5)))==4).count());
    }
    @Test void theMajorTakesRanksOneToThirtyTwoInRankingOrder() throws Exception {
        var m=InvitationService.invite(new ScheduledTournament(24,Kind.MAJOR,-1,0),1,ranking(),rules(),Set.of(),5);
        var expected=new ArrayList<ClubId>();for(int i=1;i<=32;i++)expected.add(c(i));assertEquals(expected,m.seeding());
    }
    @Test void aDeclinedInvitationIsReplacedInsideTheSameTierFirstAndInheritsTheSeedSlot() throws Exception {
        TournamentState t=null;
        for(long seed=1;seed<100&&t==null;seed++) { var x=InvitationService.invite(std(2),1,ranking(),rules(),Set.of(),seed);if(x.seeding().stream().filter(c->tier(Integer.parseInt(c.value().substring(5)))==2).count()==9)t=x; }
        assertNotNull(t,"some seed invites only nine of the ten clubs of the host tier");
        var own=t.seeding().stream().filter(x->tier(Integer.parseInt(x.value().substring(5)))==2).toList();var decliner=own.getFirst();int slot=t.seeding().indexOf(decliner);
        var r=InvitationService.decline(t,decliner,ranking(),rules(),Set.of());
        assertEquals(12,r.seeding().size());assertFalse(r.seeding().contains(decliner));assertEquals(List.of(decliner),r.declined());
        var replacement=r.seeding().get(slot);assertFalse(t.seeding().contains(replacement));assertEquals(2,tier(Integer.parseInt(replacement.value().substring(5))),"same tier while the tier has uninvited clubs");
        for(int i=0;i<12;i++)if(i!=slot)assertEquals(t.seeding().get(i),r.seeding().get(i));
        var again=InvitationService.decline(r,replacement,ranking(),rules(),Set.of());assertFalse(again.seeding().contains(decliner),"a decliner is never invited again");assertEquals(2,again.declined().size());
    }
    @Test void whenTheTierIsExhaustedTheReplacementComesFromTheNextLowerTier() throws Exception {
        var t=InvitationService.invite(new ScheduledTournament(8,Kind.BIG16,1,1),1,ranking(),rules(),Set.of(),6);
        var tier1=t.seeding().stream().filter(x->tier(Integer.parseInt(x.value().substring(5)))==1).toList();assertEquals(10,tier1.size(),"the whole host tier is invited");
        var r=InvitationService.decline(t,tier1.getFirst(),ranking(),rules(),Set.of());
        var replacement=r.seeding().get(t.seeding().indexOf(tier1.getFirst()));assertEquals(2,tier(Integer.parseInt(replacement.value().substring(5))),"the next lower tier");
    }
    @Test void aStartedTournamentOrAnUninvitedClubCannotDecline() throws Exception {
        var t=InvitationService.invite(std(0),1,ranking(),rules(),Set.of(),1);
        assertThrows(IllegalArgumentException.class,()->InvitationService.decline(t,c(50),ranking(),rules(),Set.of()));
        var f=t.nextFixture().orElseThrow();var started=t.recordWinner(f.id(),f.clubA().get());
        assertThrows(IllegalStateException.class,()->InvitationService.decline(started,t.seeding().getFirst(),ranking(),rules(),Set.of()));
    }
}
