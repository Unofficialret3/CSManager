package io.github.unofficialret3.cssim.manager.data;
import io.github.unofficialret3.cssim.manager.finance.FinanceRules;
/** Versioned rules for the first headless month; money rules arrive with schema version 2.
 * @param schemaVersion supported content schema
 * @param generatorVersion supported deterministic generation version
 * @param teams number of clubs
 * @param weeks number of weekly tournaments
 * @param bestOf series length
 * @param initialRating initial team ranking
 * @param rankingK maximum rating change
 * @param rankingScale Elo expectation scale
 * @param finance cent-based money rules
 * @param world large-world rules; empty for the legacy eight-team, four-week card
 */
public record PrototypeRules(int schemaVersion,String generatorVersion,int teams,int weeks,int bestOf,int initialRating,int rankingK,int rankingScale,FinanceRules finance,java.util.Optional<WorldRules> world) {
    /** Rejects unsupported or invalid rules before generation.
     * @throws IllegalArgumentException if values are unsupported or invalid
     */
    public PrototypeRules {
        java.util.Objects.requireNonNull(world);
        boolean legacy=world.isEmpty()&&schemaVersion==2&&"world-generation-v1".equals(generatorVersion)&&teams==8&&weeks==4;
        boolean large=world.isPresent()&&schemaVersion==3&&"world-generation-v2".equals(generatorVersion)&&teams==world.get().teams()&&weeks==world.get().seasonWeeks();
        if(!(legacy||large)||!java.util.List.of(1,3,5).contains(bestOf)||initialRating<0||rankingK<=0||rankingScale<=0||finance==null)throw new IllegalArgumentException("Invalid prototype rules");
    }
    /** Creates the legacy eight-team rules without a large world.
     * @param schemaVersion supported content schema
     * @param generatorVersion supported deterministic generation version
     * @param teams number of clubs
     * @param weeks number of weekly tournaments
     * @param bestOf series length
     * @param initialRating initial team ranking
     * @param rankingK maximum rating change
     * @param rankingScale Elo expectation scale
     * @param finance cent-based money rules
     */
    public PrototypeRules(int schemaVersion,String generatorVersion,int teams,int weeks,int bestOf,int initialRating,int rankingK,int rankingScale,FinanceRules finance) {
        this(schemaVersion,generatorVersion,teams,weeks,bestOf,initialRating,rankingK,rankingScale,finance,java.util.Optional.empty());
    }
    /** Tells whether the large world with tiers and the 26-week calendar is active.
     * @return true if world rules are present
     */
    public boolean largeWorld() { return world.isPresent(); }
}
