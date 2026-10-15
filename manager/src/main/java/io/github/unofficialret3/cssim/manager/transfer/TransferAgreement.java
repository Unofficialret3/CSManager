package io.github.unofficialret3.cssim.manager.transfer;
import java.util.Objects;
/** Consent state of one club transfer; money and ownership change only when both sides agreed and the commit validates.
 * @param offer the transfer proposal, including seller and fee
 * @param sellerAccepted whether the selling club agreed to the sale
 * @param playerAccepted whether the player agreed to the contract terms
 */
public record TransferAgreement(ContractOffer offer,boolean sellerAccepted,boolean playerAccepted) {
    /** Validates that the offer is a club transfer.
     * @throws NullPointerException if the offer is null
     * @throws IllegalArgumentException if the offer has no seller
     */
    public TransferAgreement { Objects.requireNonNull(offer);if(offer.seller().isEmpty())throw new IllegalArgumentException("A transfer agreement needs a seller"); }
    /** Tells whether both consents are present.
     * @return true if the commit may be attempted
     */
    public boolean ready() { return sellerAccepted&&playerAccepted; }
}
