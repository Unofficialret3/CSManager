package io.github.unofficialret3.cssim.manager.development;
import java.util.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
/** Immutable versioned coefficients; targets are soft manager-only development references.
 * @param schemaVersion supported rule version
 * @param coefficients complete named coefficients in canonical order
 */
public record DevelopmentRules(int schemaVersion, Map<String,Double> coefficients) {
    /** Canonical attribute order shared by target generation and training. */
    public static final List<String> ATTRIBUTE_KEYS=List.of("aim","rifling","awping","reaction","gameSense","consistency","communication","discipline","leadership","composure");
    /** Internal canonical JSON field order prevents unordered exports. */
    static final List<String> COEFFICIENT_KEYS=List.of("weeksPerYear", "mapCount", "valueMaximum", "targetBase", "targetSpread", "initialMapKnowledge", "initialLoad", "initialMorale", "personalityBase", "personalityDivisor", "youngAgeMaximum", "primeAgeMaximum", "matureAgeMaximum", "youngAgeFactor", "primeAgeFactor", "matureAgeFactor", "olderAgeFactor", "coachBase", "coachQualityDivisor", "coachSpecialtyDivisor", "effectivenessMinimum", "loadDivisor", "moraleBase", "moraleDivisor", "attributeZeroThreshold", "attributeQuantileDivisor", "attributeQuantileScale", "trainingRate", "practiceRate", "maximumPracticeSeries", "diminishingMinimum", "softTargetFactor", "declineStartAge", "declineAnnualBase", "declineAnnualSlope", "dispositionZeroThreshold", "dispositionRate", "mapRate", "seriesLoad", "trainingSlotLoad", "recoveryLoad", "unusedSlotRecovery", "winMorale", "lossMorale", "recoveryMorale", "highLoadThreshold", "highLoadMoralePenalty");
    /** Validates supported version, complete fields and finite nonnegative coefficients.
     * @throws IllegalArgumentException if version, fields or values are invalid
     * @throws NullPointerException if coefficients or any value is null
     */
    public DevelopmentRules {
        Objects.requireNonNull(coefficients);
        if(schemaVersion!=1||!coefficients.keySet().equals(new LinkedHashSet<>(COEFFICIENT_KEYS)))throw new IllegalArgumentException("Unsupported development rules or fields");
        var copy=new LinkedHashMap<String,Double>();
        for(String key:COEFFICIENT_KEYS) {
            double value=Objects.requireNonNull(coefficients.get(key));
            if(!Double.isFinite(value)||value<0)throw new IllegalArgumentException("Invalid coefficient: "+key);
            copy.put(key,value);
        }
        coefficients=Collections.unmodifiableMap(copy);
        for(String key:List.of("weeksPerYear","mapCount","youngAgeMaximum","primeAgeMaximum","matureAgeMaximum","maximumPracticeSeries","declineStartAge")) {
            double value=copy.get(key);if(value!=StrictMath.rint(value)||value>Integer.MAX_VALUE||value<1)throw new IllegalArgumentException("Invalid integral coefficient: "+key);
        }
        if(copy.get("mapCount")!=7||copy.get("valueMaximum")!=100||copy.get("weeksPerYear")!=52)throw new IllegalArgumentException("Unsupported v1 dimensions");
        for(String key:List.of("personalityDivisor","coachQualityDivisor","coachSpecialtyDivisor","loadDivisor","moraleDivisor","attributeQuantileDivisor"))if(copy.get(key)==0)throw new IllegalArgumentException("Zero divisor: "+key);
        for(String key:List.of("initialMapKnowledge","initialLoad","initialMorale","highLoadThreshold"))if(copy.get(key)>100)throw new IllegalArgumentException("Out of range: "+key);
        for(String key:List.of("attributeZeroThreshold","dispositionZeroThreshold","effectivenessMinimum","diminishingMinimum","softTargetFactor"))if(copy.get(key)>1)throw new IllegalArgumentException("Out of range: "+key);
        if(copy.get("youngAgeMaximum")>=copy.get("primeAgeMaximum")||copy.get("primeAgeMaximum")>=copy.get("matureAgeMaximum")||copy.get("declineStartAge")<=copy.get("matureAgeMaximum"))throw new IllegalArgumentException("Invalid age bands");
    }
    /** Returns the weeksPerYear coefficient.
     * @return validated weeksPerYear value
     */
    public int weeksPerYear() { return coefficients.get("weeksPerYear").intValue(); }
    /** Returns the mapCount coefficient.
     * @return validated mapCount value
     */
    public int mapCount() { return coefficients.get("mapCount").intValue(); }
    /** Returns the valueMaximum coefficient.
     * @return validated valueMaximum value
     */
    public double valueMaximum() { return coefficients.get("valueMaximum"); }
    /** Returns the targetBase coefficient.
     * @return validated targetBase value
     */
    public double targetBase() { return coefficients.get("targetBase"); }
    /** Returns the targetSpread coefficient.
     * @return validated targetSpread value
     */
    public double targetSpread() { return coefficients.get("targetSpread"); }
    /** Returns the initialMapKnowledge coefficient.
     * @return validated initialMapKnowledge value
     */
    public double initialMapKnowledge() { return coefficients.get("initialMapKnowledge"); }
    /** Returns the initialLoad coefficient.
     * @return validated initialLoad value
     */
    public double initialLoad() { return coefficients.get("initialLoad"); }
    /** Returns the initialMorale coefficient.
     * @return validated initialMorale value
     */
    public double initialMorale() { return coefficients.get("initialMorale"); }
    /** Returns the personalityBase coefficient.
     * @return validated personalityBase value
     */
    public double personalityBase() { return coefficients.get("personalityBase"); }
    /** Returns the personalityDivisor coefficient.
     * @return validated personalityDivisor value
     */
    public double personalityDivisor() { return coefficients.get("personalityDivisor"); }
    /** Returns the youngAgeMaximum coefficient.
     * @return validated youngAgeMaximum value
     */
    public int youngAgeMaximum() { return coefficients.get("youngAgeMaximum").intValue(); }
    /** Returns the primeAgeMaximum coefficient.
     * @return validated primeAgeMaximum value
     */
    public int primeAgeMaximum() { return coefficients.get("primeAgeMaximum").intValue(); }
    /** Returns the matureAgeMaximum coefficient.
     * @return validated matureAgeMaximum value
     */
    public int matureAgeMaximum() { return coefficients.get("matureAgeMaximum").intValue(); }
    /** Returns the youngAgeFactor coefficient.
     * @return validated youngAgeFactor value
     */
    public double youngAgeFactor() { return coefficients.get("youngAgeFactor"); }
    /** Returns the primeAgeFactor coefficient.
     * @return validated primeAgeFactor value
     */
    public double primeAgeFactor() { return coefficients.get("primeAgeFactor"); }
    /** Returns the matureAgeFactor coefficient.
     * @return validated matureAgeFactor value
     */
    public double matureAgeFactor() { return coefficients.get("matureAgeFactor"); }
    /** Returns the olderAgeFactor coefficient.
     * @return validated olderAgeFactor value
     */
    public double olderAgeFactor() { return coefficients.get("olderAgeFactor"); }
    /** Returns the coachBase coefficient.
     * @return validated coachBase value
     */
    public double coachBase() { return coefficients.get("coachBase"); }
    /** Returns the coachQualityDivisor coefficient.
     * @return validated coachQualityDivisor value
     */
    public double coachQualityDivisor() { return coefficients.get("coachQualityDivisor"); }
    /** Returns the coachSpecialtyDivisor coefficient.
     * @return validated coachSpecialtyDivisor value
     */
    public double coachSpecialtyDivisor() { return coefficients.get("coachSpecialtyDivisor"); }
    /** Returns the effectivenessMinimum coefficient.
     * @return validated effectivenessMinimum value
     */
    public double effectivenessMinimum() { return coefficients.get("effectivenessMinimum"); }
    /** Returns the loadDivisor coefficient.
     * @return validated loadDivisor value
     */
    public double loadDivisor() { return coefficients.get("loadDivisor"); }
    /** Returns the moraleBase coefficient.
     * @return validated moraleBase value
     */
    public double moraleBase() { return coefficients.get("moraleBase"); }
    /** Returns the moraleDivisor coefficient.
     * @return validated moraleDivisor value
     */
    public double moraleDivisor() { return coefficients.get("moraleDivisor"); }
    /** Returns the attributeZeroThreshold coefficient.
     * @return validated attributeZeroThreshold value
     */
    public double attributeZeroThreshold() { return coefficients.get("attributeZeroThreshold"); }
    /** Returns the attributeQuantileDivisor coefficient.
     * @return validated attributeQuantileDivisor value
     */
    public double attributeQuantileDivisor() { return coefficients.get("attributeQuantileDivisor"); }
    /** Returns the attributeQuantileScale coefficient.
     * @return validated attributeQuantileScale value
     */
    public double attributeQuantileScale() { return coefficients.get("attributeQuantileScale"); }
    /** Returns the trainingRate coefficient.
     * @return validated trainingRate value
     */
    public double trainingRate() { return coefficients.get("trainingRate"); }
    /** Returns the practiceRate coefficient.
     * @return validated practiceRate value
     */
    public double practiceRate() { return coefficients.get("practiceRate"); }
    /** Returns the maximumPracticeSeries coefficient.
     * @return validated maximumPracticeSeries value
     */
    public int maximumPracticeSeries() { return coefficients.get("maximumPracticeSeries").intValue(); }
    /** Returns the diminishingMinimum coefficient.
     * @return validated diminishingMinimum value
     */
    public double diminishingMinimum() { return coefficients.get("diminishingMinimum"); }
    /** Returns the softTargetFactor coefficient.
     * @return validated softTargetFactor value
     */
    public double softTargetFactor() { return coefficients.get("softTargetFactor"); }
    /** Returns the declineStartAge coefficient.
     * @return validated declineStartAge value
     */
    public int declineStartAge() { return coefficients.get("declineStartAge").intValue(); }
    /** Returns the declineAnnualBase coefficient.
     * @return validated declineAnnualBase value
     */
    public double declineAnnualBase() { return coefficients.get("declineAnnualBase"); }
    /** Returns the declineAnnualSlope coefficient.
     * @return validated declineAnnualSlope value
     */
    public double declineAnnualSlope() { return coefficients.get("declineAnnualSlope"); }
    /** Returns the dispositionZeroThreshold coefficient.
     * @return validated dispositionZeroThreshold value
     */
    public double dispositionZeroThreshold() { return coefficients.get("dispositionZeroThreshold"); }
    /** Returns the dispositionRate coefficient.
     * @return validated dispositionRate value
     */
    public double dispositionRate() { return coefficients.get("dispositionRate"); }
    /** Returns the mapRate coefficient.
     * @return validated mapRate value
     */
    public double mapRate() { return coefficients.get("mapRate"); }
    /** Returns the seriesLoad coefficient.
     * @return validated seriesLoad value
     */
    public double seriesLoad() { return coefficients.get("seriesLoad"); }
    /** Returns the trainingSlotLoad coefficient.
     * @return validated trainingSlotLoad value
     */
    public double trainingSlotLoad() { return coefficients.get("trainingSlotLoad"); }
    /** Returns the recoveryLoad coefficient.
     * @return validated recoveryLoad value
     */
    public double recoveryLoad() { return coefficients.get("recoveryLoad"); }
    /** Returns the unusedSlotRecovery coefficient.
     * @return validated unusedSlotRecovery value
     */
    public double unusedSlotRecovery() { return coefficients.get("unusedSlotRecovery"); }
    /** Returns the winMorale coefficient.
     * @return validated winMorale value
     */
    public double winMorale() { return coefficients.get("winMorale"); }
    /** Returns the lossMorale coefficient.
     * @return validated lossMorale value
     */
    public double lossMorale() { return coefficients.get("lossMorale"); }
    /** Returns the recoveryMorale coefficient.
     * @return validated recoveryMorale value
     */
    public double recoveryMorale() { return coefficients.get("recoveryMorale"); }
    /** Returns the highLoadThreshold coefficient.
     * @return validated highLoadThreshold value
     */
    public double highLoadThreshold() { return coefficients.get("highLoadThreshold"); }
    /** Returns the highLoadMoralePenalty coefficient.
     * @return validated highLoadMoralePenalty value
     */
    public double highLoadMoralePenalty() { return coefficients.get("highLoadMoralePenalty"); }
    /** Hashes canonical rules for save/replay provenance.
     * @return lowercase SHA-256 hash
     */
    public String contentHash() {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(DevelopmentRulesJson.write(this).getBytes(StandardCharsets.UTF_8))); }
        catch(NoSuchAlgorithmException impossible) { throw new AssertionError("SHA-256 required by Java",impossible); }
    }
}
