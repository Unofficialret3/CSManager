package io.github.unofficialret3.cssim.manager.contracts;
import io.github.unofficialret3.cssim.manager.world.*;
import java.util.*;
/** Pure contract rules: projection of wages, expiry, signing and eligibility. */
public final class ContractService {
    /** Weeks before expiry at which warnings begin. */
    public static final int WARNING_WEEKS=2;
    /** Stateless service. */
    private ContractService() { }
    /** Projects every wage paid when a week opens, for players and coaches; the only source finance may use.
     * @param state contracts
     * @param absoluteWeek career week
     * @return player wages then coach wages of contracts effective in that week, in signing order
     * @throws NullPointerException if state is null
     */
    public static List<WageObligation> wages(ContractState state,int absoluteWeek) {
        var list=new ArrayList<WageObligation>();
        for(var c:state.active())if(c.effectiveAt(absoluteWeek))list.add(new WageObligation(c.player().value(),c.club(),c.weeklyCents()));
        for(var c:state.coaches())if(c.effectiveAt(absoluteWeek))list.add(new WageObligation(c.coachId(),c.club(),c.weeklyCents()));
        return List.copyOf(list);
    }
    /** Projects the weekly income paid when a week opens.
     * @param state contracts
     * @param absoluteWeek career week
     * @return sponsor incomes effective in that week in signing order
     */
    public static List<IncomeObligation> income(ContractState state,int absoluteWeek) {
        return state.sponsors().stream().filter(c->c.effectiveAt(absoluteWeek)).map(c->new IncomeObligation(c.id(),c.club(),c.weeklyCents())).toList();
    }
    /** Lists contracts that have ended by a week but have not yet been expired.
     * @param state contracts
     * @param absoluteWeek week being opened
     * @return active contracts with {@code endWeek <= week}, in signing order
     */
    public static List<PlayerContract> expiredBy(ContractState state,int absoluteWeek) { return state.active().stream().filter(c->c.endWeek()<=absoluteWeek).toList(); }
    /** Moves ended contracts to history; repeating it for the same week changes nothing.
     * @param state contracts
     * @param absoluteWeek week being opened
     * @return state without ended contracts among the active ones
     */
    public static ContractState expire(ContractState state,int absoluteWeek) {
        var gone=expiredBy(state,absoluteWeek);var goneCoaches=state.coaches().stream().filter(c->c.endWeek()<=absoluteWeek).toList();
        if(gone.isEmpty()&&goneCoaches.isEmpty()&&state.sponsors().stream().noneMatch(c->c.endWeek()<=absoluteWeek))return state;
        var ended=new ArrayList<>(state.ended());ended.addAll(gone);var endedCoaches=new ArrayList<>(state.endedCoaches());endedCoaches.addAll(goneCoaches);
        var goneSponsors=state.sponsors().stream().filter(c->c.endWeek()<=absoluteWeek).toList();var endedSponsors=new ArrayList<>(state.endedSponsors());endedSponsors.addAll(goneSponsors);
        return new ContractState(state.active().stream().filter(c->c.endWeek()>absoluteWeek).toList(),ended,state.coaches().stream().filter(c->c.endWeek()>absoluteWeek).toList(),endedCoaches,state.sponsors().stream().filter(c->c.endWeek()>absoluteWeek).toList(),endedSponsors);
    }
    /** Adds a contract after checking it against the single-employer rule.
     * @param state contracts
     * @param contract new employment
     * @return new state
     * @throws NullPointerException if an argument is null
     * @throws IllegalArgumentException if the id repeats or the player already has an overlapping contract
     */
    public static ContractState sign(ContractState state,PlayerContract contract) {
        Objects.requireNonNull(contract);var list=new ArrayList<>(state.active());list.add(contract);return new ContractState(list,state.ended(),state.coaches(),state.endedCoaches(),state.sponsors(),state.endedSponsors());
    }
    /** Ends all active contracts of a player with a club at a week, e.g. after a transfer; they move to history.
     * A contract that had already started is truncated to end at that week; one that had not started is kept as written.
     * @param state contracts
     * @param player employed career
     * @param club former employer
     * @param fromWeek first week without employment at that club
     * @return state without the player's active contracts at that club
     */
    public static ContractState terminate(ContractState state,CareerPlayerId player,ClubId club,int fromWeek) {
        var ended=new ArrayList<>(state.ended());var kept=new ArrayList<PlayerContract>();
        for(var c:state.active()) {
            if(!c.player().equals(player)||!c.club().equals(club))kept.add(c);
            else ended.add(c.startWeek()<fromWeek?new PlayerContract(c.id(),c.player(),c.club(),c.startWeek(),Math.min(c.endWeek(),fromWeek),c.weeklyCents()):c);
        }
        return new ContractState(kept,ended,state.coaches(),state.endedCoaches(),state.sponsors(),state.endedSponsors());
    }
    /** Adds a coach contract after checking the one-coach and one-employer rules.
     * @param state contracts
     * @param contract new coach employment
     * @return new state
     * @throws NullPointerException if an argument is null
     * @throws IllegalArgumentException if the club already has a coach or the coach another employer in that period, or the id repeats
     */
    public static ContractState signCoach(ContractState state,CoachContract contract) {
        Objects.requireNonNull(contract);var list=new ArrayList<>(state.coaches());list.add(contract);return new ContractState(state.active(),state.ended(),list,state.endedCoaches(),state.sponsors(),state.endedSponsors());
    }
    /** Ends a club's coach contracts at a week; a started contract is truncated, a future one is voided as written.
     * @param state contracts
     * @param club employer
     * @param fromWeek first week without the coach
     * @return state with the coach contracts of the club in history
     */
    public static ContractState releaseCoach(ContractState state,ClubId club,int fromWeek) {
        var ended=new ArrayList<>(state.endedCoaches());var kept=new ArrayList<CoachContract>();
        for(var c:state.coaches()) {
            if(!c.club().equals(club))kept.add(c);
            else ended.add(c.startWeek()<fromWeek?new CoachContract(c.id(),c.club(),c.coachId(),c.startWeek(),Math.min(c.endWeek(),fromWeek),c.weeklyCents()):c);
        }
        return new ContractState(state.active(),state.ended(),kept,ended,state.sponsors(),state.endedSponsors());
    }
    /** Tells whether a player is entitled to play for a club in a week.
     * @param state contracts
     * @param club claimed employer
     * @param player career
     * @param absoluteWeek career week
     * @return true if an effective contract ties the player to that club
     */
    public static boolean eligible(ContractState state,ClubId club,CareerPlayerId player,int absoluteWeek) {
        return state.effective(player,absoluteWeek).filter(c->c.club().equals(club)).isPresent();
    }
    /** Lists a club's contracts that end within the warning horizon.
     * @param state contracts
     * @param club employer
     * @param absoluteWeek current career week
     * @return effective contracts with at most {@link #WARNING_WEEKS} weeks left including this one, by end week then player
     */
    public static List<PlayerContract> expiring(ContractState state,ClubId club,int absoluteWeek) {
        return state.forClub(club).stream().filter(c->c.effectiveAt(absoluteWeek)&&c.endWeek()-absoluteWeek<=WARNING_WEEKS)
            .sorted(Comparator.comparingInt(PlayerContract::endWeek).thenComparing(PlayerContract::player)).toList();
    }
}
