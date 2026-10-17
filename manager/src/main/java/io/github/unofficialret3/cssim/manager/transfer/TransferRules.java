package io.github.unofficialret3.cssim.manager.transfer;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
/** Versioned market rules of the first prototype; every number is a review proposal, not approved balance.
 * @param schemaVersion supported rule version
 * @param defaultDurationWeeks suggested contract length in weeks
 * @param minDurationWeeks shortest legal contract in weeks
 * @param maxDurationWeeks longest legal contract in weeks
 * @param reserveHorizonWeeks weeks after the current one that cash must keep covering
 * @param freeAgentPool free agents generated at career start
 * @param prospectsPerWindow new prospects per transfer window
 * @param minimumWageBase base of the weekly minimum wage in cents
 * @param minimumWagePerSkill cents added per point of mean attribute
 * @param minimumWagePerAmbition cents added per point of ambition
 * @param maxRegistered registered players per club
 * @param offerValidityWeeks weeks an offer stays valid, counted from its submission week
 * @param wageSkillPivot mean skill at which the skill part of the minimum wage equals {@code minimumWagePerSkill * pivot}; 0 keeps the linear legacy formula
 * @param wageGrowthPermille growth of the skill part per skill point above the pivot, in thousandths (110 = 11 % more per point); 0 for the linear formula
 */
public record TransferRules(int schemaVersion,int defaultDurationWeeks,int minDurationWeeks,int maxDurationWeeks,int reserveHorizonWeeks,int freeAgentPool,int prospectsPerWindow,
                            long minimumWageBase,long minimumWagePerSkill,long minimumWagePerAmbition,int maxRegistered,int offerValidityWeeks,int wageSkillPivot,int wageGrowthPermille) {
    /** Canonical field order shared by JSON reading, writing and hashing. */
    static final List<String> KEYS=List.of("schemaVersion","defaultDurationWeeks","minDurationWeeks","maxDurationWeeks","reserveHorizonWeeks","freeAgentPool","prospectsPerWindow","minimumWageBase","minimumWagePerSkill","minimumWagePerAmbition","maxRegistered","offerValidityWeeks");
    /** Validates version and ranges.
     * @throws IllegalArgumentException if the version is unsupported or a value is out of range
     */
    public TransferRules {
        if(schemaVersion!=1||minDurationWeeks<1||maxDurationWeeks<minDurationWeeks||defaultDurationWeeks<minDurationWeeks||defaultDurationWeeks>maxDurationWeeks||reserveHorizonWeeks<0||freeAgentPool<0||prospectsPerWindow<0
            ||minimumWageBase<0||minimumWagePerSkill<0||minimumWagePerAmbition<0||maxRegistered<5||maxRegistered>7||offerValidityWeeks<1
            ||wageSkillPivot<0||wageSkillPivot>100||wageGrowthPermille<0||wageGrowthPermille>500||(wageSkillPivot==0)!=(wageGrowthPermille==0))throw new IllegalArgumentException("Invalid transfer rules");
    }
    /** Creates rules with the linear legacy minimum-wage formula.
     * @param schemaVersion supported rule version
     * @param defaultDurationWeeks suggested contract length in weeks
     * @param minDurationWeeks shortest legal contract in weeks
     * @param maxDurationWeeks longest legal contract in weeks
     * @param reserveHorizonWeeks weeks after the current one that cash must keep covering
     * @param freeAgentPool free agents generated at career start
     * @param prospectsPerWindow new prospects per transfer window
     * @param minimumWageBase base of the weekly minimum wage in cents
     * @param minimumWagePerSkill cents added per point of mean attribute
     * @param minimumWagePerAmbition cents added per point of ambition
     * @param maxRegistered registered players per club
     * @param offerValidityWeeks weeks an offer stays valid
     */
    public TransferRules(int schemaVersion,int defaultDurationWeeks,int minDurationWeeks,int maxDurationWeeks,int reserveHorizonWeeks,int freeAgentPool,int prospectsPerWindow,long minimumWageBase,long minimumWagePerSkill,long minimumWagePerAmbition,int maxRegistered,int offerValidityWeeks) {
        this(schemaVersion,defaultDurationWeeks,minDurationWeeks,maxDurationWeeks,reserveHorizonWeeks,freeAgentPool,prospectsPerWindow,minimumWageBase,minimumWagePerSkill,minimumWagePerAmbition,maxRegistered,offerValidityWeeks,0,0);
    }
    /** Multiplies the money amounts of the rule card, for the large world whose card scales all legacy money by one factor.
     * @param factor positive multiplier
     * @return rules with scaled minimum-wage parameters; durations and counts are unchanged
     * @throws IllegalArgumentException if factor is below one
     * @throws ArithmeticException if an amount overflows
     */
    public TransferRules scaled(int factor) {
        if(factor<1)throw new IllegalArgumentException("Scale must be positive");
        return new TransferRules(schemaVersion,defaultDurationWeeks,minDurationWeeks,maxDurationWeeks,reserveHorizonWeeks,freeAgentPool,prospectsPerWindow,
            Math.multiplyExact(minimumWageBase,(long)factor),Math.multiplyExact(minimumWagePerSkill,(long)factor),Math.multiplyExact(minimumWagePerAmbition,(long)factor),maxRegistered,offerValidityWeeks,wageSkillPivot,wageGrowthPermille);
    }
    /** Computes a digest of the canonical rule content for provenance.
     * @return lowercase SHA-256 hex
     */
    public String contentHash() {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(TransferRulesJson.write(this).getBytes(StandardCharsets.UTF_8))); }
        catch(NoSuchAlgorithmException impossible) { throw new AssertionError(impossible); }
    }
}
