package io.github.unofficialret3.cssim.manager.contracts;
import io.github.unofficialret3.cssim.manager.finance.SalaryAgreement;
import io.github.unofficialret3.cssim.manager.world.*;
import java.util.*;
/** Pure contract rules: projection of wages, expiry, signing and eligibility. */
public final class ContractService {
    /** Weeks before expiry at which warnings begin. */
    public static final int WARNING_WEEKS=2;
    /** Stateless service. */
    private ContractService() { }
    /** Projects the wage agreements paid when a week opens; the only source finance may use.
     * @param state contracts
     * @param absoluteWeek career week
     * @return agreements of contracts effective in that week, in signing order
     * @throws NullPointerException if state is null
     */
    public static List<SalaryAgreement> salaries(ContractState state,int absoluteWeek) {
        return state.active().stream().filter(c->c.effectiveAt(absoluteWeek)).map(c->new SalaryAgreement(c.player(),c.club(),c.weeklyCents())).toList();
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
        var gone=expiredBy(state,absoluteWeek);if(gone.isEmpty())return state;
        var ended=new ArrayList<>(state.ended());ended.addAll(gone);
        return new ContractState(state.active().stream().filter(c->c.endWeek()>absoluteWeek).toList(),ended);
    }
    /** Adds a contract after checking it against the single-employer rule.
     * @param state contracts
     * @param contract new employment
     * @return new state
     * @throws NullPointerException if an argument is null
     * @throws IllegalArgumentException if the id repeats or the player already has an overlapping contract
     */
    public static ContractState sign(ContractState state,PlayerContract contract) {
        Objects.requireNonNull(contract);var list=new ArrayList<>(state.active());list.add(contract);return new ContractState(list,state.ended());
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
        return new ContractState(kept,ended);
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
