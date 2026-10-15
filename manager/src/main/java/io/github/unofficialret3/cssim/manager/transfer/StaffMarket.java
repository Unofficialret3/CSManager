package io.github.unofficialret3.cssim.manager.transfer;
import io.github.unofficialret3.cssim.manager.career.CareerState;
import io.github.unofficialret3.cssim.manager.contracts.*;
import io.github.unofficialret3.cssim.manager.finance.FinanceService;
import io.github.unofficialret3.cssim.manager.season.SeasonPhase;
import io.github.unofficialret3.cssim.manager.world.ClubId;
import java.util.*;
/** Hiring and releasing coaches under the same duration, reserve, booking and boundary rules as players. */
public final class StaffMarket {
    /** Stateless service. */
    private StaffMarket() { }
    /** Hires a coach from the fixed catalog.
     * The contract starts now only while this week's training is not yet frozen; afterwards it starts next week so no wage buys nothing.
     * The unpaid current week is booked once. The revision is left unchanged for the caller to publish.
     * @param career current career
     * @param club hiring club
     * @param coachId catalog candidate
     * @param weeklyCents offered wage, at least the candidate's minimum
     * @param durationWeeks length within the transfer rules' duration range
     * @return career with the contract and any immediate wage
     * @throws NullPointerException if an argument is null
     * @throws IllegalArgumentException if the candidate or club is unknown, a rule is violated, the club already has a coach, the coach another employer or cash does not cover the reserve
     */
    public static CareerState hire(CareerState career,ClubId club,String coachId,long weeklyCents,int durationWeeks) {
        var season=career.season();var rules=career.transfers().rules();season.world().club(club);
        var candidate=CoachCandidate.catalog().stream().filter(c->c.id().equals(coachId)).findFirst().orElseThrow(()->new IllegalArgumentException("Unknown coach"));
        if(durationWeeks<rules.minDurationWeeks()||durationWeeks>rules.maxDurationWeeks())throw new IllegalArgumentException("Duration outside "+rules.minDurationWeeks()+"-"+rules.maxDurationWeeks()+" weeks");
        if(weeklyCents<candidate.minimumWeeklyCents())throw new IllegalArgumentException("Wage below the coach's minimum");
        int now=season.absoluteWeek();int start=season.phase()==SeasonPhase.MATCH_PENDING&&!season.trainingFrozen()?now:now+1;
        var contracts=ContractService.signCoach(season.contracts(),new CoachContract("coach-contract-"+club.value()+"-"+coachId+"-w"+start,club,coachId,start,start+durationWeeks,weeklyCents));
        var verdict=OfferService.liquidity(career,club,0,weeklyCents,start,durationWeeks);
        if(!verdict.accepted())throw new IllegalArgumentException("Coach rejected: "+verdict.reason());
        var finance=start==now?FinanceService.bookWage(season.finance(),club,now,coachId,weeklyCents):season.finance();
        return career.withSeasonInPlace(season.withMarketInPlace(season.world(),contracts,finance));
    }
    /** Releases the club's coach: future duties end at once, the already booked week is not refunded and v1 pays no severance.
     * @param career current career
     * @param club releasing club
     * @return career without the coach from the next week on
     * @throws NullPointerException if an argument is null
     * @throws IllegalArgumentException if the club has no coach
     */
    public static CareerState release(CareerState career,ClubId club) {
        var season=career.season();season.world().club(club);
        if(season.contracts().coaches().stream().noneMatch(c->c.club().equals(club)))throw new IllegalArgumentException("The club has no coach");
        return career.withSeasonInPlace(season.withMarketInPlace(season.world(),ContractService.releaseCoach(season.contracts(),club,season.absoluteWeek()+1),season.finance()));
    }
}
