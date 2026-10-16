package io.github.unofficialret3.cssim.manager.view;
import io.github.unofficialret3.cssim.manager.finance.*;
import io.github.unofficialret3.cssim.manager.season.SeasonState;
import io.github.unofficialret3.cssim.manager.world.ClubId;
import java.util.*;
/** Read-only Office projection of one club's money; numbers come from the same obligations the booking uses.
 * @param club viewed club
 * @param cash current cash in cents, possibly negative
 * @param allocation pot plan
 * @param upcoming obligations booked when the next week opens
 * @param upcomingTotal total cents of those obligations
 * @param projectedCash cash after those obligations, without any income
 * @param warnings human-readable warnings, e.g. an under-funded salary pot
 * @param openLoans unrepaid loans of this club
 * @param debt open debt decision of this club, if any
 * @param reserveCents liquidity that stays committed to wages and loans inside the market horizon, the same figure every offer is accepted against
 * @param reserveThroughWeek last absolute week of that horizon
 */
public record OfficeView(ClubId club,long cash,BudgetAllocation allocation,List<LedgerEntry> upcoming,long upcomingTotal,long projectedCash,List<String> warnings,List<Loan> openLoans,Optional<DebtDecision> debt,long reserveCents,int reserveThroughWeek) {
    /** Copies lists.
     * @throws NullPointerException if input is null
     */
    public OfficeView { upcoming=List.copyOf(upcoming);warnings=List.copyOf(warnings);openLoans=List.copyOf(openLoans);Objects.requireNonNull(club);Objects.requireNonNull(allocation);Objects.requireNonNull(debt); }
    /** Projects a club's money for the Office.
     * @param state official season
     * @param club viewed club
     * @return projection
     * @throws IllegalArgumentException if the club is unknown
     */
    public static OfficeView of(SeasonState state,ClubId club) { return of(state,club,io.github.unofficialret3.cssim.manager.transfer.TransferState.initial().rules().reserveHorizonWeeks()); }
    /** Projects a club's money with the market rules of a career.
     * @param career current career
     * @param club viewed club
     * @return projection whose reserve equals the acceptance reserve
     * @throws IllegalArgumentException if the club is unknown
     */
    public static OfficeView of(io.github.unofficialret3.cssim.manager.career.CareerState career,ClubId club) { return of(career.season(),club,career.transfers().rules().reserveHorizonWeeks()); }
    /** Shared projection with an explicit reserve horizon. */
    private static OfficeView of(SeasonState state,ClubId club,int horizon) {
        var ledger=state.finance().ledger(club);
        var upcoming=state.week()<state.rules().weeks()?FinanceService.obligations(FinanceService.withIncome(FinanceService.withSalaries(state.finance(),io.github.unofficialret3.cssim.manager.contracts.ContractService.wages(state.contracts(),state.absoluteWeek()+1)),io.github.unofficialret3.cssim.manager.contracts.ContractService.income(state.contracts(),state.absoluteWeek()+1)),state.absoluteWeek()+1,club,state.rules().finance()):List.<LedgerEntry>of();
        long total=0;long wages=0;for(var e:upcoming) { total=Math.addExact(total,-e.amount());if(e.kind()==LedgerEntry.Kind.WAGE)wages=Math.addExact(wages,-e.amount()); }
        long projected=Math.subtractExact(ledger.cash(),total);var warnings=new ArrayList<String>();
        if(ledger.cash()<0)warnings.add("Cash is negative by "+(-ledger.cash())+" cents");
        if(wages>0&&ledger.allocation().salaries()<wages)warnings.add("Salaries pot "+ledger.allocation().salaries()+" is below next wages "+wages+"; wages are still paid in full from cash");
        if(projected<0)warnings.add("Next week's obligations exceed cash by "+(-projected)+" cents; a loan decision will follow");
        return new OfficeView(club,ledger.cash(),ledger.allocation(),upcoming,total,projected,warnings,state.finance().loans().stream().filter(l->l.club().equals(club)&&!l.repaid()).toList(),state.finance().debt().filter(d->d.club().equals(club)),io.github.unofficialret3.cssim.manager.transfer.OfferService.reserve(state,club,state.absoluteWeek()+horizon),state.absoluteWeek()+horizon);
    }
}
