package io.github.unofficialret3.cssim.manager.persistence;
import io.github.unofficialret3.cssim.engine.data.*;
import io.github.unofficialret3.cssim.manager.transfer.*;
import io.github.unofficialret3.cssim.manager.world.*;
import java.util.*;
import static io.github.unofficialret3.cssim.manager.persistence.JsonCodec.*;
/** Lossless codec of the market: frozen rule card, open offers, consents and decided offers. */
public final class TransferCodec {
    /** Statics only. */
    private TransferCodec() { }
    /** Encodes one offer.
     * @param o offer
     * @return JSON-ready object
     */
    public static Map<String,Object> encodeOffer(ContractOffer o) {
        return obj("id",o.id(),"buyer",o.buyer().value(),"player",o.player().value(),"weekly",o.weeklyCents(),"weeks",o.durationWeeks(),"seller",o.seller().map(ClubId::value).orElse(null),"fee",o.feeCents(),"submitted",o.submittedWeek(),"expires",o.expiresWeek(),"revision",o.revision());
    }
    /** Decodes one offer.
     * @param v parsed JSON
     * @return offer
     * @throws IllegalArgumentException on shape or invariant violations
     */
    public static ContractOffer decodeOffer(Object v) {
        var m=exact(v,"id","buyer","player","weekly","weeks","seller","fee","submitted","expires","revision");
        return new ContractOffer(str(m,"id"),new ClubId(str(m,"buyer")),new CareerPlayerId(str(m,"player")),lng(m,"weekly"),integer(m,"weeks"),optStr(m,"seller").map(ClubId::new),lng(m,"fee"),integer(m,"submitted"),integer(m,"expires"),lng(m,"revision"));
    }
    /** Encodes one decided offer.
     * @param o outcome
     * @return JSON-ready object
     */
    public static Map<String,Object> encodeOutcome(OfferOutcome o) { return obj("offer",o.offerId(),"accepted",o.accepted(),"reason",o.reason(),"week",o.week()); }
    /** Decodes one decided offer.
     * @param v parsed JSON
     * @return outcome
     * @throws IllegalArgumentException on shape violations
     */
    public static OfferOutcome decodeOutcome(Object v) { var m=exact(v,"offer","accepted","reason","week");return new OfferOutcome(str(m,"offer"),bool(m,"accepted"),str(m,"reason"),integer(m,"week")); }
    /** Encodes the market; the decided history can be left out for the hot part.
     * @param t state
     * @param withHistory false stores no outcomes
     * @return JSON-ready object
     */
    public static Map<String,Object> encode(TransferState t,boolean withHistory) {
        return obj("rules",JsonParser.parse(TransferRulesJson.write(t.rules())),"rulesHash",t.rules().contentHash(),"open",t.open().stream().map(TransferCodec::encodeOffer).toList(),
            "agreements",t.agreements().stream().map(a->obj("offer",a.offer().id(),"seller",a.sellerAccepted(),"player",a.playerAccepted())).toList(),
            "history",withHistory?t.history().stream().map(TransferCodec::encodeOutcome).toList():List.of());
    }
    /** Decodes the market and verifies the rule card hash.
     * @param v parsed hot JSON
     * @param history decided offers used when the hot part holds none
     * @return state
     * @throws IllegalArgumentException on shape, hash or invariant violations
     */
    public static TransferState decode(Object v,List<OfferOutcome> history) {
        var m=exact(v,"rules","rulesHash","open","agreements","history");var rules=TransferRulesJson.read(JsonWriter.write(m.get("rules")));
        if(!rules.contentHash().equals(str(m,"rulesHash")))throw new IllegalArgumentException("Transfer rule card does not match its stored hash");
        var open=new ArrayList<ContractOffer>();for(var o:list(m,"open"))open.add(decodeOffer(o));
        var flags=new LinkedHashMap<String,boolean[]>();for(var a:list(m,"agreements")) { var x=exact(a,"offer","seller","player");flags.put(str(x,"offer"),new boolean[]{bool(x,"seller"),bool(x,"player")}); }
        var agreements=new ArrayList<TransferAgreement>();
        for(var o:open)if(o.seller().isPresent()) { var f=flags.get(o.id());if(f==null)throw new IllegalArgumentException("Missing agreement for "+o.id());agreements.add(new TransferAgreement(o,f[0],f[1])); }
        var hist=new ArrayList<OfferOutcome>();for(var h:list(m,"history"))hist.add(decodeOutcome(h));if(hist.isEmpty())hist.addAll(history);
        return new TransferState(rules,open,hist,agreements);
    }
}
