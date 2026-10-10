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
 */
public record PrototypeRules(int schemaVersion,String generatorVersion,int teams,int weeks,int bestOf,int initialRating,int rankingK,int rankingScale,FinanceRules finance) {
    /** Rejects unsupported or invalid rules before generation.
     * @throws IllegalArgumentException if values are unsupported or invalid
     */
    public PrototypeRules {
        if(schemaVersion!=2||!"world-generation-v1".equals(generatorVersion)||teams!=8||weeks!=4||!java.util.List.of(1,3,5).contains(bestOf)||initialRating<0||rankingK<=0||rankingScale<=0||finance==null)throw new IllegalArgumentException("Invalid prototype rules");
    }
}
