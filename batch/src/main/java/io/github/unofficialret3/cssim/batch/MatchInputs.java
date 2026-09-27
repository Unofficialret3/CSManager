package io.github.unofficialret3.cssim.batch;

import io.github.unofficialret3.cssim.engine.ai.*;
import io.github.unofficialret3.cssim.engine.combat.*;
import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.data.*;
import io.github.unofficialret3.cssim.engine.economy.*;
import io.github.unofficialret3.cssim.engine.map.*;
import io.github.unofficialret3.cssim.engine.map.analysis.MapAnalysisJson;
import io.github.unofficialret3.cssim.engine.map.analysis.SpatialAtlasRepository;
import io.github.unofficialret3.cssim.engine.tactics.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.stream.IntStream;

/** Frozen content shared by full-match desktop, CLI and replay consumers.
 * @param name human-readable pool name
 * @param diagnostic whether pool slots repeat existing geometry for diagnostics
 * @param setup persistent teams, map pool and format
 * @param weapons loaded weapon catalog
 * @param roles loaded role catalog
 * @param weights loaded AI weights
 * @param economy economy and equipment rules
 * @param buys automatic buy policy
 * @param veto veto script
 * @param rating published project rating
 */
public record MatchInputs(String name, boolean diagnostic, FullMatchSetup setup, WeaponCatalog weapons,
        RoleCatalog roles, AiWeights weights, EconomyRules economy, BuyPolicy buys, VetoRules veto, RatingRules rating) {
    /** Explicit bundled regression pool selector; blank paths select the active pool. */
    public static final String DIAGNOSTIC_POOL = "diagnostic";

    /** Validates the immutable content bundle.
     * @throws NullPointerException if content is null
     * @throws IllegalArgumentException if the pool label is blank
     */
    public MatchInputs {
        Objects.requireNonNull(name);Objects.requireNonNull(setup);Objects.requireNonNull(weapons);
        Objects.requireNonNull(roles);Objects.requireNonNull(weights);Objects.requireNonNull(economy);
        Objects.requireNonNull(buys);Objects.requireNonNull(veto);Objects.requireNonNull(rating);
        if(name.isBlank())throw new IllegalArgumentException("Pool name is blank");
    }
    /** Copies an input set with another validated setup, for replay and format selection.
     * @param replacement validated setup
     * @return content retaining catalogs and policies
     * @throws NullPointerException if replacement is null
     */
    public MatchInputs withSetup(FullMatchSetup replacement) {
        return new MatchInputs(name,diagnostic,Objects.requireNonNull(replacement),weapons,roles,weights,economy,buys,veto,rating);
    }

    /** Loads an explicit pool, or the bundled active pool when path is blank.
     * Relative content paths resolve against the configuration, not the working directory.
     * @param path pool JSON path, blank for active Map1–Map7, or {@link #DIAGNOSTIC_POOL}
     * @param bestOf 1, 3 or 5
     * @return loaded and validated full-match inputs
     * @throws IOException if external/bundled content is unavailable
     * @throws IllegalArgumentException if configuration or referenced content is invalid
     */
    public static MatchInputs load(String path, int bestOf) throws IOException {
        boolean bundled=path.isBlank() || path.equals(DIAGNOSTIC_POOL);
        String location=bundled?(path.equals(DIAGNOSTIC_POOL)?"/match-pools/diagnostic-v1.json":"/match-pools/active-v1.json")
                :Path.of(path).toAbsolutePath().toString();
        var root=object(JsonParser.parse(read(location,bundled)));
        fields(root,"schemaVersion","name","diagnostic","teamA","teamB","designateFirstIgl","rules","buyPolicy","maps");
        if(!Objects.equals(root.get("schemaVersion"),1.0)) throw new IllegalArgumentException("Unsupported match pool schema");
        if(!(root.get("diagnostic") instanceof Boolean diagnostic) || !(root.get("designateFirstIgl") instanceof Boolean designate))
            throw new IllegalArgumentException("Pool flags must be booleans");
        var a=roster(read(resolve(location,text(root,"teamA")),bundled),designate);
        var b=roster(read(resolve(location,text(root,"teamB")),bundled),designate);
        var weapons=Inputs.weapons(""); var roles=Inputs.roles(); var weights=Inputs.aiWeights("");
        String rules=read(resolve(location,text(root,"rules")),bundled);
        var pool=new ArrayList<RoundSetup>();
        if(!(root.get("maps") instanceof List<?> maps) || maps.size()!=7) throw new IllegalArgumentException("Veto requires seven explicit map slots");
        for(Object item:maps) {
            var entry=object(item);
            boolean hasTactics=entry.containsKey("tactics"), hasTacticsSource=entry.containsKey("tacticsSource");
            if(hasTactics==hasTacticsSource) throw new IllegalArgumentException("Map entry must have exactly one of \"tactics\" or \"tacticsSource\"");
            fields(entry,hasTactics?new String[]{"id","map","tactics"}:new String[]{"id","map","tacticsSource"});
            var mapData=object(JsonParser.parse(read(resolve(location,text(entry,"map")),bundled)));
            String original=text(mapData,"mapId"), alias=text(entry,"id");
            var remapped=remap(mapData,original,alias);
            var baseMap=GridMapLoader.load(JsonWriter.write(remapped));
            var map=baseMap;
            String mapFileName=Path.of(text(entry,"map")).getFileName().toString();
            String mapBaseName=mapFileName.endsWith(".json")?mapFileName.substring(0,mapFileName.length()-5):mapFileName;
            // Cold content loading, not warm simulation (roadmap §2.1-B): a packaged
            // artifact is strictly validated and used as-is; a missing one (custom maps)
            // reconstructs deterministically. Never recomputed silently if invalid.
            Optional<String> suppliedSpatialAtlas;
            try {
                suppliedSpatialAtlas=Optional.of(read(resolve(location,"../maps/analysis/spatial/"+mapBaseName+".spatial.json"),bundled));
            } catch(IOException noPackagedArtifact) {
                suppliedSpatialAtlas=Optional.empty();
            }
            SpatialAtlasRepository.ACTIVE.resolve(baseMap,suppliedSpatialAtlas);
            List<GameplanPlan> instantiatedPlans;
            if(hasTactics) {
                if(!(entry.get("tactics") instanceof List<?> tacticPaths)) throw new IllegalArgumentException("Expected tactics list");
                var plans=new ArrayList<Object>();
                for(Object file:tacticPaths) {
                    if(!(file instanceof String filename) || filename.isBlank())throw new IllegalArgumentException("Tactic paths must be strings");
                    Object graph=JsonParser.parse(read(resolve(location,filename),bundled));
                    if(!text(object(graph),"mapId").equals(original)) throw new IllegalArgumentException("Tactic targets another map");
                    plans.add(remap(graph,original,alias));
                }
                instantiatedPlans=TacticsJson.decode(Map.of("plans",plans,"profiles",List.of()),map,roles).plans();
            } else {
                var tacticsSource=object(entry.get("tacticsSource")); fields(tacticsSource,"kind");
                if(!"templates".equals(tacticsSource.get("kind"))) throw new IllegalArgumentException("Unsupported tacticsSource.kind: "+tacticsSource.get("kind"));
                String analysisJson=read(resolve(location,"../maps/analysis/"+mapBaseName+".analysis.json"),bundled);
                var analysis=MapAnalysisJson.decode(analysisJson);
                map=baseMap.withDerivedZones(TemplateInstantiator.buildDerivedZoneMap(analysis));
                java.util.function.Function<String,String> templateReader = id -> {
                    try { return read(resolve(location,"../tactics/templates/"+id+".json"),bundled); }
                    catch(IOException e) { throw new UncheckedIOException(e); }
                };
                instantiatedPlans=TemplatePoolAssembler.instantiateAll(analysis,map.mapId(),"gate2-v1",templateReader);
            }
            for(var plan:instantiatedPlans) RoundTactics.validateCoordination(plan);
            var decoded=new RoundTactics(instantiatedPlans,Map.of(),Optional.empty(),roles);
            var round=new Scenario(a,b,map,weapons,"ak_47",Side.T,weights,List.of(),decoded.plans()).toRoundSetup();
            round.tactics().validate(round); MapReadiness.inspect(round); pool.add(round);
        }
        if(!diagnostic && pool.stream().map(p->MapReadiness.geometryHash(p.map())).distinct().count()!=pool.size())
            throw new IllegalArgumentException("Real pool contains repeated geometry; mark diagnostic or supply distinct maps");
        var setup=new FullMatchSetup(new TeamRoster(new TeamId("alpha"),ids(1)),new TeamRoster(new TeamId("bravo"),ids(6)),
                pool,new MatchFormat(bestOf,12,3,120,500_000));
        return new MatchInputs(text(root,"name"),diagnostic,setup,weapons,roles,weights,EconomyRules.load(rules,weapons),
                BuyPolicy.load(read(resolve(location,text(root,"buyPolicy")),bundled)),VetoRules.load(rules),RatingRules.load(rules));
    }

    /** Canonical lookup for replay content; pool order stays in FullMatchSetup.
     * @return immutable map-ID lookup
     */
    public Map<MapId,RoundSetup> availableContent() {
        var result=new LinkedHashMap<MapId,RoundSetup>();
        for(var round:setup.mapPool()) result.put(round.map().mapId(),round);
        return Collections.unmodifiableMap(result);
    }

    /** Stable roster IDs are assigned once, not at side changes. */
    private static List<PlayerId> ids(int first) { return IntStream.range(first,first+5).mapToObj(PlayerId::new).toList(); }
    /** Only an explicit pool option designates a legacy roster's first member. */
    private static Roster roster(String json,boolean designate) {
        var roster=Inputs.parseRoster(json);
        return designate && roster.iglName().isBlank()?new Roster(roster.name(),roster.players(),roster.players().get(0).name()):roster;
    }
    /** Explicit pool IDs remap loaded identity fields without rewriting authored map files. */
    private static Object remap(Object value,String from,String to) {
        if(value instanceof Map<?,?> map) {
            var result=new LinkedHashMap<String,Object>();
            map.forEach((k,v)->result.put((String)k,k.equals("mapId") && Objects.equals(v,from)?to:remap(v,from,to)));
            return result;
        }
        if(value instanceof List<?> list) return list.stream().map(v->remap(v,from,to)).toList();
        return value;
    }
    /** Identical relative resolution for resource and filesystem configurations. */
    private static String resolve(String config,String child) { return Path.of(config).getParent().resolve(child).normalize().toString().replace('\\','/'); }
    /** UTF-8 content loading stays outside the engine. */
    private static String read(String path,boolean bundled) throws IOException {
        if(!bundled) return Files.readString(Path.of(path));
        try(var stream=MatchInputs.class.getResourceAsStream(path)) {
            if(stream==null) throw new IOException("Missing bundled content: "+path);
            return new String(stream.readAllBytes(),StandardCharsets.UTF_8);
        }
    }
    /** Configuration objects reject scalar coercions. */
    private static Map<?,?> object(Object value) { if(value instanceof Map<?,?> map)return map;throw new IllegalArgumentException("Expected object"); }
    /** Explicit configuration fields catch misspelled options. */
    private static void fields(Map<?,?> map,String... fields) {
        if(map.size()!=fields.length || !map.keySet().containsAll(List.of(fields))) throw new IllegalArgumentException("Unexpected match pool fields");
    }
    /** IDs/paths must be nonblank strings. */
    private static String text(Map<?,?> map,String key) {
        if(map.get(key) instanceof String s && !s.isBlank())return s;throw new IllegalArgumentException("Missing string: "+key);
    }
}
