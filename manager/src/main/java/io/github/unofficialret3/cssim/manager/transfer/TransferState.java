package io.github.unofficialret3.cssim.manager.transfer;
import java.io.IOException;
import java.util.*;
/** Immutable market state of the career: frozen rule card, offers awaiting resolution and decided history.
 * @param rules versioned market rules in force
 * @param open offers in submission order that are not yet decided
 * @param history decided offers in decision order
 */
public record TransferState(TransferRules rules,List<ContractOffer> open,List<OfferOutcome> history) {
    /** Copies lists and rejects repeated offer identities.
     * @throws NullPointerException if input is null
     * @throws IllegalArgumentException if an offer id appears twice across open offers and history
     */
    public TransferState {
        Objects.requireNonNull(rules);open=List.copyOf(open);history=List.copyOf(history);
        var ids=new ArrayList<String>();open.forEach(o->ids.add(o.id()));final var decided=history;
        if(ids.stream().distinct().count()!=ids.size()||open.stream().anyMatch(o->decided.stream().anyMatch(h->h.offerId().equals(o.id()))))throw new IllegalArgumentException("Duplicate offer identity");
    }
    /** Creates the empty market with the bundled rule card.
     * @return state without offers
     * @throws IllegalStateException if the bundled card cannot be read
     */
    public static TransferState initial() {
        try { return new TransferState(TransferRulesJson.bundled(),List.of(),List.of()); }
        catch(IOException failure) { throw new IllegalStateException("Cannot read bundled transfer rules",failure); }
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
