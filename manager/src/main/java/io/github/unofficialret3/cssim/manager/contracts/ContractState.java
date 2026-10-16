package io.github.unofficialret3.cssim.manager.contracts;
import io.github.unofficialret3.cssim.manager.finance.*;
import io.github.unofficialret3.cssim.manager.world.*;
import java.util.*;
/** Immutable employment ledger: running or future contracts and ended ones kept for history.
 * @param active contracts that have not yet been expired, in signing order; at most one employer per player at any week
 * @param ended expired contracts in expiry order
 * @param coaches running or future coach contracts in signing order; at most one coach per club and one employer per coach at any week
 * @param endedCoaches expired or released coach contracts in order
 * @param sponsors running or future sponsor contracts in signing order; at most one per club at any week
 * @param endedSponsors expired or replaced sponsor contracts in order
 */
public record ContractState(List<PlayerContract> active,List<PlayerContract> ended,List<CoachContract> coaches,List<CoachContract> endedCoaches,List<SponsorContract> sponsors,List<SponsorContract> endedSponsors) {
    /** Creates a state without sponsors.
     * @param active player contracts
     * @param ended ended player contracts
     * @param coaches coach contracts
     * @param endedCoaches ended coach contracts
     * @throws IllegalArgumentException if the contracts disagree
     */
    public ContractState(List<PlayerContract> active,List<PlayerContract> ended,List<CoachContract> coaches,List<CoachContract> endedCoaches) { this(active,ended,coaches,endedCoaches,List.of(),List.of()); }
    /** Creates a state without coaches.
     * @param active player contracts
     * @param ended ended player contracts
     * @throws IllegalArgumentException if the contracts disagree
     */
    public ContractState(List<PlayerContract> active,List<PlayerContract> ended) { this(active,ended,List.of(),List.of(),List.of(),List.of()); }
    /** Copies and validates uniqueness and the single-employer rule.
     * @throws NullPointerException if input is null
     * @throws IllegalArgumentException if ids repeat or two active contracts of one player overlap
     */
    public ContractState {
        active=List.copyOf(active);ended=List.copyOf(ended);coaches=List.copyOf(coaches);endedCoaches=List.copyOf(endedCoaches);sponsors=List.copyOf(sponsors);endedSponsors=List.copyOf(endedSponsors);
        var ids=new ArrayList<String>();active.forEach(c->ids.add(c.id()));ended.forEach(c->ids.add(c.id()));
        if(ids.stream().distinct().count()!=ids.size())throw new IllegalArgumentException("Duplicate contract identity");
        var coachIds=new ArrayList<String>();coaches.forEach(c->coachIds.add(c.id()));endedCoaches.forEach(c->coachIds.add(c.id()));
        if(coachIds.stream().distinct().count()!=coachIds.size()||coachIds.stream().anyMatch(ids::contains))throw new IllegalArgumentException("Duplicate contract identity");
        for(int i=0;i<coaches.size();i++)for(int j=i+1;j<coaches.size();j++)
            if((coaches.get(i).club().equals(coaches.get(j).club())||coaches.get(i).coachId().equals(coaches.get(j).coachId()))&&coaches.get(i).overlaps(coaches.get(j)))throw new IllegalArgumentException("A club has two coaches or a coach two employers in the same week");
        var sponsorIds=new ArrayList<String>();sponsors.forEach(c->sponsorIds.add(c.id()));endedSponsors.forEach(c->sponsorIds.add(c.id()));
        if(sponsorIds.stream().distinct().count()!=sponsorIds.size()||sponsorIds.stream().anyMatch(i->ids.contains(i)||coachIds.contains(i)))throw new IllegalArgumentException("Duplicate contract identity");
        for(int i=0;i<sponsors.size();i++)for(int j=i+1;j<sponsors.size();j++)
            if(sponsors.get(i).club().equals(sponsors.get(j).club())&&sponsors.get(i).startWeek()<sponsors.get(j).endWeek()&&sponsors.get(j).startWeek()<sponsors.get(i).endWeek())throw new IllegalArgumentException("A club has two sponsors in the same week");
        for(int i=0;i<active.size();i++)for(int j=i+1;j<active.size();j++)
            if(active.get(i).player().equals(active.get(j).player())&&active.get(i).overlaps(active.get(j)))throw new IllegalArgumentException("A player has two employers in the same week");
    }
    /** Converts the standing wage agreements of a legacy month into contracts for weeks 1-4.
     * @param finance legacy money state whose salaries become the contracts
     * @return contracts [1,5) in salary order
     * @throws NullPointerException if finance is null
     */
    public static ContractState fromLegacy(FinanceState finance) {
        var list=new ArrayList<PlayerContract>();
        for(var s:finance.salaries())list.add(new PlayerContract("legacy-"+s.payeeId(),new CareerPlayerId(s.payeeId()),s.club(),1,5,s.weeklyCents()));
        return new ContractState(list,List.of());
    }
    /** Lists a club's active contracts.
     * @param club employer
     * @return contracts in signing order
     */
    public List<PlayerContract> forClub(ClubId club) { return active.stream().filter(c->c.club().equals(club)).toList(); }
    /** Finds the contract covering a week.
     * @param player employed career
     * @param absoluteWeek career week
     * @return effective contract if any
     */
    public Optional<PlayerContract> effective(CareerPlayerId player,int absoluteWeek) { return active.stream().filter(c->c.player().equals(player)&&c.effectiveAt(absoluteWeek)).findFirst(); }
}
