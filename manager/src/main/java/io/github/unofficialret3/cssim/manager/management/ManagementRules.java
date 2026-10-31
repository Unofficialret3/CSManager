package io.github.unofficialret3.cssim.manager.management;
import io.github.unofficialret3.cssim.engine.data.*;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
/** Versioned rules of the human club's scouting department; every number is a review proposal. Money is in cents of the large-world card.
 * @param schemaVersion supported rule version
 * @param maxLevel highest department level
 * @param levelCostCents price of reaching level 1, 2, ... {@code maxLevel}, one entry per level
 * @param ordersPerLevel scouting orders that can run at once at level 0 to {@code maxLevel}
 * @param orderCostCents price of one scouting order, paid when it is given
 * @param startMargin half-width of the estimate interval of a player nobody scouted, in skill points
 * @param stepPerWeekByLevel points by which a running order narrows the interval each week, per level
 * @param floorMarginByLevel narrowest interval the department can reach, per level
 * @param hqCostCents price of headquarters level 1, 2, ..., one entry per level
 * @param hqQualityPerLevel training quality points each headquarters level adds to the club's coaching
 * @param boardBonusCents cash the board pays at the end of a season for each met goal, in the order rank, wins, solvency
 */
public record ManagementRules(int schemaVersion,int maxLevel,List<Long> levelCostCents,List<Integer> ordersPerLevel,long orderCostCents,int startMargin,List<Integer> stepPerWeekByLevel,List<Integer> floorMarginByLevel,List<Long> boardBonusCents,List<Long> hqCostCents,int hqQualityPerLevel) {
    /** Canonical key order for reading, writing and hashing. */
    private static final List<String> KEYS=List.of("schemaVersion","maxLevel","levelCostCents","ordersPerLevel","orderCostCents","startMargin","stepPerWeekByLevel","floorMarginByLevel","boardBonusCents","hqCostCents","hqQualityPerLevel");
    /** Copies lists and validates ranges.
     * @throws NullPointerException if a list is null
     * @throws IllegalArgumentException if the version is unsupported, list sizes disagree with the level count or a value is out of range
     */
    public ManagementRules {
        levelCostCents=List.copyOf(levelCostCents);ordersPerLevel=List.copyOf(ordersPerLevel);stepPerWeekByLevel=List.copyOf(stepPerWeekByLevel);floorMarginByLevel=List.copyOf(floorMarginByLevel);boardBonusCents=List.copyOf(boardBonusCents);hqCostCents=List.copyOf(hqCostCents);
        if(schemaVersion!=1||maxLevel<1||maxLevel>5||levelCostCents.size()!=maxLevel||ordersPerLevel.size()!=maxLevel+1||stepPerWeekByLevel.size()!=maxLevel+1||floorMarginByLevel.size()!=maxLevel+1
            ||orderCostCents<0||startMargin<1||startMargin>30||levelCostCents.stream().anyMatch(c->c<0)||ordersPerLevel.stream().anyMatch(o->o<1)||stepPerWeekByLevel.stream().anyMatch(s->s<1)
            ||floorMarginByLevel.stream().anyMatch(f->f<0||f>=startMargin)||boardBonusCents.size()!=3||boardBonusCents.stream().anyMatch(c->c<0)||hqCostCents.isEmpty()||hqCostCents.size()>8||hqCostCents.stream().anyMatch(c->c<0)||hqQualityPerLevel<0||hqQualityPerLevel*hqCostCents.size()>100)throw new IllegalArgumentException("Invalid management rules");
    }
    /** Reads strict rules.
     * @param json source text
     * @return validated rules
     * @throws IllegalArgumentException if fields or values are invalid
     */
    public static ManagementRules read(String json) {
        if(!(JsonParser.parse(json) instanceof Map<?,?> m)||!m.keySet().equals(new LinkedHashSet<>(KEYS)))throw new IllegalArgumentException("Unexpected management rule fields");
        return new ManagementRules(toInt(m.get("schemaVersion")),toInt(m.get("maxLevel")),longs(m.get("levelCostCents")),ints(m.get("ordersPerLevel")),toLong(m.get("orderCostCents")),toInt(m.get("startMargin")),ints(m.get("stepPerWeekByLevel")),ints(m.get("floorMarginByLevel")),longs(m.get("boardBonusCents")),longs(m.get("hqCostCents")),toInt(m.get("hqQualityPerLevel")));
    }
    private static long toLong(Object v) { if(!(v instanceof Number n)||n.doubleValue()!=Math.rint(n.doubleValue())||Math.abs(n.doubleValue())>1e15)throw new IllegalArgumentException("Invalid number in the management rules");return n.longValue(); }
    private static int toInt(Object v) { long n=toLong(v);if(n<Integer.MIN_VALUE||n>Integer.MAX_VALUE)throw new IllegalArgumentException("Integer out of range");return (int)n; }
    private static List<Long> longs(Object v) { if(!(v instanceof List<?> l))throw new IllegalArgumentException("Expected a list");return l.stream().map(ManagementRules::toLong).toList(); }
    private static List<Integer> ints(Object v) { if(!(v instanceof List<?> l))throw new IllegalArgumentException("Expected a list");return l.stream().map(ManagementRules::toInt).toList(); }
    /** Writes canonical JSON.
     * @return text in key order
     */
    public String write() {
        var m=new LinkedHashMap<String,Object>();m.put("schemaVersion",schemaVersion);m.put("maxLevel",maxLevel);m.put("levelCostCents",levelCostCents);m.put("ordersPerLevel",ordersPerLevel);m.put("orderCostCents",orderCostCents);
        m.put("startMargin",startMargin);m.put("stepPerWeekByLevel",stepPerWeekByLevel);m.put("floorMarginByLevel",floorMarginByLevel);m.put("boardBonusCents",boardBonusCents);m.put("hqCostCents",hqCostCents);m.put("hqQualityPerLevel",hqQualityPerLevel);return JsonWriter.write(m);
    }
    /** Loads the Gradle-bundled card.
     * @return validated rules
     * @throws IllegalStateException if the resource is absent or unreadable
     */
    public static ManagementRules bundled() {
        var known=CACHE;if(known!=null)return known;
        try(var stream=ManagementRules.class.getResourceAsStream("/manager/management-v1.json")) { if(stream==null)throw new IOException("Missing management rule card");var card=read(new String(stream.readAllBytes(),StandardCharsets.UTF_8));CACHE=card;return card; }
        catch(IOException failure) { throw new IllegalStateException("Cannot read bundled management rules",failure); }
    }
    /** The bundled card is immutable and read once. */
    private static volatile ManagementRules CACHE;
    /** Digest of the canonical content for provenance.
     * @return lowercase SHA-256 hex
     */
    public String contentHash() {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(write().getBytes(StandardCharsets.UTF_8))); } catch(NoSuchAlgorithmException impossible) { throw new AssertionError(impossible); }
    }
    /** Orders that may run at once at a level.
     * @param level department level
     * @return capacity
     */
    public int capacity(int level) { return ordersPerLevel.get(level); }
    /** Highest headquarters level.
     * @return number of priced levels
     */
    public int hqMaxLevel() { return hqCostCents.size(); }
}
