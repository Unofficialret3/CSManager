package io.github.unofficialret3.cssim.manager.transfer;
import io.github.unofficialret3.cssim.manager.world.CareerPlayer;
/** Market value of a player from his wage, skill, age and won trophies; AI clubs ask this as a transfer fee in the large world.
 * Every coefficient is a review proposal. The value is a pure function, so a buyer and a seller always agree on it. */
public final class PlayerValue {
    /** Weeks of wage that the fee of an average prime-age player corresponds to. */
    public static final int FEE_WEEKS=8;
    /** Highest number of trophy points that still raises the value. */
    public static final int MAX_TROPHY_POINTS=10;
    /** Statics only. */
    private PlayerValue() { }
    /** Mean of the ten match attributes.
     * @param player the career
     * @return skill in [0,100]
     * @throws NullPointerException if player is null
     */
    public static double skill(CareerPlayer player) {
        var a=player.attributes();return (a.aim()+a.rifling()+a.awping()+a.reaction()+a.gameSense()+a.consistency()+a.communication()+a.discipline()+a.leadership()+a.composure())/10.0;
    }
    /** Multiplier for skill: 1 at a mean of 60, rising 1 per 60 points, within [0.5,2].
     * @param skill mean attribute
     * @return multiplier
     */
    public static double skillFactor(double skill) { return Math.clamp(1+(skill-60)/60.0,0.5,2.0); }
    /** Multiplier for age: young players are worth more for their growth, veterans less.
     * @param age age in years
     * @return multiplier in [0.4,1.4]
     */
    public static double ageFactor(int age) { return age<=19?1.4:age<=24?1.2:age<=28?1.0:age<=31?0.7:0.4; }
    /** Multiplier for titles: plus ten percent per trophy point, up to {@value #MAX_TROPHY_POINTS} points.
     * @param trophyPoints won titles, a Major counting three
     * @return multiplier in [1,2]
     */
    public static double trophyFactor(int trophyPoints) { return 1+0.10*Math.min(Math.max(0,trophyPoints),MAX_TROPHY_POINTS); }
    /** Computes the fee a selling club asks.
     * @param player the career
     * @param weeklyWageCents his current weekly wage
     * @param trophyPoints titles he won, a Major counting three
     * @return fee in cents, at least one week of wage
     * @throws NullPointerException if player is null
     * @throws ArithmeticException if the amount overflows
     */
    public static long fee(CareerPlayer player,long weeklyWageCents,int trophyPoints) {
        double factor=skillFactor(skill(player))*ageFactor(player.age())*trophyFactor(trophyPoints);
        return Math.max(weeklyWageCents,Math.round(Math.multiplyExact(weeklyWageCents,(long)FEE_WEEKS)*factor));
    }
}
