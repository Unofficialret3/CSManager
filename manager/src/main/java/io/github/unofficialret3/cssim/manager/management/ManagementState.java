package io.github.unofficialret3.cssim.manager.management;
import io.github.unofficialret3.cssim.manager.world.CareerPlayerId;
import java.util.*;
/** What the human club has found out about other players: its scouting department and the orders in progress.
 * Everything here is knowledge of the human club only; the true values of the players never change because of it.
 * @param level department level, 0 = none built yet (one slow order at a time)
 * @param orders running scouting orders, in the order they were given
 * @param reports what scouting has narrowed down, one entry per player, in the order they were first scouted
 * @param hqLevel level of the headquarters training facility, 0 = none built
 * @param frozen the rule card this career plays with, fixed at the first scouting or headquarters decision; null before that, when the bundled card applies
 * @param veto how the club's automatic map veto behaves, null for the engine's own recommendation
 */
public record ManagementState(int level,List<Order> orders,List<Report> reports,int hqLevel,ManagementRules frozen,VetoPreferences veto) {
    /** The maps the human club always wants banned and the maps it prefers to pick, each in order of priority.
     * @param bans maps to ban whenever it is the club's turn and they are still in the pool
     * @param picks maps to pick whenever it is the club's turn and they are still in the pool
     */
    public record VetoPreferences(List<String> bans,List<String> picks) {
        /** Copies the lists and rejects duplicates and overlaps.
         * @throws NullPointerException if a list is null
         * @throws IllegalArgumentException if a map appears twice or in both lists
         */
        public VetoPreferences { bans=List.copyOf(bans);picks=List.copyOf(picks);
            var all=new ArrayList<>(bans);all.addAll(picks);if(new HashSet<>(all).size()!=all.size())throw new IllegalArgumentException("A map can only have one preference"); }
        /** Tells whether nothing is preferred.
         * @return true for two empty lists
         */
        public boolean isEmpty() { return bans.isEmpty()&&picks.isEmpty(); }
    }
    /** A state without veto preferences.
     * @param level department level
     * @param orders running orders
     * @param reports known reports
     * @param hqLevel headquarters level
     * @param frozen frozen rule card or null
     */
    public ManagementState(int level,List<Order> orders,List<Report> reports,int hqLevel,ManagementRules frozen) { this(level,orders,reports,hqLevel,frozen,null); }
    /** A state without a frozen card.
     * @param level department level
     * @param orders running orders
     * @param reports known reports
     * @param hqLevel headquarters level
     */
    public ManagementState(int level,List<Order> orders,List<Report> reports,int hqLevel) { this(level,orders,reports,hqLevel,null); }
    /** A state without headquarters.
     * @param level department level
     * @param orders running orders
     * @param reports known reports
     */
    public ManagementState(int level,List<Order> orders,List<Report> reports) { this(level,orders,reports,0); }
    /** A scouting order in progress.
     * @param player scouted career
     * @param startWeek absolute week in which it was given
     * @param weeksDone weeks of work so far
     */
    public record Order(CareerPlayerId player,int startWeek,int weeksDone) {
        /** Validates the order.
         * @throws NullPointerException if the player is null
         * @throws IllegalArgumentException if the start week is below one or the progress negative
         */
        public Order { Objects.requireNonNull(player);if(startWeek<1||weeksDone<0)throw new IllegalArgumentException("Invalid scouting order"); }
    }
    /** What is known about a scouted player: his estimate interval is the true value plus or minus this margin.
     * @param player scouted career
     * @param margin half-width of the interval in skill points
     * @param week absolute week of the last improvement
     * @param complete whether the department can narrow it no further
     */
    public record Report(CareerPlayerId player,int margin,int week,boolean complete) {
        /** Validates the report.
         * @throws NullPointerException if the player is null
         * @throws IllegalArgumentException if the margin is negative or the week below one
         */
        public Report { Objects.requireNonNull(player);if(margin<0||week<1)throw new IllegalArgumentException("Invalid scouting report"); }
    }
    /** Copies the lists and validates uniqueness.
     * @throws NullPointerException if a list is null
     * @throws IllegalArgumentException if a level is negative or a player appears twice among orders or among reports
     */
    public ManagementState {
        orders=List.copyOf(orders);reports=List.copyOf(reports);
        if(level<0||hqLevel<0||orders.stream().map(Order::player).distinct().count()!=orders.size()||reports.stream().map(Report::player).distinct().count()!=reports.size())throw new IllegalArgumentException("Invalid management state");
    }
    /** The state of a club that has not scouted anything.
     * @return level 0, no orders, no reports
     */
    public static ManagementState initial() { return new ManagementState(0,List.of(),List.of()); }
    /** Tells whether this is the untouched initial state, which is not written to savegames.
     * @return true for level 0 without orders or reports
     */
    public boolean isInitial() { return level==0&&orders.isEmpty()&&reports.isEmpty()&&hqLevel==0&&frozen==null&&veto==null; }
    /** Looks up the margin the human club has for a player.
     * @param player career
     * @param startMargin margin of a player nobody scouted
     * @return the narrowed margin, or {@code startMargin}
     */
    public int marginOf(CareerPlayerId player,int startMargin) { return reports.stream().filter(r->r.player().equals(player)).mapToInt(Report::margin).findFirst().orElse(startMargin); }
    /** Finds a running order.
     * @param player career
     * @return the order, empty if none runs
     */
    public Optional<Order> orderFor(CareerPlayerId player) { return orders.stream().filter(o->o.player().equals(player)).findFirst(); }
    /** The rules of this career: the frozen card, or the bundled one while nothing has been decided yet.
     * @return rule card
     */
    public ManagementRules rules() { return frozen!=null?frozen:ManagementRules.bundled(); }
    /** A changed state that freezes the current card, so later edits of the bundled file never change a career that has started.
     * @param newLevel department level
     * @param newOrders running orders
     * @param newReports known reports
     * @param newHq headquarters level
     * @return new state
     */
    public ManagementState with(int newLevel,List<Order> newOrders,List<Report> newReports,int newHq) { return new ManagementState(newLevel,newOrders,newReports,newHq,rules(),veto); }
    /** The same state with other veto preferences.
     * @param preferences new preferences, null or empty for none
     * @return new state
     */
    public ManagementState withVeto(VetoPreferences preferences) { return new ManagementState(level,orders,reports,hqLevel,frozen,preferences==null||preferences.isEmpty()?null:preferences); }
}
