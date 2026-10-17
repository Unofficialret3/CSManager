package io.github.unofficialret3.cssim.manager.development;
import io.github.unofficialret3.cssim.manager.world.*;
import java.util.*;
/** Immutable career development state separate from engine match snapshots.
 * @param schemaVersion development rule version
 * @param rulesHash SHA-256 of canonical rules
 * @param worldSeed initial career seed
 * @param mapIds seven distinct map identities in pool order
 * @param players unique player references in stable career-ID order
 * @param reports canonical completed-week journal in ascending absolute-week order
 */
public record DevelopmentState(int schemaVersion,String rulesHash,long worldSeed,List<String> mapIds,List<PlayerDevelopment> players,List<DevelopmentReport> reports) {
    /** Validates dimensions and copies ordered collections.
     * @throws NullPointerException if any argument or element is null
     * @throws IllegalArgumentException if version, hash, maps or identities are invalid
     */
    public DevelopmentState {
        Objects.requireNonNull(rulesHash);mapIds=List.copyOf(mapIds);players=List.copyOf(players);reports=List.copyOf(reports);
        if(schemaVersion!=1||!rulesHash.matches("[0-9a-f]{64}")||mapIds.size()!=7||mapIds.stream().anyMatch(String::isBlank)||mapIds.stream().distinct().count()!=7||players.size()<40||players.stream().map(PlayerDevelopment::id).distinct().count()!=players.size())throw new IllegalArgumentException("Invalid development state");
        players=players.stream().sorted(Comparator.comparing(p->p.id().value())).toList();
        if(reports.stream().map(DevelopmentReport::absoluteWeek).distinct().count()!=reports.size()
                ||reports.stream().anyMatch(r->r.worldSeed()!=worldSeed||r.ruleVersion()!=schemaVersion||!r.rulesHash().equals(rulesHash)))
            throw new IllegalArgumentException("Invalid development journal");
        reports=reports.stream().sorted(Comparator.comparingInt(DevelopmentReport::absoluteWeek)).toList();
    }
    /** Legacy constructor for an unclosed development state.
     * @param schemaVersion supported rule version
     * @param rulesHash canonical coefficient digest
     * @param worldSeed career seed
     * @param mapIds seven distinct content maps
     * @param players complete player development references
     * @throws NullPointerException if a required value or element is null
     * @throws IllegalArgumentException if state dimensions or identities are invalid
     */
    public DevelopmentState(int schemaVersion,String rulesHash,long worldSeed,List<String> mapIds,List<PlayerDevelopment> players) {
        this(schemaVersion,rulesHash,worldSeed,mapIds,players,List.of());
    }
    /** Lists completed weeks from the single canonical journal.
     * @return immutable ascending completed absolute weeks
     */
    public List<Integer> completedWeeks() { return reports.stream().map(DevelopmentReport::absoluteWeek).toList(); }
    /** Projects input digests from the single canonical journal.
     * @return immutable map in ascending absolute-week order
     */
    public Map<Integer,String> inputDigests() {
        var result=new LinkedHashMap<Integer,String>();
        for(var report:reports) result.put(report.absoluteWeek(),report.inputDigest());
        return Collections.unmodifiableMap(result);
    }
    /** Internal atomic journal append prevents divergent public report and digest stores. */
    DevelopmentState settled(WorldState world,List<PlayerDevelopment> replacements,DevelopmentReport report) {
        var next=withPlayers(world,replacements);var journal=new ArrayList<>(reports);journal.add(report);
        return new DevelopmentState(schemaVersion,rulesHash,worldSeed,mapIds,next.players,journal);
    }
    /** Initializes all world players with deterministic soft targets and neutral training state.
     * @param world validated career world
     * @param worldSeed career seed, independent of engine RNG
     * @param mapIds complete loaded seven-map pool in content order
     * @param rules validated development coefficients
     * @return complete development state
     * @throws NullPointerException if world, maps or rules is null
     * @throws IllegalArgumentException if the map pool is incomplete or invalid
     */
    public static DevelopmentState initial(WorldState world,long worldSeed,List<String> mapIds,DevelopmentRules rules) { return initial(world,worldSeed,mapIds,rules,PotentialModel.none()); }
    /** Initializes all world players with soft targets including their hidden potential.
     * @param world validated career world
     * @param worldSeed career seed, independent of engine RNG
     * @param mapIds complete loaded seven-map pool in content order
     * @param rules validated development coefficients
     * @param potential hidden headroom added to every soft target
     * @return complete development state
     * @throws NullPointerException if an argument is null
     * @throws IllegalArgumentException if the map pool is incomplete or invalid
     */
    public static DevelopmentState initial(WorldState world,long worldSeed,List<String> mapIds,DevelopmentRules rules,PotentialModel potential) {
        Objects.requireNonNull(world);Objects.requireNonNull(rules);Objects.requireNonNull(potential);var result=new ArrayList<PlayerDevelopment>();
        for(var player:world.players())result.add(reference(player,1,worldSeed,rules,potential));
        return new DevelopmentState(rules.schemaVersion(),rules.contentHash(),worldSeed,mapIds,result);
    }
    /** Appends exactly one development entry per new career, keeping every existing entry and report.
     * @param added new careers, none of which may already have an entry
     * @param startWeek absolute week from which their age counts
     * @param rules coefficients of this state
     * @return state with the new entries
     * @throws NullPointerException if an argument is null
     * @throws IllegalArgumentException if an identity already has an entry or the rules differ
     */
    public DevelopmentState withProspects(List<CareerPlayer> added,int startWeek,DevelopmentRules rules) { return withProspects(added,startWeek,rules,PotentialModel.none()); }
    /** Appends one development entry per new career, with their hidden potential.
     * @param added new careers, none of which may already have an entry
     * @param startWeek absolute week from which their age counts
     * @param rules coefficients of this state
     * @param potential hidden headroom added to every soft target
     * @return state with the new entries
     * @throws NullPointerException if an argument is null
     * @throws IllegalArgumentException if an identity already has an entry or the rules differ
     */
    public DevelopmentState withProspects(List<CareerPlayer> added,int startWeek,DevelopmentRules rules,PotentialModel potential) {
        Objects.requireNonNull(rules);Objects.requireNonNull(potential);if(!rules.contentHash().equals(rulesHash))throw new IllegalArgumentException("Rules differ from this state");
        var list=new ArrayList<>(players);for(var p:added)list.add(reference(p,startWeek,worldSeed,rules,potential));
        return new DevelopmentState(schemaVersion,rulesHash,worldSeed,mapIds,list,reports);
    }
    /** Builds the initial development reference of one career. */
    private static PlayerDevelopment reference(CareerPlayer player,int startWeek,long worldSeed,DevelopmentRules rules,PotentialModel potential) {
        double bonus=potential.bonus(player);
        var a=player.attributes();double[] values={a.aim(),a.rifling(),a.awping(),a.reaction(),a.gameSense(),a.consistency(),a.communication(),a.discipline(),a.leadership(),a.composure()};
        var targets=new ArrayList<Double>();
        for(int i=0;i<values.length;i++) {
            double u=new Random(SeedDerivation.derive(worldSeed,"development-target-v1",player.id().value()+"/"+DevelopmentRules.ATTRIBUTE_KEYS.get(i))).nextDouble();
            targets.add(StrictMath.min(rules.valueMaximum(),values[i]+rules.targetBase()+rules.targetSpread()*u+bonus));
        }
        return new PlayerDevelopment(player.id(),player.age(),startWeek,targets,Collections.nCopies(rules.mapCount(),rules.initialMapKnowledge()),rules.initialLoad(),rules.initialMorale());
    }
    /** Resolves a player's development reference by career identity.
     * @param id stable player identity
     * @return corresponding development state
     * @throws NullPointerException if id is null
     * @throws IllegalArgumentException if player is unknown
     */
    public PlayerDevelopment player(CareerPlayerId id) {
        Objects.requireNonNull(id);return players.stream().filter(p->p.id().equals(id)).findFirst().orElseThrow(()->new IllegalArgumentException("Unknown development player: "+id));
    }
    /** Atomically replaces development values, checking exact world membership.
     * @param world career world owning all replacement identities
     * @param replacements complete replacement list
     * @return validated replacement state
     * @throws NullPointerException if world or replacements is null
     * @throws IllegalArgumentException if replacements omit, duplicate or introduce identities
     */
    public DevelopmentState withPlayers(WorldState world,List<PlayerDevelopment> replacements) {
        Objects.requireNonNull(world);var next=new DevelopmentState(schemaVersion,rulesHash,worldSeed,mapIds,replacements,reports);
        if(!next.players.stream().map(PlayerDevelopment::id).toList().equals(world.players().stream().map(CareerPlayer::id).sorted(Comparator.comparing(CareerPlayerId::value)).toList()))throw new IllegalArgumentException("Development membership differs from world");return next;
    }
}
