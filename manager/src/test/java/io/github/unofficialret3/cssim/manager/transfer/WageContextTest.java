package io.github.unofficialret3.cssim.manager.transfer;
import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.igl.IglProfile;
import io.github.unofficialret3.cssim.engine.tactics.TacticArchetype;
import io.github.unofficialret3.cssim.manager.career.*;
import io.github.unofficialret3.cssim.manager.data.PrototypeRulesJson;
import io.github.unofficialret3.cssim.manager.season.Trophy;
import io.github.unofficialret3.cssim.manager.tournament.TournamentId;
import io.github.unofficialret3.cssim.manager.world.*;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
class WageContextTest {
    static CareerPlayer player(double skill) {
        return new CareerPlayer(new CareerPlayerId("p"),"P",25,new Attributes(skill,skill,skill,skill,skill,skill,skill,skill,skill,skill),new Disposition(0,0,0),new Personality(50,50,50),new IglProfile(List.of(TacticArchetype.values()),0,0.5,0.5));
    }
    static TransferRules world() throws Exception { return TransferRulesJson.bundledWorld(); }
    @Test void theWorldCardAsksMoreForTitlesAndLessFromTheBestClub() throws Exception {
        var r=world();var p=player(66);long base=OfferService.minimumWeeklyCents(p,r);
        long mid=OfferService.minimumWeeklyCents(p,r,0,25,51);assertEquals(Math.round(base*(1-0.1+0.25*25/50.0)),mid,2,"the club factor runs linearly from -10 % (best) to +15 % (worst)");
        long best=OfferService.minimumWeeklyCents(p,r,0,0,50),worst=OfferService.minimumWeeklyCents(p,r,0,49,50);
        assertEquals(Math.round(base*0.9),best,1,"a good team attracts players: ten percent less");assertEquals(Math.round(base*1.15),worst,1,"a weak team pays fifteen percent more");
        long prev=0;for(int pos=0;pos<50;pos++) { long w=OfferService.minimumWeeklyCents(p,r,0,pos,50);assertTrue(w>=prev,"the wage grows as the club's rank falls");prev=w; }
        long one=OfferService.minimumWeeklyCents(p,r,1,25,51),three=OfferService.minimumWeeklyCents(p,r,3,25,51);
        assertEquals(Math.round(mid*1.04),one,1);assertEquals(Math.round(mid*1.12),three,1);
        assertEquals(OfferService.minimumWeeklyCents(p,r,10,25,51),OfferService.minimumWeeklyCents(p,r,99,25,51),"the title bonus is capped at ten points");
        assertEquals(Math.round(mid*1.4),OfferService.minimumWeeklyCents(p,r,10,25,51),1);
    }
    @Test void aProvenPlayerOfAWeakClubIsTheMostExpensiveCombination() throws Exception {
        var r=world();var p=player(70);
        assertTrue(OfferService.minimumWeeklyCents(p,r,10,49,50)>OfferService.minimumWeeklyCents(p,r,10,0,50));
        assertTrue(OfferService.minimumWeeklyCents(p,r,10,0,50)>OfferService.minimumWeeklyCents(p,r,0,0,50));
    }
    @Test void theLegacyCardIsNeverAffected() throws Exception {
        var r=TransferRulesJson.bundled();var p=player(66);assertFalse(r.wageDependsOnContext());
        assertEquals(OfferService.minimumWeeklyCents(p,r),OfferService.minimumWeeklyCents(p,r,10,0,8));
    }
    @Test void theCardRoundTripsAndLegacyCardsKeepTheirHash() throws Exception {
        var r=world();assertEquals(r,TransferRulesJson.read(TransferRulesJson.write(r)));
        assertFalse(TransferRulesJson.write(TransferRulesJson.bundled()).contains("wage"),"the legacy card is written without the new keys");
        assertThrows(IllegalArgumentException.class,()->new TransferRules(1,8,4,52,4,20,4,1,1,1,7,1,60,110,300,0,0));
        assertThrows(IllegalArgumentException.class,()->new TransferRules(1,8,4,52,4,20,4,1,1,1,7,1,60,110,40,100,0));
    }
    @Test void aCareerAsksTheClubAwareWageAndThePreviewEnforcesIt() throws Exception {
        var content=ScriptedMarket.shortInputs();var maps=content.setup().mapPool().stream().map(m->m.map().mapId().value()).toList();
        var c=CareerState.initial(5,ScriptedMarket.fundedWorld(40),Optional.empty(),io.github.unofficialret3.cssim.manager.development.DevelopmentRulesJson.bundled(),maps);
        var order=c.season().ranking().ordered();var top=order.getFirst().club();var bottom=order.getLast().club();
        var fa=c.season().world().players().stream().filter(x->c.season().world().ownerOf(x.id()).isEmpty()).findFirst().orElseThrow();
        long forTop=OfferService.minimumWeeklyCents(c,fa,top),forBottom=OfferService.minimumWeeklyCents(c,fa,bottom);assertTrue(forTop<forBottom);
        int now=c.season().absoluteWeek();
        var low=new ContractOffer("o1",top,fa.id(),forTop-1,8,Optional.empty(),0,now,now+1,c.revision());
        assertFalse(OfferService.preview(c,low).accepted());assertTrue(OfferService.preview(c,low).reason().contains("minimum"));
        var fine=new ContractOffer("o2",top,fa.id(),forTop,8,Optional.empty(),0,now,now+1,c.revision());assertTrue(OfferService.preview(c,fine).accepted(),OfferService.preview(c,fine).reason());
        // The same wage that the top club may pay is too little for the bottom club.
        var tooLittle=new ContractOffer("o3",bottom,fa.id(),forTop,8,Optional.empty(),0,now,now+1,c.revision());assertFalse(OfferService.preview(c,tooLittle).accepted());
        var proven=c.withTrophies(List.of(new Trophy(fa.id(),new TournamentId("s1/major"),1,3),new Trophy(fa.id(),new TournamentId("s1/w05-std-t0"),1,1)));
        assertTrue(OfferService.minimumWeeklyCents(proven,fa,top)>forTop,"a player with titles asks more");
        assertEquals(Math.round(forTop*1.16),OfferService.minimumWeeklyCents(proven,fa,top),1);
    }
    @Test void startingContractsFollowTheSameCurve() throws Exception {
        var content=ScriptedMarket.shortInputs();var maps=content.setup().mapPool().stream().map(m->m.map().mapId().value()).toList();
        var c=CareerState.initial(5,ScriptedMarket.fundedWorld(40),Optional.empty(),io.github.unofficialret3.cssim.manager.development.DevelopmentRulesJson.bundled(),maps);
        var s=c.season();var top=s.ranking().ordered().getFirst().club();var p=s.world().club(top).registeredRoster().getFirst();
        long wage=s.contracts().active().stream().filter(k->k.player().equals(p)).findFirst().orElseThrow().weeklyCents();
        assertEquals(OfferService.minimumWeeklyCents(c,s.world().player(p),top),wage,"the opening wage is the asked wage of that club at its starting rank");
    }
}
