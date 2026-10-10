package io.github.unofficialret3.cssim.manager.ranking;
/** Team ranking parameters, distinct from player-statistics rating.
 * @param initial initial rating
 * @param k maximum change per BO
 * @param scale expectation scale
 */
public record RankingRules(int initial,int k,int scale) {
    /** Validates ranking parameters.
     * @throws IllegalArgumentException if initial is negative or k/scale is nonpositive
     */
    public RankingRules { if(initial<0||k<=0||scale<=0)throw new IllegalArgumentException("Invalid ranking rules"); }
}
