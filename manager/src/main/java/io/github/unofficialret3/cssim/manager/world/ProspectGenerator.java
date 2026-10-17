package io.github.unofficialret3.cssim.manager.world;
import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.igl.IglProfile;
import io.github.unofficialret3.cssim.engine.tactics.TacticArchetype;
import java.util.*;
/** Reproducible creation of free agents and prospects in their own seed domains, never touching a match RNG.
 * Age and skill ranges are review proposals, not approved balance. */
public final class ProspectGenerator {
    /** Stateless generator. */
    private ProspectGenerator() { }
    /** Creates the initial free-agent pool: ages 20-32, skills 45-75.
     * @param worldSeed career world seed
     * @param count number of free agents
     * @return players {@code free-agent-01...}, each from its own entity of the {@code free-agent-v1} domain
     * @throws IllegalArgumentException if count is negative
     */
    public static List<CareerPlayer> freeAgents(long worldSeed,int count) {
        if(count<0)throw new IllegalArgumentException("Negative count");var list=new ArrayList<CareerPlayer>();
        for(int i=1;i<=count;i++)list.add(build(new Random(SeedDerivation.derive(worldSeed,"free-agent-v1","index-"+i)),String.format(Locale.ROOT,"free-agent-%02d",i),"Free Agent "+i,20,13,45,31));
        return List.copyOf(list);
    }
    /** Creates seasoned free agents that top the market up at a window: ages 22-33, skills 45-75.
     * @param worldSeed career world seed
     * @param seasonIndex one-based season whose window needs them
     * @param count number of free agents
     * @return players {@code free-agent-s<season>-<index>}, each from its own entity of the {@code free-agent-v1} domain
     * @throws IllegalArgumentException if the season is below one or count is negative
     */
    public static List<CareerPlayer> topUp(long worldSeed,int seasonIndex,int count) {
        if(seasonIndex<1||count<0)throw new IllegalArgumentException("Invalid top-up request");var list=new ArrayList<CareerPlayer>();
        for(int i=1;i<=count;i++)list.add(build(new Random(SeedDerivation.derive(worldSeed,"free-agent-v1","top-s"+seasonIndex+"-"+i)),"free-agent-s"+seasonIndex+"-"+i,"Free Agent S"+seasonIndex+"-"+i,22,12,45,31));
        return List.copyOf(list);
    }
    /** Creates one window's prospects: ages 16-20, skills 35-65.
     * @param worldSeed career world seed
     * @param seasonIndex one-based season whose window introduces them
     * @param count number of prospects
     * @return players {@code prospect-s<season>-<index>}, each from its own entity of the {@code prospect-v1} domain
     * @throws IllegalArgumentException if the season is below one or count is negative
     */
    public static List<CareerPlayer> generate(long worldSeed,int seasonIndex,int count) {
        if(seasonIndex<1||count<0)throw new IllegalArgumentException("Invalid prospect request");var list=new ArrayList<CareerPlayer>();
        for(int i=1;i<=count;i++)list.add(build(new Random(SeedDerivation.derive(worldSeed,"prospect-v1","s"+seasonIndex+"-"+i)),"prospect-s"+seasonIndex+"-"+i,"Prospect S"+seasonIndex+"-"+i,16,5,35,31));
        return List.copyOf(list);
    }
    /** Draws one player in a fixed order: age, ten skills, disposition, caller style, personality. */
    private static CareerPlayer build(Random rng,String id,String name,int minAge,int ageSpan,int minSkill,int skillSpan) {
        int age=minAge+rng.nextInt(ageSpan);double[] s=new double[10];for(int i=0;i<10;i++)s[i]=minSkill+rng.nextInt(skillSpan);
        var disposition=new Disposition(rng.nextDouble()*2-1,rng.nextDouble()*2-1,rng.nextDouble()*2-1);
        var tags=new ArrayList<>(List.of(TacticArchetype.values()));for(int i=tags.size()-1;i>0;i--)Collections.swap(tags,i,rng.nextInt(i+1));
        var profile=new IglProfile(tags,rng.nextDouble()*2-1,rng.nextDouble(),rng.nextDouble());
        var personality=new Personality(30+rng.nextInt(41),30+rng.nextInt(41),30+rng.nextInt(41));
        return new CareerPlayer(new CareerPlayerId(id),name,age,new Attributes(s[0],s[1],s[2],s[3],s[4],s[5],s[6],s[7],s[8],s[9]),disposition,personality,profile);
    }
}
