package io.github.unofficialret3.cssim.manager.view;
import io.github.unofficialret3.cssim.manager.career.CareerState;
import io.github.unofficialret3.cssim.manager.management.*;
import io.github.unofficialret3.cssim.manager.world.*;
import java.util.*;
/** The human club's scouting department as the Scouting tab shows it.
 * @param available whether scouting exists in this career (large world with a managed club)
 * @param level department level
 * @param maxLevel highest level
 * @param nextLevelCostCents price of the next level, empty at the highest
 * @param capacity orders that can run at once
 * @param orderCostCents price of one order
 * @param orders running orders, in the order they were given
 * @param reports what is known about scouted players, most recent first
 * @param cashCents current cash
 */
public record ScoutingView(boolean available,int level,int maxLevel,Optional<Long> nextLevelCostCents,int capacity,long orderCostCents,List<OrderRow> orders,List<ReportRow> reports,long cashCents) {
    /** A running order.
     * @param player scouted career
     * @param name display name
     * @param club employer or empty for a free agent
     * @param weeksDone weeks of work so far
     * @param margin current half-width of the interval
     * @param nextMargin half-width after the next week
     */
    public record OrderRow(CareerPlayerId player,String name,Optional<ClubId> club,int weeksDone,int margin,int nextMargin) { }
    /** What is known about a player.
     * @param player career
     * @param name display name
     * @param club employer or empty for a free agent
     * @param margin half-width of the estimate interval
     * @param week absolute week of the last improvement
     * @param complete whether the department cannot narrow it further
     */
    public record ReportRow(CareerPlayerId player,String name,Optional<ClubId> club,int margin,int week,boolean complete) { }
    /** Copies lists.
     * @throws NullPointerException if input is null
     */
    public ScoutingView { orders=List.copyOf(orders);reports=List.copyOf(reports);Objects.requireNonNull(nextLevelCostCents); }
    /** Projects the department.
     * @param career current career
     * @return view; for a career without scouting, an empty one with {@code available} false
     */
    public static ScoutingView of(CareerState career) {
        if(!ManagementService.available(career))return new ScoutingView(false,0,0,Optional.empty(),0,0,List.of(),List.of(),0);
        var r=ManagementService.rules(career);var m=career.management();var world=career.season().world();var club=career.season().controlledClub().orElseThrow();
        var orders=new ArrayList<OrderRow>();
        for(var o:m.orders()) {
            int now=m.marginOf(o.player(),r.startMargin());int next=Math.max(r.floorMarginByLevel().get(m.level()),now-r.stepPerWeekByLevel().get(m.level()));
            orders.add(new OrderRow(o.player(),world.player(o.player()).name(),world.ownerOf(o.player()),o.weeksDone(),now,next));
        }
        var reports=new ArrayList<ReportRow>();
        for(var rep:m.reports())reports.add(new ReportRow(rep.player(),world.player(rep.player()).name(),world.ownerOf(rep.player()),rep.margin(),rep.week(),rep.complete()));
        reports.sort(Comparator.comparingInt(ReportRow::week).reversed().thenComparing(ReportRow::player));
        return new ScoutingView(true,m.level(),r.maxLevel(),ManagementService.nextLevelCost(career),r.capacity(m.level()),r.orderCostCents(),orders,reports,career.season().finance().ledger(club).cash());
    }
}
