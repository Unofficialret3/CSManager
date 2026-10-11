package io.github.unofficialret3.cssim.manager.development;
import io.github.unofficialret3.cssim.engine.data.*;
import java.util.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
/** Strict JSON boundary using the existing parser and canonical writer. */
public final class DevelopmentRulesJson {
    /** Stateless boundary cannot be instantiated. */
    private DevelopmentRulesJson() { }
    /** Reads strict versioned rules without string/number coercion.
     * @param json source JSON
     * @return validated rules
     * @throws IllegalArgumentException if fields, version or values are invalid
     * @throws NullPointerException if json is null
     */
    public static DevelopmentRules read(String json) {
        if(!(JsonParser.parse(json) instanceof Map<?,?> root)||!root.keySet().equals(new LinkedHashSet<>(List.of("schemaVersion","coefficients"))))throw new IllegalArgumentException("Unexpected development fields");
        if(!(root.get("schemaVersion") instanceof Number version)||version.doubleValue()!=1)throw new IllegalArgumentException("Unsupported development version");
        if(!(root.get("coefficients") instanceof Map<?,?> raw)||!raw.keySet().equals(new LinkedHashSet<>(DevelopmentRules.COEFFICIENT_KEYS)))throw new IllegalArgumentException("Unexpected coefficient fields");
        var values=new LinkedHashMap<String,Double>();
        for(String key:DevelopmentRules.COEFFICIENT_KEYS) {
            if(!(raw.get(key) instanceof Number number)||!Double.isFinite(number.doubleValue()))throw new IllegalArgumentException("Invalid coefficient: "+key);
            values.put(key,number.doubleValue());
        }
        return new DevelopmentRules(1,values);
    }
    /** Writes canonical ordered JSON.
     * @param rules validated coefficients
     * @return canonical JSON
     * @throws NullPointerException if rules is null
     */
    public static String write(DevelopmentRules rules) {
        Objects.requireNonNull(rules);var root=new LinkedHashMap<String,Object>();root.put("schemaVersion",rules.schemaVersion());root.put("coefficients",rules.coefficients());return JsonWriter.write(root);
    }
    /** Loads the Gradle-bundled development card.
     * @return validated development rules
     * @throws IOException if the resource is absent or unreadable
     * @throws IllegalArgumentException if resource content is invalid
     */
    public static DevelopmentRules bundled() throws IOException {
        try(var stream=DevelopmentRulesJson.class.getResourceAsStream("/manager/development-v1.json")) {
            if(stream==null)throw new IOException("Missing development card");return read(new String(stream.readAllBytes(),StandardCharsets.UTF_8));
        }
    }
}
