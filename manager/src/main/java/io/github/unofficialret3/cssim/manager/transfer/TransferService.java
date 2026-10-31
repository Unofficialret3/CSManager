package io.github.unofficialret3.cssim.manager.transfer;
import io.github.unofficialret3.cssim.manager.career.CareerState;
import io.github.unofficialret3.cssim.manager.contracts.*;
import io.github.unofficialret3.cssim.manager.finance.FinanceService;
import io.github.unofficialret3.cssim.manager.season.SeasonPhase;
import io.github.unofficialret3.cssim.manager.world.RosterService;
import java.util.*;
/** Club-to-club transfers: validated consents and one atomic commit of fee, registration and contracts. */
public final class TransferService {
    /** Stateless service. */
    private TransferService() { }
    /** Records the selling club's or the player's consent; nothing but the flag changes.
     * @param career current career
     * @param offerId open club transfer
     * @param seller true for the selling club, false for the player
     * @return career with the consent recorded in the market state
     * @throws NullPointerException if an argument is null
     * @throws IllegalArgumentException if the market is closed, the offer is unknown or expired
     */
    public static CareerState accept(CareerState career,String offerId,boolean seller) {
        requireWindow(career);var agreement=career.transfers().agreement(offerId).orElseThrow(()->new IllegalArgumentException("No such open club transfer"));
        if(agreement.offer().expiresWeek()<=career.season().absoluteWeek())throw new IllegalArgumentException("Offer has expired");
        // In the large world an AI club agrees to a sale only on its own terms, whoever sends the command: the human club cannot force a consent below the asking fee.
        var offer=agreement.offer();var sellerClub=offer.seller().orElseThrow();
        if(seller&&career.season().rules().largeWorld()&&career.season().controlledClub().filter(sellerClub::equals).isEmpty()) {
            var refusal=AiRosterPlanner.refusalReason(career,sellerClub,offer.player(),offer.feeCents());
            if(refusal.isPresent())throw new IllegalArgumentException("The selling club does not agree: "+refusal.get());
        }
        // The human club cannot be made the seller of a player by someone else's offer: it has to be the buyer of its own offers.
        if(offer.buyer().equals(sellerClub))throw new IllegalArgumentException("A club cannot buy from itself");
        return career.withTransfers(career.transfers().accept(offerId,seller));
    }
    /** Commits a fully agreed transfer, or does nothing for one that was already completed.
     * Everything is validated against the current world, contracts and money before anything is published.
     * The revision is left unchanged; the caller publishes the result in its own revision step.
     * @param career current career
     * @param offerId club transfer with both consents
     * @return career after the single atomic change, or the same instance for an already completed transfer
     * @throws NullPointerException if an argument is null
     * @throws IllegalArgumentException if the market is closed, a consent is missing, the offer is stale or any rule fails; nothing changes
     */
    public static CareerState commit(CareerState career,String offerId) {
        if(career.transfers().history().stream().anyMatch(h->h.offerId().equals(offerId)&&h.accepted()))return career;
        requireWindow(career);
        var agreement=career.transfers().agreement(offerId).orElseThrow(()->new IllegalArgumentException("No such open club transfer"));
        if(!agreement.ready())throw new IllegalArgumentException("Both the selling club and the player must agree first");
        var offer=agreement.offer();var season=career.season();int now=season.absoluteWeek();
        if(offer.expiresWeek()<=now)throw new IllegalArgumentException("Offer has expired");
        var verdict=OfferService.preview(career,offer);if(!verdict.accepted())throw new IllegalArgumentException("Transfer rejected: "+verdict.reason());
        var seller=offer.seller().orElseThrow();
        var sellerClub=season.world().club(seller);
        if(sellerClub.activeRoster().contains(offer.player())) {
            // The human club must cover the slot itself; an AI club may sell a lineup player if it keeps at least four registered players, and its repair round fills the slot.
            if(season.controlledClub().equals(Optional.of(seller)))throw new IllegalArgumentException("The selling club must replace the player in its lineup first");
            if(sellerClub.registeredRoster().size()<5)throw new IllegalArgumentException("The selling club has too few players to sell one from its lineup");
        }
        int start=OfferService.startWeek(career,offer);
        var world=RosterService.register(RosterService.unregisterForRepair(season.world(),seller,offer.player()),offer.buyer(),offer.player());
        var contracts=ContractService.terminate(season.contracts(),offer.player(),seller,start);
        contracts=ContractService.sign(contracts,new PlayerContract("contract-"+offer.id(),offer.player(),offer.buyer(),start,start+offer.durationWeeks(),offer.weeklyCents()));
        var finance=FinanceService.bookTransfer(season.finance(),offer.buyer(),seller,offer.feeCents(),offer.id(),now);
        var remaining=new ArrayList<ContractOffer>();var outcomes=new ArrayList<OfferOutcome>();
        outcomes.add(new OfferOutcome(offer.id(),true,"accepted",now));
        for(var other:career.transfers().open()) {
            if(other.id().equals(offer.id()))continue;
            if(other.player().equals(offer.player()))outcomes.add(new OfferOutcome(other.id(),false,"player signed elsewhere",now));else remaining.add(other);
        }
        return career.withSeasonInPlace(season.withMarketInPlace(world,contracts,finance)).withTransfers(career.transfers().withOpen(remaining,outcomes));
    }
    /** Cancels every unfinished club transfer when the window closes.
     * @param career current career
     * @param absoluteWeek week of the closing
     * @return career without open club transfers, each explained in the history
     */
    public static CareerState closeWindow(CareerState career,int absoluteWeek) {
        var remaining=new ArrayList<ContractOffer>();var outcomes=new ArrayList<OfferOutcome>();
        for(var o:career.transfers().open())if(o.seller().isPresent())outcomes.add(new OfferOutcome(o.id(),false,"window closed",absoluteWeek));else remaining.add(o);
        return outcomes.isEmpty()?career:career.withTransfers(career.transfers().withOpen(remaining,outcomes));
    }
    /** Club transfers exist only between seasons, with no series running and no debt decision open. */
    private static void requireWindow(CareerState career) {
        if(!career.season().transferWindowOpen())throw new IllegalArgumentException("Club transfers are only possible in the transfer window");
    }
}
