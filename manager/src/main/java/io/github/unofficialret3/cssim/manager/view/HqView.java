package io.github.unofficialret3.cssim.manager.view;
import io.github.unofficialret3.cssim.manager.career.CareerState;
import io.github.unofficialret3.cssim.manager.management.ManagementService;
import java.util.*;
/** The human club's headquarters training facility as the Headquarters tab shows it.
 * @param available whether headquarters exist in this career (large world with a managed club)
 * @param level built level
 * @param maxLevel highest level
 * @param levels one row per level with its price and effect
 * @param nextCostCents price of the next level, empty at the highest
 * @param cashCents current cash
 * @param qualityBonus training quality points the built levels add to the club's coaching
 * @param xpBonusPercent resulting extra development gain in percent
 */
public record HqView(boolean available,int level,int maxLevel,List<LevelRow> levels,Optional<Long> nextCostCents,long cashCents,int qualityBonus,double xpBonusPercent) {
    /** One level of the facility.
     * @param level level number, starting at 1
     * @param costCents price
     * @param qualityBonus total quality points at this level
     * @param xpBonusPercent total extra development gain in percent at this level
     * @param built whether it is built
     */
    public record LevelRow(int level,long costCents,int qualityBonus,double xpBonusPercent,boolean built) { }
    /** Copies the list.
     * @throws NullPointerException if input is null
     */
    public HqView { levels=List.copyOf(levels);Objects.requireNonNull(nextCostCents); }
    /** Projects the headquarters.
     * @param career current career
     * @return view; an empty one with {@code available} false without a managed club in the large world
     */
    public static HqView of(CareerState career) {
        if(!ManagementService.available(career))return new HqView(false,0,0,List.of(),Optional.empty(),0,0,0);
        var r=ManagementService.rules(career);int level=career.management().hqLevel();var divisor=career.season().developmentRules().coachQualityDivisor();
        var rows=new ArrayList<LevelRow>();
        for(int i=1;i<=r.hqMaxLevel();i++)rows.add(new LevelRow(i,r.hqCostCents().get(i-1),i*r.hqQualityPerLevel(),100.0*i*r.hqQualityPerLevel()/divisor,i<=level));
        return new HqView(true,level,r.hqMaxLevel(),rows,ManagementService.nextHqCost(career),career.season().finance().ledger(career.season().controlledClub().orElseThrow()).cash(),ManagementService.hqQualityBonus(career),100.0*ManagementService.hqQualityBonus(career)/divisor);
    }
}
