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
        if(!(parsed instanceof Map<?,?> m)||!m.keySet().equals(new LinkedHashSet<>(List.of("schemaVersion","generatorVersion","teams","weeks","bestOf","initialRating","rankingK","rankingScale"))))throw new IllegalArgumentException("Unexpected rule fields");
        if(!(m.get("generatorVersion") instanceof String version))throw new IllegalArgumentException("Missing generator version");
        return new PrototypeRules(integer(m,"schemaVersion"),version,integer(m,"teams"),integer(m,"weeks"),integer(m,"bestOf"),integer(m,"initialRating"),integer(m,"rankingK"),integer(m,"rankingScale"));
    }
    /** JSON numbers must be exact int values; strings are never coerced. */
    private static int integer(Map<?,?> m,String key) {
        if(!(m.get(key) instanceof Number n)||!Double.isFinite(n.doubleValue())||n.doubleValue()!=StrictMath.rint(n.doubleValue())||n.doubleValue()<Integer.MIN_VALUE||n.doubleValue()>Integer.MAX_VALUE)throw new IllegalArgumentException("Invalid integer: "+key);
        return n.intValue();
    }
    /** Writes fields in a fixed order.
     * @param rules validated rules
     * @return canonical JSON
     * @throws NullPointerException if rules is null
     */
    public static String write(PrototypeRules rules) {
        Objects.requireNonNull(rules);var m=new LinkedHashMap<String,Object>();m.put("schemaVersion",rules.schemaVersion());m.put("generatorVersion",rules.generatorVersion());m.put("teams",rules.teams());m.put("weeks",rules.weeks());m.put("bestOf",rules.bestOf());m.put("initialRating",rules.initialRating());m.put("rankingK",rules.rankingK());m.put("rankingScale",rules.rankingScale());return JsonWriter.write(m);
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
