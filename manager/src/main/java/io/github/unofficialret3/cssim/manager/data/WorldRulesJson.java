package io.github.unofficialret3.cssim.manager.data;
import io.github.unofficialret3.cssim.engine.data.JsonParser;
import java.util.*;
/** Strict versioned JSON form of {@link WorldRules}, embedded as the {@code world} object of a rule card. */
public final class WorldRulesJson {
    /** Canonical field order shared by reading and writing. */
    private static final List<String> KEYS=List.of("schemaVersion","tiers","tierSize","breakWeeks","tournamentWeeks","majorWeeks","maxTournamentsPerWeek","tierBlocks","standardTeams","ranking","freeAgents","moneyScale","pools");
    /** Utility class. */
    private WorldRulesJson() { }
    /** Reads the {@code world} object of a card.
     * @param raw parsed JSON value
     * @return validated rules
     * @throws IllegalArgumentException if fields, types or values are invalid
     */
    public static WorldRules read(Object raw) {
        var m=object(raw,KEYS);var ranking=object(m.get("ranking"),List.of("cap","bottomStart"));var fa=object(m.get("freeAgents"),List.of("extras","minAge","maxAge"));
        var pools=object(m.get("pools"),List.of("majorCents","standardCents","bigCents"));
        return new WorldRules(integer(m,"schemaVersion"),integer(m,"tiers"),integer(m,"tierSize"),integer(m,"breakWeeks"),integer(m,"tournamentWeeks"),integer(m,"majorWeeks"),integer(m,"maxTournamentsPerWeek"),
            list(m.get("tierBlocks")).stream().map(WorldRulesJson::toInt).toList(),integer(m,"standardTeams"),integer(ranking,"cap"),integer(ranking,"bottomStart"),
            integer(fa,"extras"),integer(fa,"minAge"),integer(fa,"maxAge"),integer(m,"moneyScale"),toLong(pools.get("majorCents")),
            list(pools.get("standardCents")).stream().map(WorldRulesJson::toLong).toList(),list(pools.get("bigCents")).stream().map(WorldRulesJson::toLong).toList());
    }
    /** Builds the canonical map of the rules.
     * @param r rules
     * @return map in canonical order
     * @throws NullPointerException if r is null
     */
    public static Map<String,Object> toMap(WorldRules r) {
        Objects.requireNonNull(r);var m=new LinkedHashMap<String,Object>();
        m.put("schemaVersion",r.schemaVersion());m.put("tiers",r.tiers());m.put("tierSize",r.tierSize());m.put("breakWeeks",r.breakWeeks());m.put("tournamentWeeks",r.tournamentWeeks());m.put("majorWeeks",r.majorWeeks());m.put("maxTournamentsPerWeek",r.maxTournamentsPerWeek());
        m.put("tierBlocks",r.tierBlocks());m.put("standardTeams",r.standardTeams());
        var ranking=new LinkedHashMap<String,Object>();ranking.put("cap",r.rankingCap());ranking.put("bottomStart",r.rankingBottomStart());m.put("ranking",ranking);
        var fa=new LinkedHashMap<String,Object>();fa.put("extras",r.freeAgentExtras());fa.put("minAge",r.freeAgentMinAge());fa.put("maxAge",r.freeAgentMaxAge());m.put("freeAgents",fa);
        m.put("moneyScale",r.moneyScale());
        var pools=new LinkedHashMap<String,Object>();pools.put("majorCents",r.majorPoolCents());pools.put("standardCents",r.standardPoolCents());pools.put("bigCents",r.bigPoolCents());m.put("pools",pools);
        return m;
    }
    /** Requires an object with exactly the given keys in any order. */
    private static Map<?,?> object(Object raw,List<String> keys) {
        if(!(raw instanceof Map<?,?> m)||!m.keySet().equals(new LinkedHashSet<>(keys)))throw new IllegalArgumentException("Unexpected world rule fields");
        return m;
    }
    /** Requires a JSON array. */
    private static List<?> list(Object raw) { if(!(raw instanceof List<?> l))throw new IllegalArgumentException("Expected a list in the world rules");return l; }
    /** Reads an exact integer member. */
    private static int integer(Map<?,?> m,String key) { return toInt(m.get(key)); }
    /** Converts an exact int JSON number. */
    private static int toInt(Object v) {
        long n=toLong(v);if(n<Integer.MIN_VALUE||n>Integer.MAX_VALUE)throw new IllegalArgumentException("Integer out of range in the world rules");return (int)n;
    }
    /** Converts an exact integral JSON number; strings are never coerced. */
    private static long toLong(Object v) {
        if(!(v instanceof Number n)||!Double.isFinite(n.doubleValue())||n.doubleValue()!=StrictMath.rint(n.doubleValue())||Math.abs(n.doubleValue())>9_007_199_254_740_992.0)throw new IllegalArgumentException("Invalid number in the world rules");
        return (long)n.doubleValue();
    }
    /** Parses a standalone JSON text of the world object.
     * @param json text
     * @return rules
     * @throws IllegalArgumentException if invalid
     */
    public static WorldRules read(String json) { return read(JsonParser.parse(json)); }
}
