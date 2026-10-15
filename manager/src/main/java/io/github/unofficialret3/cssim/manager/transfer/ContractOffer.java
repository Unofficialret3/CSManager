package io.github.unofficialret3.cssim.manager.transfer;
import io.github.unofficialret3.cssim.manager.world.*;
import java.util.*;
/** A club's proposal to employ a player; it is neither a contract nor a payment until accepted.
 * @param id stable offer identity
 * @param buyer offering club
 * @param player target career
 * @param weeklyCents proposed wage per week in cents
 * @param durationWeeks proposed contract length in weeks
 * @param seller current employer of a transfer target, empty for free agents and renewals
 * @param feeCents transfer fee in cents, zero without a seller
 * @param submittedWeek absolute week of submission
 * @param expiresWeek first absolute week in which the offer is no longer valid
 * @param revision career revision at submission, kept as provenance only
 */
public record ContractOffer(String id,ClubId buyer,CareerPlayerId player,long weeklyCents,int durationWeeks,Optional<ClubId> seller,long feeCents,int submittedWeek,int expiresWeek,long revision) {
    /** Validates basic shape; rule ranges are checked by {@link OfferService}.
     * @throws NullPointerException if a reference is null
     * @throws IllegalArgumentException for a blank id, non-positive wage or duration, negative fee, a fee without seller or an inconsistent calendar
     */
    public ContractOffer {
        Objects.requireNonNull(buyer);Objects.requireNonNull(player);Objects.requireNonNull(seller);
        if(id==null||id.isBlank()||weeklyCents<=0||durationWeeks<=0||feeCents<0||seller.isEmpty()&&feeCents!=0||seller.filter(buyer::equals).isPresent()||submittedWeek<1||expiresWeek<=submittedWeek||revision<0)throw new IllegalArgumentException("Invalid contract offer");
    }
}
