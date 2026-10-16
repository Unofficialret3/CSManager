package io.github.unofficialret3.cssim.manager.view;
import io.github.unofficialret3.cssim.manager.career.*;
import io.github.unofficialret3.cssim.manager.contracts.*;
import io.github.unofficialret3.cssim.manager.transfer.OfferService;
import io.github.unofficialret3.cssim.manager.world.*;
import java.util.*;
/** Read-only view of one club's own employment: contracts, expiry warnings, a repair guide and the liquidity reserve.
 * @param club viewed club
 * @param absoluteWeek current career week
 * @param phase career decision boundary
 * @param contracts the club's player contracts, soonest end first
 * @param warnings one line per contract that ends within two weeks
 * @param rosterIssues one line per starter who may not play, each with a legal way out
 * @param coach the club's coach contract, if any
 * @param sponsor the club's sponsor contract running now or next, if any
 * @param reserveCents committed liquidity inside the market horizon, identical to the acceptance reserve
 * @param reserveThroughWeek last week of the horizon
 */
public record ContractView(ClubId club,int absoluteWeek,CareerPhase phase,List<Row> contracts,List<String> warnings,List<String> rosterIssues,Optional<CoachRow> coach,Optional<SponsorRow> sponsor,long reserveCents,int reserveThroughWeek) {
    /** One player contract.
     * @param contractId contract identity
     * @param player employed career
     * @param name display name
     * @param weeklyCents wage per week
     * @param startWeek first week, inclusive
     * @param endWeek first week without the contract, exclusive
     * @param weeksLeft weeks including the current one until the end, zero if not yet effective or over
     * @param inLineup whether the player is one of the five active players
     * @param entitled whether the contract is effective this week
     */
    public record Row(String contractId,CareerPlayerId player,String name,long weeklyCents,int startWeek,int endWeek,int weeksLeft,boolean inLineup,boolean entitled) { }
    /** The coach contract.
     * @param coachId catalog candidate
     * @param weeklyCents wage per week
     * @param startWeek first week, inclusive
     * @param endWeek first week without the contract, exclusive
     */
    public record CoachRow(String coachId,long weeklyCents,int startWeek,int endWeek) { }
    /** The sponsor contract.
     * @param weeklyCents income per week
     * @param startWeek first week, inclusive
     * @param endWeek first week without the contract, exclusive
     */
    public record SponsorRow(long weeklyCents,int startWeek,int endWeek) { }
    /** Copies lists.
     * @throws NullPointerException if input is null
     */
    public ContractView { contracts=List.copyOf(contracts);warnings=List.copyOf(warnings);rosterIssues=List.copyOf(rosterIssues);Objects.requireNonNull(club);Objects.requireNonNull(phase);Objects.requireNonNull(coach);Objects.requireNonNull(sponsor); }
    /** Projects the own contracts of a club.
     * @param career current career
     * @param club viewed club
     * @return projection
     * @throws IllegalArgumentException if the club is unknown
     */
    public static ContractView of(CareerState career,ClubId club) {
        var s=career.season();int now=s.absoluteWeek();var c=s.world().club(club);var rows=new ArrayList<Row>();
        for(var x:s.contracts().forClub(club).stream().sorted(Comparator.comparingInt(PlayerContract::endWeek).thenComparing(PlayerContract::player)).toList())
            rows.add(new Row(x.id(),x.player(),s.world().player(x.player()).name(),x.weeklyCents(),x.startWeek(),x.endWeek(),x.effectiveAt(now)?x.endWeek()-now:0,c.activeRoster().contains(x.player()),x.effectiveAt(now)));
        var warnings=new ArrayList<String>();
        for(var x:ContractService.expiring(s.contracts(),club,now))warnings.add(s.world().player(x.player()).name()+": contract ends in week "+x.endWeek()+" ("+(x.endWeek()-now)+" weeks left)");
        var issues=new ArrayList<String>();int week=career.season().phase()==io.github.unofficialret3.cssim.manager.season.SeasonPhase.SEASON_FINISHED?now+1:now;
        for(int i=0;i<5;i++) {
            var id=c.activeRoster().get(i);
            if(!ContractService.eligible(s.contracts(),club,id,week)||!s.world().ownerOf(id).equals(Optional.of(club)))
                issues.add("Lineup slot "+(i+1)+" ("+s.world().player(id).name()+")"+(id.equals(c.designatedIgl())?", the caller,":"")+" has no valid contract and may not play. Way out: activate an entitled bench player in Roster, or sign a free agent in Transfers and then activate them.");
        }
        var coach=s.contracts().coaches().stream().filter(x->x.club().equals(club)).findFirst().map(x->new CoachRow(x.coachId(),x.weeklyCents(),x.startWeek(),x.endWeek()));
        var sponsor=s.contracts().sponsors().stream().filter(x->x.club().equals(club)&&x.endWeek()>now).min(Comparator.comparingInt(x->x.startWeek())).map(x->new SponsorRow(x.weeklyCents(),x.startWeek(),x.endWeek()));
        int through=now+career.transfers().rules().reserveHorizonWeeks();
        return new ContractView(club,now,career.phase(),rows,warnings,issues,coach,sponsor,OfferService.reserve(career,club,through),through);
    }
}
