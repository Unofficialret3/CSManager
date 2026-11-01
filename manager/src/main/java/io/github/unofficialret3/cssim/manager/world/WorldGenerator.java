package io.github.unofficialret3.cssim.manager.world;
import io.github.unofficialret3.cssim.manager.data.PrototypeRules;
import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.igl.IglProfile;
import io.github.unofficialret3.cssim.engine.tactics.TacticArchetype;
import java.util.*;
/** Reproducible prototype generation, separate from all match RNGs. */
public final class WorldGenerator {
    /** Size of the initial free-agent pool; equals the frozen market rule card value. */
    public static final int INITIAL_FREE_AGENTS=12;
    /** Stateless generator. */
    private WorldGenerator() { }
    /** Creates eight clubs with forty varied players, reading randomness in fixed slot order, and appends the initial free agents from their own seed domain.
     * @param seed world seed
     * @param rules validated generation rules
     * @return immutable validated world
     * @throws NullPointerException if rules is null
     */
    public static WorldState generate(long seed,PrototypeRules rules) {
        Objects.requireNonNull(rules);if(rules.largeWorld())return generateLarge(seed,rules);
        var rng=new Random(SeedDerivation.derive(seed,rules.generatorVersion(),"world"));
        var players=new ArrayList<CareerPlayer>();var clubs=new ArrayList<Club>();var names=NameGenerator.bundled();var usedTags=new LinkedHashSet<String>();
        for(int c=1;c<=rules.teams();c++) {
            var ids=new ArrayList<CareerPlayerId>();
            for(int slot=0;slot<5;slot++) {
                var id=new CareerPlayerId(String.format(Locale.ROOT,"player-%03d",players.size()+1));ids.add(id);
                int age=18+rng.nextInt(11);double[] skills=new double[10];for(int i=0;i<10;i++)skills[i]=50+rng.nextInt(31);
                var attributes=new Attributes(skills[0],skills[1],skills[2],skills[3],skills[4],skills[5],skills[6],skills[7],skills[8],skills[9]);
                var disposition=new Disposition(rng.nextDouble()*2-1,rng.nextDouble()*2-1,rng.nextDouble()*2-1);
                var tags=new ArrayList<>(List.of(TacticArchetype.values()));
                for(int i=tags.size()-1;i>0;i--)Collections.swap(tags,i,rng.nextInt(i+1));
                var profile=new IglProfile(tags,rng.nextDouble()*2-1,rng.nextDouble(),rng.nextDouble());
                var who=names.player(seed,id.value(),usedTags);players.add(new CareerPlayer(id,who.tag(),age,attributes,disposition,new Personality(50,50,50),profile,who.first(),who.last()));
            }
            clubs.add(new Club(new ClubId(String.format(Locale.ROOT,"club-%02d",c)),names.clubName(c),ids,ids.getFirst()));
        }
        players.addAll(ProspectGenerator.freeAgents(seed,INITIAL_FREE_AGENTS,usedTags));
        return new WorldState(clubs,players);
    }
    /** Creates the clubs of the large world, each with a quality shift of -8 to +8 skill points so that tiers are meaningful, plus the free-agent extras.
     * Randomness is read in a fixed order (club shift, then the legacy per-slot draws) from the {@code world-generation-v2} domain.
     * @param seed world seed
     * @param rules card with world rules
     * @return immutable validated world
     */
    private static WorldState generateLarge(long seed,PrototypeRules rules) {
        var w=rules.world().orElseThrow();var rng=new Random(SeedDerivation.derive(seed,rules.generatorVersion(),"world"));
        var players=new ArrayList<CareerPlayer>();var clubs=new ArrayList<Club>();var names=NameGenerator.bundled();var usedTags=new LinkedHashSet<String>();
        for(int c=1;c<=rules.teams();c++) {
            int shift=rng.nextInt(17)-8;var ids=new ArrayList<CareerPlayerId>();
            for(int slot=0;slot<5;slot++) {
                var id=new CareerPlayerId(String.format(Locale.ROOT,"player-%03d",players.size()+1));ids.add(id);
                int age=18+rng.nextInt(11);double[] skills=new double[10];for(int i=0;i<10;i++)skills[i]=Math.clamp(50+rng.nextInt(31)+shift,20,95);
                var attributes=new Attributes(skills[0],skills[1],skills[2],skills[3],skills[4],skills[5],skills[6],skills[7],skills[8],skills[9]);
                var disposition=new Disposition(rng.nextDouble()*2-1,rng.nextDouble()*2-1,rng.nextDouble()*2-1);
                var tags=new ArrayList<>(List.of(TacticArchetype.values()));
                for(int i=tags.size()-1;i>0;i--)Collections.swap(tags,i,rng.nextInt(i+1));
                var profile=new IglProfile(tags,rng.nextDouble()*2-1,rng.nextDouble(),rng.nextDouble());
                var who=names.player(seed,id.value(),usedTags);players.add(new CareerPlayer(id,who.tag(),age,attributes,disposition,new Personality(50,50,50),profile,who.first(),who.last()));
            }
            clubs.add(new Club(new ClubId(String.format(Locale.ROOT,"club-%02d",c)),names.clubName(c),ids,ids.getFirst()));
        }
        players.addAll(ProspectGenerator.freeAgentsLarge(seed,w.freeAgentExtras(),w.freeAgentMinAge(),w.freeAgentMaxAge(),usedTags));
        return new WorldState(clubs,players);
    }
}
