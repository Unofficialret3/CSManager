package io.github.unofficialret3.cssim.manager.transfer;
import java.io.IOException;
import java.util.*;
/** Immutable market state of the career: frozen rule card, offers awaiting resolution and decided history.
 * @param rules versioned market rules in force
 * @param open offers in submission order that are not yet decided
 * @param history decided offers in decision order
 * @param agreements consent state of every open club transfer, in submission order
 */
public record TransferState(TransferRules rules,List<ContractOffer> open,List<OfferOutcome> history,List<TransferAgreement> agreements) {
    /** Creates a market state without any club-transfer agreements.
     * @param rules rule card
     * @param open open offers
     * @param history decided offers
     * @throws IllegalArgumentException if the parts disagree
     */
    public TransferState(TransferRules rules,List<ContractOffer> open,List<OfferOutcome> history) { this(rules,open,history,open.stream().filter(o->o.seller().isPresent()).map(o->new TransferAgreement(o,false,false)).toList()); }
    /** Copies lists and rejects repeated offer identities.
     * @throws NullPointerException if input is null
     * @throws IllegalArgumentException if an offer id appears twice across open offers and history
     */
    public TransferState {
        Objects.requireNonNull(rules);open=List.copyOf(open);history=List.copyOf(history);agreements=List.copyOf(agreements);
        var ids=new ArrayList<String>();open.forEach(o->ids.add(o.id()));final var decided=history;
        if(ids.stream().distinct().count()!=ids.size()||open.stream().anyMatch(o->decided.stream().anyMatch(h->h.offerId().equals(o.id()))))throw new IllegalArgumentException("Duplicate offer identity");
        final var offers=open;
        if(agreements.size()!=open.stream().filter(o->o.seller().isPresent()).count()||agreements.stream().anyMatch(a->!offers.contains(a.offer())))throw new IllegalArgumentException("Agreements must match the open club transfers");
    }
    /** Creates the empty market with the bundled rule card.
     * @return state without offers
     * @throws IllegalStateException if the bundled card cannot be read
     */
    public static TransferState initial() {
        try { return new TransferState(TransferRulesJson.bundled(),List.of(),List.of()); }
        catch(IOException failure) { throw new IllegalStateException("Cannot read bundled transfer rules",failure); }
    }
    /** Finds the consent state of an open club transfer.
     * @param offerId offer identity
     * @return agreement if the offer is an open club transfer
     */
    public Optional<TransferAgreement> agreement(String offerId) { return agreements.stream().filter(a->a.offer().id().equals(offerId)).findFirst(); }
    /** Replaces the open offers while keeping consent flags of the transfers that remain open.
     * @param remaining open offers after the change
     * @param outcomes new decided outcomes, appended to the history
     * @return new state
     */
    public TransferState withOpen(List<ContractOffer> remaining,List<OfferOutcome> outcomes) {
        var hist=new ArrayList<>(history);hist.addAll(outcomes);var kept=new ArrayList<TransferAgreement>();
        for(var o:remaining)if(o.seller().isPresent())kept.add(agreement(o.id()).orElse(new TransferAgreement(o,false,false)));
        return new TransferState(rules,remaining,hist,kept);
    }
    /** Records one consent.
     * @param offerId open club transfer
     * @param seller true for the selling club's consent, false for the player's
     * @return new state
     * @throws IllegalArgumentException if no such open transfer exists
     */
    public TransferState accept(String offerId,boolean seller) {
        var a=agreement(offerId).orElseThrow(()->new IllegalArgumentException("No such open club transfer"));
        var next=new TransferAgreement(a.offer(),a.sellerAccepted()||seller,a.playerAccepted()||!seller);
        return new TransferState(rules,open,history,agreements.stream().map(x->x.offer().id().equals(offerId)?next:x).toList());
    }
    /** Finds an open offer.
     * @param id offer identity
     * @return the offer if still open
     */
    public Optional<ContractOffer> find(String id) { return open.stream().filter(o->o.id().equals(id)).findFirst(); }
    /** Tells whether an offer identity is already used by an open or decided offer.
     * @param id offer identity
     * @return true if used
     */
    public boolean knows(String id) { return find(id).isPresent()||history.stream().anyMatch(h->h.offerId().equals(id)); }
}
