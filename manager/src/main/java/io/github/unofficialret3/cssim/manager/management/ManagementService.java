package io.github.unofficialret3.cssim.manager.management;
import io.github.unofficialret3.cssim.manager.career.CareerState;
import io.github.unofficialret3.cssim.manager.finance.FinanceService;
import io.github.unofficialret3.cssim.manager.season.SeasonPhase;
import io.github.unofficialret3.cssim.manager.transfer.OfferService;
import io.github.unofficialret3.cssim.manager.world.*;
import java.util.*;
/** Scouting of the human club: building the department, giving and cancelling orders, and the weekly progress that narrows the estimate intervals of other clubs' players.
 * The true values of the players never change; scouting only changes what the human club is shown. Every payment comes out of the Operations pot first and must leave the
 * liquidity reserve intact, exactly like a signing. Only the large world has scouting. The methods return the career without bumping the revision; the coordinator publishes one revision per command. */
public final class ManagementService {
    /** Statics only. */
    private ManagementService() { }
    /** The rules of this career: frozen at its first scouting or headquarters decision.
     * @param career current career
     * @return rule card
     */
    public static ManagementRules rules(CareerState career) { return career.management().rules(); }
    /** Tells whether the career has a scouting department to manage.
     * @param career current career
     * @return true in the large world with a controlled club
     */
    public static boolean available(CareerState career) { return career.season().rules().largeWorld()&&career.season().controlledClub().isPresent(); }
    /** Margin the human club has for a player: the narrowed one, or the rule's start margin.
     * @param career current career
     * @param player any career of the world
     * @return half-width of the estimate interval in skill points
     */
    public static int marginOf(CareerState career,CareerPlayerId player) { return career.management().marginOf(player,rules(career).startMargin()); }
    /** Price of the next department level, if there is one.
     * @param career current career
     * @return cents, empty at the highest level
     */
    public static Optional<Long> nextLevelCost(CareerState career) { var r=rules(career);return career.management().level()>=r.maxLevel()?Optional.empty():Optional.of(r.levelCostCents().get(career.management().level())); }
    /** Builds the next department level.
     * @param career current career
     * @return career with the higher level and the payment booked
     * @throws IllegalArgumentException if there is no scouting, the level is the highest, the phase forbids it or the payment would break the liquidity reserve
     */
    public static CareerState upgrade(CareerState career) {
        var club=requireManager(career);var cost=nextLevelCost(career).orElseThrow(()->new IllegalArgumentException("The scouting department is at its highest level"));
        var paid=pay(career,club,"department-l"+(career.management().level()+1),cost,"Scouting department level "+(career.management().level()+1));
        var m=paid.management();return paid.withManagement(m.with(m.level()+1,m.orders(),m.reports(),m.hqLevel()));
    }
    /** Price of the next headquarters level.
     * @param career current career
     * @return cents, empty at the highest level
     */
    public static Optional<Long> nextHqCost(CareerState career) { var r=rules(career);return career.management().hqLevel()>=r.hqMaxLevel()?Optional.empty():Optional.of(r.hqCostCents().get(career.management().hqLevel())); }
    /** Builds the next level of the headquarters training facility.
     * @param career current career
     * @return career with the higher level and the payment booked
     * @throws IllegalArgumentException if there is no managed club, the level is the highest, the phase forbids it or the payment would break the liquidity reserve
     */
    public static CareerState upgradeHq(CareerState career) {
        var club=requireManager(career);var cost=nextHqCost(career).orElseThrow(()->new IllegalArgumentException("The headquarters is at its highest level"));
        var paid=pay(career,club,"hq-l"+(career.management().hqLevel()+1),cost,"Headquarters training facility level "+(career.management().hqLevel()+1));
        var m=paid.management();return paid.withManagement(m.with(m.level(),m.orders(),m.reports(),m.hqLevel()+1));
    }
    /** Training quality points the headquarters adds to the human club's coaching.
     * @param career current career
     * @return points, 0 without headquarters
     */
    public static int hqQualityBonus(CareerState career) { return career.management().hqLevel()*rules(career).hqQualityPerLevel(); }
    /** Gives a scouting order for one player of another club or a free agent.
     * @param career current career
     * @param player the player to scout
     * @return career with the order running and its price booked
     * @throws IllegalArgumentException if there is no scouting, the player is unknown, retired or the club's own, an order already runs, the department is fully occupied, the player is already as precise as the department can make him, or the payment would break the liquidity reserve
     */
    public static CareerState order(CareerState career,CareerPlayerId player) {
        var club=requireManager(career);var r=rules(career);var m=career.management();var world=career.season().world();
        world.player(player);
        if(career.archivedPlayer(player).isPresent())throw new IllegalArgumentException("The player has left the game");
        if(world.ownerOf(player).equals(Optional.of(club)))throw new IllegalArgumentException("Your own players are known exactly");
        if(m.orderFor(player).isPresent())throw new IllegalArgumentException("A scouting order for this player is already running");
        if(m.orders().size()>=r.capacity(m.level()))throw new IllegalArgumentException("Every scouting slot is busy ("+r.capacity(m.level())+" at department level "+m.level()+")");
        if(m.marginOf(player,r.startMargin())<=r.floorMarginByLevel().get(m.level()))throw new IllegalArgumentException("The department cannot narrow this player further");
        int n=(int)career.season().finance().ledger(club).entries().stream().filter(e->e.id().startsWith("ops-scout-"+player.value()+"-")).count();
        var paid=pay(career,club,"scout-"+player.value()+"-n"+n,r.orderCostCents(),"Scouting "+player.value());
        var orders=new ArrayList<>(m.orders());orders.add(new ManagementState.Order(player,paid.season().absoluteWeek(),0));
        return paid.withManagement(m.with(m.level(),orders,m.reports(),m.hqLevel()));
    }
    /** Stops a scouting order; the price is not refunded and what has been learned stays.
     * @param career current career
     * @param player scouted player
     * @return career without that order
     * @throws IllegalArgumentException if there is no scouting or no such order
     */
    public static CareerState cancel(CareerState career,CareerPlayerId player) {
        requireManager(career);var m=career.management();
        if(m.orderFor(player).isEmpty())throw new IllegalArgumentException("No such scouting order");
        var orders=new ArrayList<>(m.orders());orders.removeIf(o->o.player().equals(player));
        return career.withManagement(m.with(m.level(),orders,m.reports(),m.hqLevel()));
    }
    /** Lets every running order work for one more week: the interval of its player narrows by the department's step down to its floor; a finished order is closed.
     * Called when a week has opened. Orders for players that left the game or joined the human club are dropped.
     * @param career career whose week has just advanced
     * @return career with the progress applied; the same instance when nothing runs
     */
    public static CareerState advance(CareerState career) {
        var m=career.management();if(m.orders().isEmpty()||!available(career))return career;
        var r=rules(career);var club=career.season().controlledClub().orElseThrow();int week=career.season().absoluteWeek();
        int step=r.stepPerWeekByLevel().get(m.level()),floor=r.floorMarginByLevel().get(m.level());
        var orders=new ArrayList<ManagementState.Order>();var reports=new ArrayList<>(m.reports());
        for(var o:m.orders()) {
            if(career.archivedPlayer(o.player()).isPresent()||career.season().world().ownerOf(o.player()).equals(Optional.of(club)))continue;
            int before=m.marginOf(o.player(),r.startMargin());int after=Math.max(floor,before-step);
            reports.removeIf(x->x.player().equals(o.player()));reports.add(new ManagementState.Report(o.player(),after,week,after<=floor));
            if(after>floor)orders.add(new ManagementState.Order(o.player(),o.startWeek(),o.weeksDone()+1));
        }
        return career.withManagement(m.with(m.level(),orders,reports,m.hqLevel()));
    }
    /** Checks that scouting applies and the phase allows spending, and returns the human club. */
    private static ClubId requireManager(CareerState career) {
        if(!available(career))throw new IllegalArgumentException("Scouting exists only for a managed club in the large world");
        var phase=career.season().phase();
        if(phase!=SeasonPhase.MATCH_PENDING&&phase!=SeasonPhase.TOURNAMENT_REPORT&&phase!=SeasonPhase.SEASON_FINISHED)throw new IllegalArgumentException("Scouting cannot be changed now");
        return career.season().controlledClub().orElseThrow();
    }
    /** Books a payment if the club keeps its liquidity reserve afterwards. */
    private static CareerState pay(CareerState career,ClubId club,String key,long cost,String memo) {
        var season=career.season();int now=season.absoluteWeek();
        long reserve=OfferService.reserve(career,club,now+career.transfers().rules().reserveHorizonWeeks());
        if(season.finance().ledger(club).cash()-cost<reserve)throw new IllegalArgumentException("Cash would not cover the liquidity reserve after this payment");
        var finance=FinanceService.bookOperations(season.finance(),club,now,"ops-"+key+"-w"+now,cost,memo);
        return career.withSeasonInPlace(season.withMarketInPlace(season.world(),season.contracts(),finance));
    }
    /** Pays the board's cash bonus for every goal that was met when the season ended. Called once, in the revision in which the season becomes finished.
     * @param career career whose season has just finished
     * @return career with the bonuses booked; the same instance without a managed club in the large world
     */
    public static CareerState awardBoardBonuses(CareerState career) {
        if(!available(career))return career;
        return awardBoardBonuses(career,career.season().controlledClub().orElseThrow());
    }
    /** Pays the board's bonuses of one club for the finished season; split from {@link #awardBoardBonuses(CareerState)} so the payment rule can be checked on any club.
     * @param career career whose season is finished
     * @param club club to pay
     * @return career with the bonuses booked; the same instance if the season is not finished or no goal was met
     * @throws IllegalArgumentException if the club is unknown
     */
    public static CareerState awardBoardBonuses(CareerState career,ClubId club) {
        if(career.season().phase()!=SeasonPhase.SEASON_FINISHED)return career;
        var season=career.season();var bonus=rules(career).boardBonusCents();var finance=season.finance();int week=season.absoluteWeek();
        var keys=List.of("RANK","WINS","SOLVENCY");
        for(var goal:io.github.unofficialret3.cssim.manager.view.BoardGoalsView.of(career,club).goals()) {
            int i=keys.indexOf(goal.key());
            if(goal.status()==io.github.unofficialret3.cssim.manager.view.BoardGoalsView.Status.MET&&bonus.get(i)>0)
                finance=FinanceService.bookBoardBonus(finance,club,week,"board-s"+season.seasonIndex()+"-"+goal.key(),bonus.get(i),"Board bonus: "+goal.text());
        }
        return finance==season.finance()?career:career.withSeasonInPlace(season.withMarketInPlace(season.world(),season.contracts(),finance));
    }
    /** Adds the headquarters bonus to the human club's frozen coaching: its coach gets more quality (at most 100), a club without a coach receives a plain assignment.
     * @param career career whose training week has just been frozen
     * @return career with the adjusted assignments; the same instance without headquarters or managed club
     */
    public static CareerState applyHqToFrozenTraining(CareerState career) {
        int bonus=hqQualityBonus(career);var season=career.season();
        if(bonus==0||!available(career)||!season.trainingFrozen())return career;
        var club=season.controlledClub().orElseThrow();var list=new ArrayList<io.github.unofficialret3.cssim.manager.development.DevelopmentService.CoachAssignment>();boolean found=false;
        for(var c:season.trainingCoaches()) {
            if(c.club().equals(club)) { found=true;list.add(new io.github.unofficialret3.cssim.manager.development.DevelopmentService.CoachAssignment(club,Math.min(100,c.quality()+bonus),c.specialty(),c.specialtyQuality())); }
            else list.add(c);
        }
        if(!found)list.add(new io.github.unofficialret3.cssim.manager.development.DevelopmentService.CoachAssignment(club,Math.min(100,bonus),Optional.empty(),0));
        list.sort(Comparator.comparing(c->c.club().value()));
        return career.withSeasonInPlace(season.withTrainingCoachesInPlace(list));
    }
    /** Sets how the human club's automatic veto behaves.
     * @param career current career
     * @param bans maps to ban whenever it is the club's turn, most wanted first
     * @param picks maps to pick whenever it is the club's turn, most wanted first
     * @return career with the preferences saved
     * @throws IllegalArgumentException if there is no controlled club, a map is not in the pool, appears twice or is both banned and picked
     */
    public static CareerState setVetoPreferences(CareerState career,List<String> bans,List<String> picks) {
        if(career.season().controlledClub().isEmpty())throw new IllegalArgumentException("No club is controlled");
        var known=career.season().mapIds();
        for(var m:bans)if(!known.contains(m))throw new IllegalArgumentException("Unknown map: "+m);
        for(var m:picks)if(!known.contains(m))throw new IllegalArgumentException("Unknown map: "+m);
        return career.withManagement(career.management().withVeto(new ManagementState.VetoPreferences(bans,picks)));
    }
}
