package io.github.unofficialret3.cssim.manager.data;
import io.github.unofficialret3.cssim.engine.data.*;
import java.util.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
/** Strict versioned JSON boundary for manager rules. */
public final class PrototypeRulesJson {
    /** Utility boundary; instances carry no state. */
    private PrototypeRulesJson() { }
    /** Reads complete strict rules.
     * @param json rules JSON
     * @return validated rules
     * @throws IllegalArgumentException if fields or values are invalid
     * @throws NullPointerException if json is null
     */
    public static PrototypeRules read(String json) {
        Object parsed=JsonParser.parse(json);
        var base=List.of("schemaVersion","generatorVersion","teams","weeks","bestOf","initialRating","rankingK","rankingScale","finance");var withWorld=new ArrayList<>(base);withWorld.add("world");
        if(!(parsed instanceof Map<?,?> m)||!m.keySet().equals(new LinkedHashSet<>(base))&&!m.keySet().equals(new LinkedHashSet<>(withWorld)))throw new IllegalArgumentException("Unexpected rule fields");
        if(!(m.get("generatorVersion") instanceof String version))throw new IllegalArgumentException("Missing generator version");
        return new PrototypeRules(integer(m,"schemaVersion"),version,integer(m,"teams"),integer(m,"weeks"),integer(m,"bestOf"),integer(m,"initialRating"),integer(m,"rankingK"),integer(m,"rankingScale"),finance(m.get("finance")),m.containsKey("world")?Optional.of(WorldRulesJson.read(m.get("world"))):Optional.empty());
    }
    /** JSON numbers must be exact int values; strings are never coerced. */
    private static int integer(Map<?,?> m,String key) {
        if(!(m.get(key) instanceof Number n)||!Double.isFinite(n.doubleValue())||n.doubleValue()!=StrictMath.rint(n.doubleValue())||n.doubleValue()<Integer.MIN_VALUE||n.doubleValue()>Integer.MAX_VALUE)throw new IllegalArgumentException("Invalid integer: "+key);
        return n.intValue();
    }
    /** Field names of the finance object in canonical order. */
    private static final List<String> FINANCE_KEYS=List.of("startCash","weeklyWage","regularWinner","regularFinalist","regularSemifinalist","majorWinner","majorFinalist","majorSemifinalist","allocTransfers","allocSalaries","allocOperations","loanPayout","loanMaxOutstanding","loanFeeBasisPoints","loanTermWeeks");
    /** Reads the strict finance object; cents must be exact integral JSON numbers. */
    private static io.github.unofficialret3.cssim.manager.finance.FinanceRules finance(Object raw) {
        if(!(raw instanceof Map<?,?> f)||!f.keySet().equals(new LinkedHashSet<>(FINANCE_KEYS)))throw new IllegalArgumentException("Unexpected finance fields");
        long[] v=new long[FINANCE_KEYS.size()];
        for(int i=0;i<v.length;i++) {
            if(!(f.get(FINANCE_KEYS.get(i)) instanceof Number n)||!Double.isFinite(n.doubleValue())||n.doubleValue()!=StrictMath.rint(n.doubleValue())||Math.abs(n.doubleValue())>9_007_199_254_740_992.0)throw new IllegalArgumentException("Invalid finance value: "+FINANCE_KEYS.get(i));
            v[i]=(long)n.doubleValue();
        }
        return new io.github.unofficialret3.cssim.manager.finance.FinanceRules(v[0],v[1],v[2],v[3],v[4],v[5],v[6],v[7],v[8],v[9],v[10],v[11],v[12],Math.toIntExact(v[13]),Math.toIntExact(v[14]));
    }
    /** Writes the finance object in canonical order. */
    private static Map<String,Object> financeObject(io.github.unofficialret3.cssim.manager.finance.FinanceRules r) {
        long[] v={r.startCash(),r.weeklyWage(),r.regularWinner(),r.regularFinalist(),r.regularSemifinalist(),r.majorWinner(),r.majorFinalist(),r.majorSemifinalist(),r.allocTransfers(),r.allocSalaries(),r.allocOperations(),r.loanPayout(),r.loanMaxOutstanding(),r.loanFeeBasisPoints(),r.loanTermWeeks()};
        var m=new LinkedHashMap<String,Object>();for(int i=0;i<v.length;i++)m.put(FINANCE_KEYS.get(i),v[i]);return m;
    }
    /** Writes fields in a fixed order.
     * @param rules validated rules
     * @return canonical JSON
     * @throws NullPointerException if rules is null
     */
    public static String write(PrototypeRules rules) {
        Objects.requireNonNull(rules);var m=new LinkedHashMap<String,Object>();m.put("schemaVersion",rules.schemaVersion());m.put("generatorVersion",rules.generatorVersion());m.put("teams",rules.teams());m.put("weeks",rules.weeks());m.put("bestOf",rules.bestOf());m.put("initialRating",rules.initialRating());m.put("rankingK",rules.rankingK());m.put("rankingScale",rules.rankingScale());m.put("finance",financeObject(rules.finance()));rules.world().ifPresent(w->m.put("world",WorldRulesJson.toMap(w)));return JsonWriter.write(m);
    }
    /** Loads the bundled large-world card.
     * @return validated rules with the world section
     * @throws IOException if the bundled card is absent or unreadable
     * @throws IllegalArgumentException if the card is invalid
     */
    public static PrototypeRules bundledWorld() throws IOException {
        try(var stream=PrototypeRulesJson.class.getResourceAsStream("/manager/world-v1.json")) { if(stream==null)throw new IOException("Missing world card");return read(new String(stream.readAllBytes(),StandardCharsets.UTF_8)); }
    }
    /** Loads the bundled prototype card.
     * @return validated rules
     * @throws IOException if the bundled card is absent or unreadable
     * @throws IllegalArgumentException if the card is invalid
     */
    public static PrototypeRules bundled() throws IOException {
        try(var stream=PrototypeRulesJson.class.getResourceAsStream("/manager/prototype-v1.json")) { if(stream==null)throw new IOException("Missing prototype card");return read(new String(stream.readAllBytes(),StandardCharsets.UTF_8)); }
    }
}
