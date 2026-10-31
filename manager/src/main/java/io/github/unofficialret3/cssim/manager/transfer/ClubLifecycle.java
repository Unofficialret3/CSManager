package io.github.unofficialret3.cssim.manager.transfer;
import io.github.unofficialret3.cssim.manager.career.CareerState;
import io.github.unofficialret3.cssim.manager.contracts.ContractService;
import io.github.unofficialret3.cssim.manager.finance.FinanceService;
import io.github.unofficialret3.cssim.manager.season.SeasonPhase;
import io.github.unofficialret3.cssim.manager.world.*;
import java.util.*;
/** The two ways a club sheds its past: a player is let go, or an insolvent AI club is rebooted as a new team under the same identity.
 * Both end contracts after the already paid week, with no refund and no severance. Revisions are left unchanged for the caller. */
public final class ClubLifecycle {
    /** Statics only. */
    private ClubLifecycle() { }
    /** Releases a registered player into free agency.
     * @param career current career
     * @param club releasing club
     * @param player registered player; if he is in the lineup his slot stays as a visible repair place
     * @return career without that registration and with his contract in history
     * @throws NullPointerException if an argument is null
     * @throws IllegalArgumentException if the player is not registered with the club
     */
    public static CareerState release(CareerState career,ClubId club,CareerPlayerId player) {
        var season=career.season();var c=season.world().club(club);
        if(!c.registeredRoster().contains(Objects.requireNonNull(player)))throw new IllegalArgumentException("Player is not registered with the club");
        var finance=season.finance();int now=season.absoluteWeek();
        // The human club pays a severance of up to four weeks of wage (never more than the weeks left) when it releases a player in the large world; AI releases happen only in financial distress and stay free.
        if(season.rules().largeWorld()&&season.controlledClub().equals(Optional.of(club))) {
            long cents=severance(season.contracts(),club,player,now);
            if(cents>0) {
                if(finance.ledger(club).cash()<cents)throw new IllegalArgumentException("Releasing "+season.world().player(player).name()+" costs a severance of "+cents/100+" € but the club has only "+finance.ledger(club).cash()/100+" €");
                finance=FinanceService.bookSeverance(finance,club,now,player,cents);
            }
        }
        var world=RosterService.unregisterForRepair(season.world(),club,player);var contracts=ContractService.terminate(season.contracts(),player,club,now+1);
        return career.withSeasonInPlace(season.withMarketInPlace(world,contracts,finance));
    }
    /** Weeks of wage a released player is paid off with at most. */
    public static final int SEVERANCE_WEEKS=4;
    /** The severance a club owes for releasing a player now.
     * @param contracts current contracts
     * @param club releasing club
     * @param player released player
     * @param now absolute week of the release
     * @return cents: the weekly wage times the weeks left in the contract, at most {@value #SEVERANCE_WEEKS} weeks; 0 without a running contract
     */
    public static long severance(io.github.unofficialret3.cssim.manager.contracts.ContractState contracts,ClubId club,CareerPlayerId player,int now) {
        return contracts.active().stream().filter(x->x.player().equals(player)&&x.club().equals(club)).mapToLong(x->x.weeklyCents()*Math.max(0,Math.min(SEVERANCE_WEEKS,x.endWeek()-(now+1)))).max().orElse(0);
    }
    /** Capital multiple of the opening cash for a rebooted club: at least the configured factor, and enough that the liquidity reserve of a full roster of
     * upper-quartile free agents is covered, so the new team can actually sign five players instead of being dissolved again. */
    private static int capitalFactor(CareerState career,ClubId club) {
        var season=career.season();var rules=career.transfers().rules();
        var wages=season.world().players().stream().filter(p->season.world().ownerOf(p.id()).isEmpty()&&career.archivedPlayer(p.id()).isEmpty()).mapToLong(p->OfferService.minimumWeeklyCents(career,p,club)).sorted().toArray();
        long quartile=wages.length==0?0:wages[Math.min(wages.length-1,wages.length*3/4)];
        long needed=Math.multiplyExact(Math.multiplyExact(quartile,(long)rules.maxRegistered()),(long)(rules.reserveHorizonWeeks()+2));
        long start=Math.max(1,season.rules().finance().startCash());
        return (int)Math.max(season.economy().rebootCapitalFactor(),(needed+start-1)/start);
    }
    /** Dissolves an insolvent AI club and starts a new team under the same club identity: all its players become free agents, its coach and open offers end,
     * its debts are written off and one marked cash injection brings its cash to the opening cash so that it can sign new players.
     * @param career current career at a boundary where no series of the current week has begun
     * @param club AI club
     * @return career with the reboot recorded in the market history
     * @throws NullPointerException if an argument is null
     * @throws IllegalArgumentException if the club is the human club, unknown, or a series of this week has begun
     */
    public static CareerState reboot(CareerState career,ClubId club) {
        var season=career.season();season.world().club(club);
        if(season.controlledClub().equals(Optional.of(club)))throw new IllegalArgumentException("The human club is never dissolved");
        boolean idle=season.phase()==SeasonPhase.TOURNAMENT_REPORT||season.phase()==SeasonPhase.SEASON_FINISHED||season.phase()==SeasonPhase.MATCH_PENDING&&!season.trainingFrozen();
        if(!idle)throw new IllegalArgumentException("A club can only be rebooted between tournaments");
        int now=season.absoluteWeek();var world=season.world();var contracts=season.contracts();
        for(var p:world.club(club).registeredRoster()) { contracts=ContractService.terminate(contracts,p,club,now+1);world=RosterService.unregisterForRepair(world,club,p); }
        contracts=ContractService.releaseCoach(contracts,club,now+1);
        String name=world.club(club).name().replaceAll(" \\(new team, week \\d+\\)$","")+" (new team, week "+now+")";
        world=RosterService.dissolve(world,club,name);
        var finance=FinanceService.rebootClub(season.finance(),club,now,season.rules().finance(),capitalFactor(career,club));
        var remaining=new ArrayList<ContractOffer>();var outcomes=new ArrayList<OfferOutcome>();
        for(var o:career.transfers().open()) { if(o.buyer().equals(club)||o.seller().equals(Optional.of(club)))outcomes.add(new OfferOutcome(o.id(),false,"club rebooted",now));else remaining.add(o); }
        outcomes.add(new OfferOutcome("reboot-"+club.value()+"-w"+now,false,"club rebooted after insolvency; new team with cash injection",now));
        return career.withSeasonInPlace(season.withMarketInPlace(world,contracts,finance)).withTransfers(career.transfers().withOpen(remaining,outcomes));
    }
}
