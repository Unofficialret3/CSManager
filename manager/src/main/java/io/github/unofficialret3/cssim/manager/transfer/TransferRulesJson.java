package io.github.unofficialret3.cssim.manager.transfer;
import io.github.unofficialret3.cssim.engine.data.*;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.*;
/** Strict JSON boundary for {@link TransferRules}, using the existing parser and canonical writer. */
public final class TransferRulesJson {
    /** Stateless boundary. */
    private TransferRulesJson() { }
    /** Reads strict versioned rules without string or fractional coercion.
     * @param json source JSON
     * @return validated rules
     * @throws NullPointerException if json is null
     * @throws IllegalArgumentException if fields, version or values are invalid
     */
    public static TransferRules read(String json) {
        var extended=new ArrayList<>(TransferRules.KEYS);extended.add("wageSkillPivot");extended.add("wageGrowthPermille");
        var full=new ArrayList<>(extended);full.add("wageTrophyPermille");full.add("wageBestClubPermille");full.add("wageWorstClubPermille");
        if(!(JsonParser.parse(json) instanceof Map<?,?> root)||!root.keySet().equals(new LinkedHashSet<>(TransferRules.KEYS))&&!root.keySet().equals(new LinkedHashSet<>(extended))&&!root.keySet().equals(new LinkedHashSet<>(full)))throw new IllegalArgumentException("Unexpected transfer rule fields");
        var keys=root.size()==full.size()?full:root.size()==extended.size()?extended:TransferRules.KEYS;var v=new long[keys.size()];
        for(int i=0;i<v.length;i++) {
            if(!(root.get(keys.get(i)) instanceof Number n)||n.doubleValue()!=StrictMath.rint(n.doubleValue())||Math.abs(n.doubleValue())>1e15)throw new IllegalArgumentException("Invalid transfer rule: "+keys.get(i));
            v[i]=n.longValue();
        }
        if(v[0]!=1)throw new IllegalArgumentException("Unsupported transfer rule version");
        return new TransferRules(1,(int)v[1],(int)v[2],(int)v[3],(int)v[4],(int)v[5],(int)v[6],v[7],v[8],v[9],(int)v[10],(int)v[11],v.length>12?(int)v[12]:0,v.length>12?(int)v[13]:0,v.length>14?(int)v[14]:0,v.length>14?(int)v[15]:0,v.length>14?(int)v[16]:0);
    }
    /** Writes canonical ordered JSON.
     * @param rules validated rules
     * @return canonical JSON
     * @throws NullPointerException if rules is null
     */
    public static String write(TransferRules rules) {
        Objects.requireNonNull(rules);var root=new LinkedHashMap<String,Object>();
        root.put("schemaVersion",rules.schemaVersion());root.put("defaultDurationWeeks",rules.defaultDurationWeeks());root.put("minDurationWeeks",rules.minDurationWeeks());root.put("maxDurationWeeks",rules.maxDurationWeeks());
        root.put("reserveHorizonWeeks",rules.reserveHorizonWeeks());root.put("freeAgentPool",rules.freeAgentPool());root.put("prospectsPerWindow",rules.prospectsPerWindow());root.put("minimumWageBase",rules.minimumWageBase());
        root.put("minimumWagePerSkill",rules.minimumWagePerSkill());root.put("minimumWagePerAmbition",rules.minimumWagePerAmbition());root.put("maxRegistered",rules.maxRegistered());root.put("offerValidityWeeks",rules.offerValidityWeeks());
        if(rules.wageSkillPivot()!=0||rules.wageDependsOnContext()) { root.put("wageSkillPivot",rules.wageSkillPivot());root.put("wageGrowthPermille",rules.wageGrowthPermille()); }
        if(rules.wageDependsOnContext()) { root.put("wageTrophyPermille",rules.wageTrophyPermille());root.put("wageBestClubPermille",rules.wageBestClubPermille());root.put("wageWorstClubPermille",rules.wageWorstClubPermille()); }
        return JsonWriter.write(root);
    }
    /** Loads the market card of the large world, whose minimum wage grows steeply with skill so that weak clubs can afford their players.
     * @return validated rules, already in the money of the large-world card
     * @throws IOException if the resource is absent or unreadable
     * @throws IllegalArgumentException if its content is invalid
     */
    public static TransferRules bundledWorld() throws IOException {
        try(var stream=TransferRulesJson.class.getResourceAsStream("/manager/transfers-world-v1.json")) {
            if(stream==null)throw new IOException("Missing large-world transfer rule card");return read(new String(stream.readAllBytes(),StandardCharsets.UTF_8));
        }
    }
    /** Loads the Gradle-bundled rule card.
     * @return validated rules
     * @throws IOException if the resource is absent or unreadable
     * @throws IllegalArgumentException if its content is invalid
     */
    public static TransferRules bundled() throws IOException {
        try(var stream=TransferRulesJson.class.getResourceAsStream("/manager/transfers-v1.json")) {
            if(stream==null)throw new IOException("Missing transfer rule card");return read(new String(stream.readAllBytes(),StandardCharsets.UTF_8));
        }
    }
}
