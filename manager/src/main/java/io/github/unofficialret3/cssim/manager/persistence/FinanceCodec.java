package io.github.unofficialret3.cssim.manager.persistence;
import io.github.unofficialret3.cssim.manager.contracts.WageObligation;
import io.github.unofficialret3.cssim.manager.finance.*;
import io.github.unofficialret3.cssim.manager.world.ClubId;
import java.util.*;
import static io.github.unofficialret3.cssim.manager.persistence.JsonCodec.*;
/** Lossless codec of the money state; ledger entries can be stored apart from the hot part. */
public final class FinanceCodec {
    /** Statics only. */
    private FinanceCodec() { }
    /** Encodes one ledger entry.
     * @param e entry
     * @return JSON-ready object
     */
    public static Map<String,Object> encodeEntry(LedgerEntry e) { return obj("id",e.id(),"week",e.week(),"kind",e.kind().name(),"amount",e.amount(),"memo",e.memo()); }
    /** Decodes one ledger entry.
     * @param v parsed JSON
     * @return entry
     * @throws IllegalArgumentException on shape or invariant violations
     */
    public static LedgerEntry decodeEntry(Object v) { var m=exact(v,"id","week","kind","amount","memo");return new LedgerEntry(str(m,"id"),integer(m,"week"),LedgerEntry.Kind.valueOf(str(m,"kind")),lng(m,"amount"),str(m,"memo")); }
    /** Encodes the whole money state, entries included.
     * @param f state
     * @return JSON-ready object
     */
    public static Map<String,Object> encode(FinanceState f) { return encode(f,true); }
    /** Encodes the money state.
     * @param f state
     * @param withEntries false stores the hot part only; entries then belong to the append-only history
     * @return JSON-ready object
     */
    public static Map<String,Object> encode(FinanceState f,boolean withEntries) {
        return obj("ledgers",f.ledgers().stream().map(l->obj("club",l.club().value(),"cash",l.cash(),"allocation",obj("transfers",l.allocation().transfers(),"salaries",l.allocation().salaries(),"operations",l.allocation().operations()),
                "entries",withEntries?l.entries().stream().map(FinanceCodec::encodeEntry).toList():List.of())).toList(),
            "salaries",f.salaries().stream().map(w->obj("payee",w.payeeId(),"club",w.club().value(),"weekly",w.weeklyCents())).toList(),
            "income",f.income().stream().map(w->obj("source",w.sourceId(),"club",w.club().value(),"weekly",w.weeklyCents())).toList(),
            "loans",f.loans().stream().map(l->obj("id",l.id(),"club",l.club().value(),"payout",l.payout(),"repayment",l.repayment(),"takenWeek",l.takenWeek(),"dueWeek",l.dueWeek(),"repaid",l.repaid())).toList(),
            "debt",f.debt().map(d->obj("club",d.club().value(),"shortfall",d.shortfall(),"offer",d.offer().map(o->obj("id",o.id(),"payout",o.payout(),"repayment",o.repayment(),"dueWeek",o.dueWeek())).orElse(null))).orElse(null),
            "gameOver",f.gameOver().orElse(null),"devMode",f.devMode());
    }
    /** Accepts documents written before sponsor income existed, which lack the {@code income} key.
     * @param v parsed JSON
     * @return the object
     * @throws IllegalArgumentException if the shape is neither the current nor the legacy one
     */
    private static Map<?,?> exactLegacy(Object v) {
        if(v instanceof Map<?,?> m&&!m.containsKey("income"))return exact(v,"ledgers","salaries","loans","debt","gameOver","devMode");
        return exact(v,"ledgers","salaries","income","loans","debt","gameOver","devMode");
    }
    /** Decodes a money state with the given ledger entries.
     * @param v parsed hot JSON
     * @param entriesByClub entries per club in booking order; used when the hot part holds none
     * @return state
     * @throws IllegalArgumentException on shape or invariant violations
     */
    public static FinanceState decode(Object v,Map<ClubId,List<LedgerEntry>> entriesByClub) {
        var m=exactLegacy(v);
        var ledgers=new ArrayList<ClubLedger>();
        for(var l:list(m,"ledgers")) {
            var x=exact(l,"club","cash","allocation","entries");var a=exact(x.get("allocation"),"transfers","salaries","operations");var club=new ClubId(str(x,"club"));
            var entries=new ArrayList<LedgerEntry>();for(var e:list(x,"entries"))entries.add(decodeEntry(e));
            if(entries.isEmpty())entries.addAll(entriesByClub.getOrDefault(club,List.of()));
            ledgers.add(new ClubLedger(club,lng(x,"cash"),new BudgetAllocation(lng(a,"transfers"),lng(a,"salaries"),lng(a,"operations")),entries));
        }
        var incomes=new ArrayList<io.github.unofficialret3.cssim.manager.contracts.IncomeObligation>();if(m.get("income")!=null)for(var s:list(m,"income")) { var x=exact(s,"source","club","weekly");incomes.add(new io.github.unofficialret3.cssim.manager.contracts.IncomeObligation(str(x,"source"),new ClubId(str(x,"club")),lng(x,"weekly"))); }
        var salaries=new ArrayList<WageObligation>();for(var s:list(m,"salaries")) { var x=exact(s,"payee","club","weekly");salaries.add(new WageObligation(str(x,"payee"),new ClubId(str(x,"club")),lng(x,"weekly"))); }
        var loans=new ArrayList<Loan>();for(var l:list(m,"loans")) { var x=exact(l,"id","club","payout","repayment","takenWeek","dueWeek","repaid");loans.add(new Loan(str(x,"id"),new ClubId(str(x,"club")),lng(x,"payout"),lng(x,"repayment"),integer(x,"takenWeek"),integer(x,"dueWeek"),bool(x,"repaid"))); }
        Optional<DebtDecision> debt=Optional.empty();
        if(m.get("debt")!=null) { var d=exact(m.get("debt"),"club","shortfall","offer");Optional<DebtDecision.Offer> offer=Optional.empty();
            if(d.get("offer")!=null) { var o=exact(d.get("offer"),"id","payout","repayment","dueWeek");offer=Optional.of(new DebtDecision.Offer(str(o,"id"),lng(o,"payout"),lng(o,"repayment"),integer(o,"dueWeek"))); }
            debt=Optional.of(new DebtDecision(new ClubId(str(d,"club")),lng(d,"shortfall"),offer)); }
        return new FinanceState(ledgers,salaries,incomes,loans,debt,optStr(m,"gameOver"),bool(m,"devMode"));
    }
}
