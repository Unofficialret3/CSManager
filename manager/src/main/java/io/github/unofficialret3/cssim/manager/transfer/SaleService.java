package io.github.unofficialret3.cssim.manager.transfer;
import io.github.unofficialret3.cssim.manager.career.CareerState;
import io.github.unofficialret3.cssim.manager.world.*;
import java.util.*;
/** Selling a player of the human club: which AI clubs would take him, and at what price. The price is the same value-based fee the AI clubs ask for their own players, so buying and selling follow one rule. */
public final class SaleService {
    /** Statics only. */
    private SaleService() { }
    /** What one club would pay and offer.
     * @param buyer the buying club
     * @param feeCents transfer fee the buyer pays
     * @param weeklyCents wage the buyer offers the player
     * @param weeks length of the new contract
     */
    public record Bid(ClubId buyer,long feeCents,long weeklyCents,int weeks) { }
    /** The clubs that would buy a player right now, best-ranked club first.
     * @param career current career
     * @param player player of the human club
     * @return bids; empty outside the transfer window, for a player the human club does not employ, or when no club can pay
     * @throws IllegalArgumentException if there is no controlled club
     */
    public static List<Bid> bids(CareerState career,CareerPlayerId player) {
        var season=career.season();var me=season.controlledClub().orElseThrow(()->new IllegalArgumentException("No club is controlled"));
        if(!season.transferWindowOpen()||!season.world().ownerOf(player).equals(Optional.of(me)))return List.of();
        long fee=AiRosterPlanner.askingFee(career,me,player);var rules=career.transfers().rules();int now=season.absoluteWeek();var out=new ArrayList<Bid>();
        for(var entry:season.ranking().ordered()) {
            var club=entry.club();if(club.equals(me))continue;
            long wage=OfferService.minimumWeeklyCents(career,season.world().player(player),club);
            var offer=new ContractOffer("preview-sale",club,player,wage,rules.defaultDurationWeeks(),Optional.of(me),fee,now,now+1,career.revision());
            if(OfferService.preview(career,offer).accepted())out.add(new Bid(club,fee,wage,rules.defaultDurationWeeks()));
        }
        return List.copyOf(out);
    }
}
