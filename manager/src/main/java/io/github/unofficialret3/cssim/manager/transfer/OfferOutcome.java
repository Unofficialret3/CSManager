package io.github.unofficialret3.cssim.manager.transfer;
/** Explained result of one offer, kept for display and reproducible diagnostics.
 * @param offerId offer identity
 * @param accepted whether a contract was created
 * @param reason short human-readable reason, such as {@code accepted}, {@code expired} or the violated rule
 * @param week absolute week of the decision
 */
public record OfferOutcome(String offerId,boolean accepted,String reason,int week) {
    /** Validates the record.
     * @throws IllegalArgumentException if the id or reason is blank or the week is not positive
     */
    public OfferOutcome { if(offerId==null||offerId.isBlank()||reason==null||reason.isBlank()||week<1)throw new IllegalArgumentException("Invalid offer outcome"); }
}
