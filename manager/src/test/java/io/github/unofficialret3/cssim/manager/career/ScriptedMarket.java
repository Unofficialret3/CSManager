package io.github.unofficialret3.cssim.manager.career;
import io.github.unofficialret3.cssim.batch.*;
import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.manager.data.*;
import io.github.unofficialret3.cssim.manager.transfer.*;
import io.github.unofficialret3.cssim.manager.world.*;
import java.util.*;
/** Named acceptance scenario on the FUNDED test card: one renewal, one free-agent signing, one coach and one club transfer in the first window. */
public final class ScriptedMarket {
    private ScriptedMarket() { }
    /** Shortened real-engine format, as in the other manager integration tests; no outcome is ever manufactured.
     * @return content with a 3-map series of one short round per map
     * @throws Exception if the diagnostic pool cannot be loaded
     */
    public static MatchInputs shortInputs() throws Exception {
        var i=MatchInputs.load("diagnostic",3);var s=i.setup();return i.withSetup(new FullMatchSetup(s.teamA(),s.teamB(),s.mapPool(),new MatchFormat(3,1,1,120,500_000)));
    }
    /** Loads the funded test card from the test resources.
     * @return rules with 1,000,000.00 € opening cash per club; everything else as bundled
     * @throws Exception if the resource is unreadable
     */
    public static PrototypeRules fundedCard() throws Exception {
        try(var in=ScriptedMarket.class.getResourceAsStream("/funded-test-card-v1.json")) { return PrototypeRulesJson.read(new String(in.readAllBytes(),java.nio.charset.StandardCharsets.UTF_8)); }
    }
    /** The large-world card with every club's opening cash and budget multiplied, so that a lifecycle test is not decided by the economy.
     * @param factor multiplier of the opening cash and its three budget pots
     * @return rules whose finance section is richer; everything else as bundled
     * @throws Exception if the bundled card is unreadable
     */
    public static PrototypeRules fundedWorld(int factor) throws Exception {
        var b=PrototypeRulesJson.bundledWorld();var f=b.finance();
        var rich=new io.github.unofficialret3.cssim.manager.finance.FinanceRules(f.startCash()*factor,f.weeklyWage(),f.regularWinner(),f.regularFinalist(),f.regularSemifinalist(),f.majorWinner(),f.majorFinalist(),f.majorSemifinalist(),
            f.allocTransfers()*factor,f.allocSalaries()*factor,f.allocOperations()*factor,f.loanPayout(),f.loanMaxOutstanding(),f.loanFeeBasisPoints(),f.loanTermWeeks());
        return new PrototypeRules(b.schemaVersion(),b.generatorVersion(),b.teams(),b.weeks(),b.bestOf(),b.initialRating(),b.rankingK(),b.rankingScale(),rich,b.world());
    }
    /** The scripted window actions; later windows only run the AI.
     * @param career career in the first transfer window
     * @return career after the scripted legal commands
     */
    public static CareerState firstWindow(CareerState career) {
        if(career.clock().seasonIndex()!=1)return career;
        var world=career.season().world();var seller=new ClubId("club-02");var buyer=new ClubId("club-01");
        var sold=world.club(seller).activeRoster().get(1);var fa1=new CareerPlayerId("free-agent-01");var fa2=new CareerPlayerId("free-agent-02");
        var c=career;
        c=submit(c,"hook-renew",seller,sold,OfferService.minimumWeeklyCents(world.player(sold))+10_000,8);
        c=submit(c,"hook-fa-cover",seller,fa2,OfferService.minimumWeeklyCents(world.player(fa2)),8);
        c=submit(c,"hook-fa-buyer",new ClubId("club-03"),fa1,OfferService.minimumWeeklyCents(world.player(fa1)),8);
        c=CareerCoordinator.apply(c,new CareerCommand.ResolveOffers("hook-resolve",c.revision()));
        var order=new ArrayList<>(c.season().world().club(seller).activeRoster());order.set(1,fa2);
        c=CareerCoordinator.apply(c,new CareerCommand.SetActiveRoster("hook-cover",c.revision(),seller,order,c.season().world().club(seller).designatedIgl()));
        c=CareerCoordinator.apply(c,new CareerCommand.SignCoach("hook-coach",c.revision(),buyer,"coach-2",75_000,8));
        int now=c.season().absoluteWeek();
        var transfer=new ContractOffer("hook-transfer",buyer,sold,OfferService.minimumWeeklyCents(world.player(sold))+20_000,8,Optional.of(seller),250_000,now,now+1,c.revision());
        c=CareerCoordinator.apply(c,new CareerCommand.SubmitOffer("hook-transfer-submit",c.revision(),transfer));
        c=CareerCoordinator.apply(c,new CareerCommand.AcceptSale("hook-sale",c.revision(),"hook-transfer"));
        c=CareerCoordinator.apply(c,new CareerCommand.AcceptPlayerTerms("hook-terms",c.revision(),"hook-transfer"));
        return CareerCoordinator.apply(c,new CareerCommand.CompleteTransfer("hook-complete",c.revision(),"hook-transfer"));
    }
    /** Builds and submits one free-agent or renewal offer at the current revision. */
    private static CareerState submit(CareerState c,String id,ClubId buyer,CareerPlayerId player,long wage,int weeks) {
        int now=c.season().absoluteWeek();var offer=new ContractOffer(id,buyer,player,wage,weeks,Optional.empty(),0,now,now+1,c.revision());
        return CareerCoordinator.apply(c,new CareerCommand.SubmitOffer("submit-"+id,c.revision(),offer));
    }
}
