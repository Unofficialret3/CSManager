package io.github.unofficialret3.cssim.manager.contracts;
import io.github.unofficialret3.cssim.engine.data.*;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
/** Versioned income rules of the first prototype; every number is a review proposal.
 * @param schemaVersion supported rule version
 * @param topCents weekly sponsor income of the best-ranked clubs
 * @param midCents weekly sponsor income of mid-ranked clubs
 * @param lowCents weekly sponsor income of the lowest-ranked clubs
 * @param topUntilRankTenths ranking position (tenths) up to which a club gets the top sponsor
 * @param midUntilRankTenths ranking position (tenths) up to which a club gets the mid sponsor
 * @param sponsorWeeks length of a sponsor contract in weeks
 * @param dropToleranceRanks ranking positions a club may fall below its signing position before the sponsor is replaced at the next season start
 * @param rebootCapitalFactor multiple of the opening cash that a rebooted AI club receives so that it can sign a whole new roster
 */
public record EconomyRules(int schemaVersion,long topCents,long midCents,long lowCents,int topUntilRankTenths,int midUntilRankTenths,int sponsorWeeks,int dropToleranceRanks,int rebootCapitalFactor) {
    /** Validates version and ranges.
     * @throws IllegalArgumentException if a value is out of range or tiers are not ordered
     */
    public EconomyRules { if(schemaVersion!=1||topCents<midCents||midCents<lowCents||lowCents<0||topUntilRankTenths<10||midUntilRankTenths<topUntilRankTenths||sponsorWeeks<1||dropToleranceRanks<0||rebootCapitalFactor<1)throw new IllegalArgumentException("Invalid economy rules"); }
    /** The rule card without any sponsor income, i.e. the money model of the first month prototype.
     * @return rules whose tiers pay nothing
     */
    public static EconomyRules none() { return new EconomyRules(1,0,0,0,25,55,8,2,1); }
    /** Multiplies the sponsor payments, for the large world whose card scales all legacy money by one factor.
     * @param factor positive multiplier
     * @return rules with scaled weekly payments; positions and durations are unchanged
     * @throws IllegalArgumentException if factor is below one
     * @throws ArithmeticException if an amount overflows
     */
    public EconomyRules scaled(int factor) {
        if(factor<1)throw new IllegalArgumentException("Scale must be positive");
        return new EconomyRules(schemaVersion,Math.multiplyExact(topCents,(long)factor),Math.multiplyExact(midCents,(long)factor),Math.multiplyExact(lowCents,(long)factor),topUntilRankTenths,midUntilRankTenths,sponsorWeeks,dropToleranceRanks,rebootCapitalFactor);
    }
    /** Copies the rules with another sponsor contract length, e.g. a whole large-world season.
     * @param weeks contract length in weeks
     * @return rules with the new length
     * @throws IllegalArgumentException if weeks is below one
     */
    public EconomyRules withSponsorWeeks(int weeks) { return new EconomyRules(schemaVersion,topCents,midCents,lowCents,topUntilRankTenths,midUntilRankTenths,weeks,dropToleranceRanks,rebootCapitalFactor); }
    /** Picks the sponsor income for a ranking position.
     * @param rankTenths ranking position in tenths (tied clubs share the average)
     * @return weekly cents
     */
    public long tierCents(int rankTenths) { return rankTenths<=topUntilRankTenths?topCents:rankTenths<=midUntilRankTenths?midCents:lowCents; }
    /** Reads strict versioned rules.
     * @param json source JSON
     * @return validated rules
     * @throws IllegalArgumentException if fields, version or values are invalid
     */
    public static EconomyRules read(String json) {
        var keys=List.of("schemaVersion","topCents","midCents","lowCents","topUntilRankTenths","midUntilRankTenths","sponsorWeeks","dropToleranceRanks","rebootCapitalFactor");
        if(!(JsonParser.parse(json) instanceof Map<?,?> m)||!m.keySet().equals(new LinkedHashSet<>(keys)))throw new IllegalArgumentException("Unexpected economy rule fields");
        var v=new long[keys.size()];for(int i=0;i<v.length;i++) { if(!(m.get(keys.get(i)) instanceof Number n)||n.doubleValue()!=Math.rint(n.doubleValue()))throw new IllegalArgumentException("Invalid economy rule: "+keys.get(i));v[i]=n.longValue(); }
        return new EconomyRules((int)v[0],v[1],v[2],v[3],(int)v[4],(int)v[5],(int)v[6],(int)v[7],(int)v[8]);
    }
    /** Writes canonical ordered JSON.
     * @return JSON text
     */
    public String write() {
        var m=new LinkedHashMap<String,Object>();m.put("schemaVersion",schemaVersion);m.put("topCents",topCents);m.put("midCents",midCents);m.put("lowCents",lowCents);m.put("topUntilRankTenths",topUntilRankTenths);m.put("midUntilRankTenths",midUntilRankTenths);m.put("sponsorWeeks",sponsorWeeks);m.put("dropToleranceRanks",dropToleranceRanks);m.put("rebootCapitalFactor",rebootCapitalFactor);
        return JsonWriter.write(m);
    }
    /** Loads the Gradle-bundled rule card.
     * @return validated rules
     * @throws IllegalStateException if the resource is absent or unreadable
     */
    public static EconomyRules bundled() {
        try(var stream=EconomyRules.class.getResourceAsStream("/manager/economy-v1.json")) { if(stream==null)throw new IOException("Missing economy rule card");return read(new String(stream.readAllBytes(),StandardCharsets.UTF_8)); }
        catch(IOException failure) { throw new IllegalStateException("Cannot read bundled economy rules",failure); }
    }
    /** Digest of the canonical content for provenance.
     * @return lowercase SHA-256 hex
     */
    public String contentHash() {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(write().getBytes(StandardCharsets.UTF_8))); } catch(NoSuchAlgorithmException impossible) { throw new AssertionError(impossible); }
    }
}
