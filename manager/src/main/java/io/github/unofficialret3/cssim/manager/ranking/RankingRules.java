package io.github.unofficialret3.cssim.manager.ranking;
import io.github.unofficialret3.cssim.manager.data.PrototypeRules;
/** Team ranking parameters, distinct from player-statistics rating.
 * @param initial initial rating
 * @param k maximum change per BO
 * @param scale expectation scale
 * @param cap highest reachable rating, or 0 for none (legacy); with a cap every loser loses at least one point and nobody drops below zero
 * @param stable whether equal ratings keep the order they had before, so a club passes another only with strictly more points
 */
public record RankingRules(int initial,int k,int scale,int cap,boolean stable) {
    /** Validates ranking parameters.
     * @throws IllegalArgumentException if initial is negative, k/scale is nonpositive or the cap is below the initial value of a capped table
     */
    public RankingRules { if(initial<0||k<=0||scale<=0||cap<0||cap>0&&initial>cap)throw new IllegalArgumentException("Invalid ranking rules"); }
    /** Creates the legacy rules: no cap, ties by club identity.
     * @param initial initial rating
     * @param k maximum change per BO
     * @param scale expectation scale
     */
    public RankingRules(int initial,int k,int scale) { this(initial,k,scale,0,false); }
    /** Derives the ranking rules of a rule card.
     * @param rules card; a large-world card yields the capped, stable variant
     * @return rules for the career's ranking table
     * @throws NullPointerException if rules is null
     */
    public static RankingRules of(PrototypeRules rules) {
        return rules.world().map(w->new RankingRules(rules.initialRating(),rules.rankingK(),rules.rankingScale(),w.rankingCap(),true)).orElseGet(()->new RankingRules(rules.initialRating(),rules.rankingK(),rules.rankingScale()));
    }
}
