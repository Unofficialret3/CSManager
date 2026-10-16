package io.github.unofficialret3.cssim.manager.contracts;
import io.github.unofficialret3.cssim.engine.data.*;
import io.github.unofficialret3.cssim.manager.career.*;
import io.github.unofficialret3.cssim.manager.data.PrototypeRulesJson;
import io.github.unofficialret3.cssim.manager.development.DevelopmentRulesJson;
import io.github.unofficialret3.cssim.manager.finance.LedgerEntry;
import io.github.unofficialret3.cssim.manager.persistence.*;
import io.github.unofficialret3.cssim.manager.ranking.*;
import io.github.unofficialret3.cssim.manager.tournament.FixtureId;
import io.github.unofficialret3.cssim.manager.view.OfficeView;
import io.github.unofficialret3.cssim.manager.world.ClubId;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
class SponsorServiceTest {
    static final List<String> MAPS=List.of("Map1","Map2","Map3","Map4","Map5","Map6","Map7");
    static ClubId club(int n) { return new ClubId(String.format("club-%02d",n)); }
    static List<ClubId> clubs() { var l=new ArrayList<ClubId>();for(int i=1;i<=8;i++)l.add(club(i));return l; }
    @Test void theRuleCardRoundTripsAndFreezesTheProposal() {
        var r=EconomyRules.bundled();assertEquals(650_000,r.topCents());assertEquals(500_000,r.midCents());assertEquals(350_000,r.lowCents());assertEquals(8,r.sponsorWeeks());assertEquals(2,r.rebootCapitalFactor());
        assertEquals(r,EconomyRules.read(r.write()));assertEquals(r.contentHash(),EconomyRules.read(r.write()).contentHash());
        assertThrows(IllegalArgumentException.class,()->EconomyRules.read(r.write().replace("\"topCents\":650000","\"topCents\":1")),"tiers must be ordered");
        assertThrows(IllegalArgumentException.class,()->EconomyRules.read(r.write().replaceFirst("\\{","{\"x\":1,")));
        assertEquals(650_000,r.tierCents(15));assertEquals(500_000,r.tierCents(45));assertEquals(350_000,r.tierCents(65));
    }
    @Test void equalRatingsShareTheAverageRankAndGetTheMiddleTier() {
        var table=RankingTable.initial(clubs(),new RankingRules(1000,24,400));var tenths=SponsorService.rankTenths(table);
        assertTrue(tenths.values().stream().allMatch(t->t==45),"eight tied clubs: average position 4.5");
        var signed=SponsorService.refresh(new ContractState(List.of(),List.of()),clubs(),table,1,EconomyRules.bundled());
        assertEquals(8,signed.sponsors().size());assertTrue(signed.sponsors().stream().allMatch(s->s.weeklyCents()==500_000&&s.startWeek()==1&&s.endWeek()==9));
        assertSame(signed,SponsorService.refresh(signed,clubs(),table,1,EconomyRules.bundled()),"nothing to do the second time");
    }
    @Test void aClubThatFallsFarBelowItsSigningRankGetsANewSponsorAtTheNextSeasonStart() {
        var table=RankingTable.initial(clubs(),new RankingRules(1000,24,400));var first=SponsorService.refresh(new ContractState(List.of(),List.of()),clubs(),table,1,EconomyRules.bundled());
        // club-01 loses seven series to everybody in turn: its rating falls to the bottom, the winners rise.
        int n=0;for(int i=2;i<=8;i++)for(int k=0;k<3;k++)table=table.apply(new FixtureId("f"+(n++)),club(i),club(1)).table();
        var tenths=SponsorService.rankTenths(table);assertEquals(80,tenths.get(club(1)),"last place");
        var later=SponsorService.refresh(first,clubs(),table,5,EconomyRules.bundled());
        var current=later.sponsors().stream().filter(s->s.club().equals(club(1))&&s.effectiveAt(5)).findFirst().orElseThrow();
        assertEquals(350_000,current.weeklyCents());assertEquals(5,current.startWeek());assertEquals(80,current.signedRankTenths());
        assertTrue(later.endedSponsors().stream().anyMatch(s->s.club().equals(club(1))&&s.endWeek()==5),"the old contract ended where the new one began");
        assertEquals(1,later.sponsors().stream().filter(s->s.club().equals(club(1))&&s.effectiveAt(5)).count(),"one sponsor per club and week");
    }
    @Test void aCareerBooksSponsorIncomeEveryWeekOnceAndTheOfficePreviewSeesIt() throws Exception {
        var c=CareerState.initial(42,PrototypeRulesJson.bundled(),Optional.of(club(1)),DevelopmentRulesJson.bundled(),MAPS);var s=c.season();
        assertEquals(8,s.contracts().sponsors().size());
        var week1=s.finance().ledger(club(1)).entries().stream().filter(e->e.kind()==LedgerEntry.Kind.SPONSOR).toList();
        assertEquals(1,week1.size());assertEquals(500_000,week1.getFirst().amount());assertEquals("sponsor-w1-sponsor-club-01-w1",week1.getFirst().id());
        assertEquals(3_000_000-500_000+500_000,s.finance().ledger(club(1)).cash(),"start cash minus the week's wages plus the sponsor");
        var view=OfficeView.of(s,club(1));assertEquals(0,view.upcomingTotal(),"next week's wages and sponsor cancel exactly at the legacy wage");
        assertTrue(view.upcoming().stream().anyMatch(e->e.kind()==LedgerEntry.Kind.SPONSOR&&e.amount()==500_000));
        var again=io.github.unofficialret3.cssim.manager.finance.FinanceService.openWeek(s.finance(),1,s.controlledClub(),s.rules().finance());assertEquals(s.finance(),again,"repeating the opening books nothing");
    }
    @Test void aSponsorFreeCareerStaysExactlyAsBefore() throws Exception {
        var c=CareerState.initial(42,PrototypeRulesJson.bundled(),Optional.empty(),DevelopmentRulesJson.bundled(),MAPS,EconomyRules.none());
        assertTrue(c.season().contracts().sponsors().isEmpty());assertEquals(2_500_000,c.season().finance().ledger(club(1)).cash());
    }
    @Test void sponsorsSurviveSavingAndOldDocumentsWithoutThemStillLoad() throws Exception {
        var c=CareerState.initial(42,PrototypeRulesJson.bundled(),Optional.empty(),DevelopmentRulesJson.bundled(),MAPS);
        var image=CareerCodec.split(c);assertTrue(image.hot().contains("\"sponsors\""));assertTrue(image.hot().contains("\"economy\""));
        var base=ScriptedMarket.shortInputs();
        // The fixture content has its own map names, so load against a career built for it.
        var maps=base.setup().mapPool().stream().map(m->m.map().mapId().value()).toList();
        var real=CareerState.initial(42,PrototypeRulesJson.bundled(),Optional.empty(),DevelopmentRulesJson.bundled(),maps);
        var joined=CareerCodec.join(CareerCodec.split(real),base);assertEquals(real.season().contracts(),joined.season().contracts());assertEquals(real.season().finance(),joined.season().finance());assertEquals(real.season().economy(),joined.season().economy());
        // A document written before sponsors existed has none of the new keys and loads as a sponsor-free career.
        var legacy=CareerState.initial(42,PrototypeRulesJson.bundled(),Optional.empty(),DevelopmentRulesJson.bundled(),maps,EconomyRules.none());
        var hot=CareerCodec.split(legacy).hot().replace(",\"sponsors\":[],\"endedSponsors\":[]","").replaceFirst("\"economy\":\\{[^}]*\\},","").replace("\"income\":[],","");
        var old=new CareerImage(hot,CareerCodec.split(legacy).ledger(),List.of(),CareerCodec.split(legacy).ranking(),List.of(),CareerCodec.split(legacy).journal(),List.of());
        var loaded=CareerCodec.join(old,base);assertTrue(loaded.season().contracts().sponsors().isEmpty());assertEquals(EconomyRules.none(),loaded.season().economy());
    }
}
