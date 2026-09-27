package io.github.unofficialret3.cssim.engine.tactics;

import io.github.unofficialret3.cssim.engine.ai.RoleCatalog;
import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.data.*;
import io.github.unofficialret3.cssim.engine.igl.*;
import io.github.unofficialret3.cssim.engine.map.*;
import java.util.*;
import java.nio.file.*;
import java.io.*;

/** Canonical, dependency-free graph/configuration codec shared by libraries and replay. */
public final class TacticsJson {
    /** Static codec only; no mutable codec instance or external dependency. */
    private TacticsJson() { }
    /** Loads compatible graphs, accepting historical single-phase files as well.
     * Only files directly inside {@code directory} are read; subdirectories (e.g. a
     * bundled {@code phase-plans/} or {@code templates/} library used by other tooling)
     * are not descended into, since their files follow a different schema without a
     * top-level {@code mapId}.
     * @param directory library directory
     * @param map target map
     * @param roles role catalog
     * @return side/ID ordered graphs
     * @throws UncheckedIOException on unreadable content
     * @throws IllegalArgumentException on invalid matching content
     */
    public static List<GameplanPlan> load(Path directory, GridMap map, RoleCatalog roles) {
        if (!Files.exists(directory)) throw new IllegalArgumentException("Missing tactics directory: " + directory);
        try (var files=Files.list(directory)) {
            List<GameplanPlan> result=new ArrayList<>();
            for (var path : files.filter(p -> p.toString().endsWith(".json")).sorted().toList()) {
                var value=object(JsonParser.parse(Files.readString(path)));
                if (!string(value,"mapId").equals(map.mapId().value())) continue;
                result.add(graph(value,map,roles));
            }
            return new RoundTactics(result,Map.of(),Optional.empty(),roles).plans();
        } catch (IOException e) { throw new UncheckedIOException(e); }
    }
    /** Encodes complete selection inputs, including graph snapshots.
     * @param config tactics inputs
     * @return JSON-compatible canonical object
     */
    public static Map<String,Object> encode(RoundTactics config) {
        List<Object> profiles=new ArrayList<>();
        for (Side side : List.of(Side.T,Side.CT)) if (config.profiles().containsKey(side)) {
            var p=config.profiles().get(side);
            profiles.add(obj("side",side.name(),"tags",p.tagPreferenceOrder().stream().map(Enum::name).toList(),
                    "risk",p.riskTolerance(),"adaptability",p.adaptability(),"patience",p.patience()));
        }
        var result=obj("plans",config.plans().stream().map(TacticsJson::encodeGraph).toList(),"profiles",profiles);
        config.tendency().ifPresent(t -> result.put("tendency",obj("side",t.observedSide().name(),"map",t.map().value(),
                "opportunities",t.opportunities(),"aSiteEstimate",t.aSiteEstimate(),"lastUpdatedRound",t.lastUpdatedRound())));
        return result;
    }
    /** Decodes and validates embedded selection inputs.
     * @param value parsed JSON
     * @param map map content
     * @param roles role catalog
     * @return immutable configuration
     * @throws IllegalArgumentException on malformed or incompatible content
     */
    public static RoundTactics decode(Object value, GridMap map, RoleCatalog roles) {
        var v=object(value); fields(v,"plans","profiles","tendency");
        var plans=list(v,"plans").stream().map(p -> graph(object(p),map,roles)).toList();
        Map<Side,IglProfile> profiles=new EnumMap<>(Side.class);
        for (Object raw : list(v,"profiles")) {
            var p=object(raw); fields(p,"side","tags","risk","adaptability","patience");
            var side=Side.valueOf(string(p,"side"));
            var patience = p.containsKey("patience") ? number(p,"patience") : IglProfile.NEUTRAL.patience();
            if (profiles.put(side,new IglProfile(list(p,"tags").stream().map(t -> TacticArchetype.valueOf((String)t)).toList(),number(p,"risk"),number(p,"adaptability"),patience))!=null)
                throw new IllegalArgumentException("Duplicate profile");
        }
        Optional<SiteCommitmentTendency> tendency=Optional.empty();
        if (v.containsKey("tendency")) {
            var t=object(v.get("tendency")); fields(t,"side","map","opportunities","aSiteEstimate","lastUpdatedRound");
            tendency=Optional.of(new SiteCommitmentTendency(Side.valueOf(string(t,"side")),new MapId(string(t,"map")),integer(t,"opportunities"),number(t,"aSiteEstimate"),integer(t,"lastUpdatedRound")));
        }
        return plans.isEmpty() && profiles.isEmpty() && tendency.isEmpty() ? RoundTactics.NONE : new RoundTactics(plans,profiles,tendency,roles);
    }
    /** Encodes a complete phase graph with canonical keys and tags.
     * @param plan graph
     * @return JSON-compatible graph
     */
    public static Map<String,Object> encodeGraph(GameplanPlan plan) {
        return obj("schemaVersion",2,"id",plan.id(),"revision",plan.revision(),"mapId",plan.mapId().value(),"side",plan.side().name(),
                "displayName",plan.displayName(),"startPhaseId",plan.startPhaseId(),"phases",plan.phases().stream().map(p -> obj("id",p.id(),
                "definition",definition(p.definition()),"transitions",p.transitions().stream().map(t -> obj("target",t.targetPhaseId(),"kind",t.kind().name(),"when",predicate(t.predicate()))).toList())).toList());
    }
    /** Encodes the legacy definition shape inside a phase graph. */
    private static Map<String,Object> definition(GameplanDefinition d) {
        return obj("schemaVersion",1,"id",d.id(),"revision",d.revision(),"mapId",d.mapId().value(),"side",d.side().name(),"displayName",d.displayName(),
                "tags",d.tags().stream().map(Enum::name).sorted().toList(),"slots",d.slots().stream().map(s -> {
                    var v=obj("role",s.role(),"zoneObjective",s.zoneObjective().value());
                    s.utilityObjective().ifPresent(u -> v.put("utilityObjective",obj("kind",u.kind().name(),"zone",u.zone().value())));return v;
                }).toList());
    }
    /** Validates graph structure and delegates slot validation to the shared definition loader. */
    private static GameplanPlan graph(Map<?,?> v, GridMap map, RoleCatalog roles) {
        if (integer(v,"schemaVersion")==1) return RoundTactics.single(GameplanLoader.load(JsonWriter.write(v),map,roles::contains));
        if (integer(v,"schemaVersion")!=2) throw new IllegalArgumentException("Unsupported graph schema");
        fields(v,"schemaVersion","id","revision","mapId","side","displayName","startPhaseId","phases");
        List<GameplanPhase> phases=new ArrayList<>();
        for (Object raw : list(v,"phases")) {
            var p=object(raw); fields(p,"id","definition","transitions");
            var d=GameplanLoader.load(JsonWriter.write(p.get("definition")),map,roles::contains);
            List<PhaseTransition> transitions=new ArrayList<>();
            for (Object tr : list(p,"transitions")) {
                var t=object(tr); fields(t,"target","kind","when");
                transitions.add(new PhaseTransition(string(t,"target"),predicate(object(t.get("when")),0),TransitionKind.valueOf(string(t,"kind"))));
            }
            phases.add(new GameplanPhase(string(p,"id"),d,transitions));
        }
        var plan=new GameplanPlan(string(v,"id"),string(v,"revision"),new MapId(string(v,"mapId")),Side.valueOf(string(v,"side")),string(v,"displayName"),phases,string(v,"startPhaseId"));
        RoundTactics.validateCoordination(plan);
        return plan;
    }
    /** Exhaustive encoding keeps new predicate kinds from being silently omitted in replay. */
    static Map<String,Object> predicate(CallPredicate p) {
        return switch(p) {
            case ElapsedRoundTicksAtLeast x -> obj("type","elapsed","ticks",x.ticks());
            case OwnSurvivorCount x -> obj("type","survivors","comparison",x.comparison().name(),"threshold",x.threshold());
            case BombStateIs x -> obj("type","bomb","state",x.state().name());
            case TeammateReady x -> obj("type","teammate","slot",x.slotIndex());
            case UtilityEffectReady x -> obj("type","utilityReady","slot",x.slotIndex());
            case EnemyUtilityObserved x -> obj("type","enemyUtility","zone",x.zone().value(),"kind",x.kind().name(),"maxAgeTicks",x.maxAgeTicks());
            case BombPlantedInZone x -> obj("type","bombPlantedInZone","zone",x.zone().value());
            case EnemyConfidenceInZoneAtLeast x -> obj("type","enemy","zone",x.zone().value(),"threshold",x.threshold());
            case EstimatedResistanceAtMost x -> obj("type","resistance","zone",x.zone().value(),"alternatives",x.alternativeZones().stream().map(ZoneId::value).toList(),"level",x.level().name());
            case AllOf x -> obj("type","all","children",x.predicates().stream().map(TacticsJson::predicate).toList());
            case AnyOf x -> obj("type","any","children",x.predicates().stream().map(TacticsJson::predicate).toList());
        };
    }
    /** Bounded decoding rejects unknown predicate fields and excessive nesting. */
    static CallPredicate predicate(Map<?,?> p,int depth) {
        if (depth>4) throw new IllegalArgumentException("Predicate nesting exceeds four levels");
        return switch(string(p,"type")) {
            case "elapsed" -> { fields(p,"type","ticks"); yield new ElapsedRoundTicksAtLeast(integer(p,"ticks")); }
            case "survivors" -> { fields(p,"type","comparison","threshold"); yield new OwnSurvivorCount(OwnSurvivorCount.Comparison.valueOf(string(p,"comparison")),integer(p,"threshold")); }
            case "bomb" -> { fields(p,"type","state"); yield new BombStateIs(BombStateSummary.valueOf(string(p,"state"))); }
            case "teammate" -> { fields(p,"type","slot"); yield new TeammateReady(integer(p,"slot")); }
            case "utilityReady" -> { fields(p,"type","slot"); yield new UtilityEffectReady(integer(p,"slot")); }
            case "enemyUtility" -> { fields(p,"type","zone","kind","maxAgeTicks"); yield new EnemyUtilityObserved(new ZoneId(string(p,"zone")),UtilityKind.valueOf(string(p,"kind")),integer(p,"maxAgeTicks")); }
            case "bombPlantedInZone" -> { fields(p,"type","zone"); yield new BombPlantedInZone(new ZoneId(string(p,"zone"))); }
            case "enemy" -> { fields(p,"type","zone","threshold"); yield new EnemyConfidenceInZoneAtLeast(new ZoneId(string(p,"zone")),number(p,"threshold")); }
            case "resistance" -> { fields(p,"type","zone","alternatives","level"); yield new EstimatedResistanceAtMost(new ZoneId(string(p,"zone")),list(p,"alternatives").stream().map(x -> new ZoneId((String)x)).toList(),ResistanceLevel.valueOf(string(p,"level"))); }
            case "all", "any" -> { fields(p,"type","children"); var children=list(p,"children").stream().map(x -> predicate(object(x),depth+1)).toList(); yield string(p,"type").equals("all") ? new AllOf(children) : new AnyOf(children); }
            default -> throw new IllegalArgumentException("Unknown predicate: " + p.get("type"));
        };
    }
    /** Stable key order makes content snapshots and their hashes independent of JVM map salts. */
    private static Map<String,Object> obj(Object... pairs) {
        Map<String,Object> result=new LinkedHashMap<>(); for(int i=0;i<pairs.length;i+=2) result.put((String)pairs[i],pairs[i+1]); return result;
    }
    /** Rejects a malformed object before field access. */
    private static Map<?,?> object(Object v) { if (!(v instanceof Map<?,?> m)) throw new IllegalArgumentException("Expected object"); return m; }
    /** Requires an array for a collection-valued field. */
    private static List<?> list(Map<?,?> v,String key) { if (!(v.get(key) instanceof List<?> l)) throw new IllegalArgumentException("Expected array: " + key); return l; }
    /** Requires a string rather than coercing another JSON scalar. */
    private static String string(Map<?,?> v,String key) { if (!(v.get(key) instanceof String s)) throw new IllegalArgumentException("Expected string: " + key); return s; }
    /** Requires finite numeric content. */
    private static double number(Map<?,?> v,String key) { if (!(v.get(key) instanceof Number n) || !Double.isFinite(n.doubleValue())) throw new IllegalArgumentException("Expected number: " + key); return n.doubleValue(); }
    /** Rejects fractional and out-of-range integer fields. */
    private static int integer(Map<?,?> v,String key) { double n=number(v,key); if(n!=(int)n) throw new IllegalArgumentException("Expected integer: " + key); return (int)n; }
    /** Unknown keys usually indicate authored content mistakes and are not ignored. */
    private static void fields(Map<?,?> v,String... keys) { for(var k:v.keySet()) if(!List.of(keys).contains(k)) throw new IllegalArgumentException("Unknown field: " + k); }
}
