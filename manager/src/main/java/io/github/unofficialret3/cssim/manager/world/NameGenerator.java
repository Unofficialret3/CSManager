package io.github.unofficialret3.cssim.manager.world;
import io.github.unofficialret3.cssim.engine.data.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.*;
/** Gives clubs and players their names. Club names are one fixed list, so club 7 is the same club in every world; player names are drawn from a seeded stream of their own
 * (first name, family name and a gamertag from one region's pools), so adding names never changes any attribute, contract or match result of a world. */
public final class NameGenerator {
    /** A generated person.
     * @param first given name
     * @param last family name
     * @param tag gamertag, ASCII only, the name tables and messages show
     */
    public record Identity(String first,String last,String tag) { }
    private record Region(String id,List<String> first,List<String> last) { }
    private final List<String> clubs;
    private final List<Region> regions;
    private final List<String> words;
    private static volatile NameGenerator CACHE;
    private NameGenerator(List<String> clubs,List<Region> regions,List<String> words) { this.clubs=clubs;this.regions=regions;this.words=words; }
    /** Loads the bundled name card once.
     * @return generator
     * @throws IllegalStateException if the card is missing or malformed
     */
    public static NameGenerator bundled() {
        var known=CACHE;if(known!=null)return known;
        try(var stream=NameGenerator.class.getResourceAsStream("/manager/names-v1.json")) {
            if(stream==null)throw new IOException("Missing name card");
            var root=(Map<?,?>)JsonParser.parse(new String(stream.readAllBytes(),StandardCharsets.UTF_8));
            var regions=new ArrayList<Region>();
            for(var r:(List<?>)root.get("regions")) { var m=(Map<?,?>)r;regions.add(new Region((String)m.get("id"),strings(m.get("first")),strings(m.get("last")))); }
            var card=new NameGenerator(strings(root.get("clubs")),regions,strings(root.get("tags")));
            if(card.clubs.isEmpty()||card.regions.isEmpty()||card.words.isEmpty())throw new IllegalStateException("Empty name card");
            CACHE=card;return card;
        } catch(IOException failure) { throw new IllegalStateException("Cannot read the name card",failure); }
    }
    private static List<String> strings(Object o) { var out=new ArrayList<String>();for(var x:(List<?>)o)out.add((String)x);return List.copyOf(out); }
    /** The name of a club.
     * @param index one-based club number
     * @return the fixed name; beyond the list a number is appended
     * @throws IllegalArgumentException if the index is below one
     */
    public String clubName(int index) {
        if(index<1)throw new IllegalArgumentException("Club numbers start at one");
        return index<=clubs.size()?clubs.get(index-1):clubs.get((index-1)%clubs.size())+" "+((index-1)/clubs.size()+1);
    }
    /** Draws a person: a region, a given and a family name from it and a gamertag that nobody in {@code usedTags} has.
     * @param worldSeed seed of the world
     * @param key stable key of the person, normally the career id
     * @param usedTags tags already in use (compared ignoring case); the new tag is added
     * @return the identity; the same world seed and key always give the same one when {@code usedTags} is the same
     */
    public Identity player(long worldSeed,String key,Set<String> usedTags) {
        var random=new Random(SeedDerivation.derive(worldSeed,"names-v1",key));
        var region=regions.get(random.nextInt(regions.size()));
        var first=region.first().get(random.nextInt(region.first().size()));var last=region.last().get(random.nextInt(region.last().size()));
        String tag=null;
        for(int attempt=0;attempt<40&&tag==null;attempt++) { var candidate=tag(random,first,last);if(!usedTags.contains(candidate.toLowerCase(Locale.ROOT)))tag=candidate; }
        if(tag==null) { int n=2;var base=tag(random,first,last);while(usedTags.contains((base+n).toLowerCase(Locale.ROOT)))n++;tag=base+n; }
        usedTags.add(tag.toLowerCase(Locale.ROOT));
        return new Identity(first,last,tag);
    }
    private String tag(Random random,String first,String last) {
        int roll=random.nextInt(100);String word=words.get(random.nextInt(words.size()));
        if(roll<55)return style(random,word);
        if(roll<70)return style(random,word)+(2+random.nextInt(98));
        if(roll<85) { var l=ascii(last).toLowerCase(Locale.ROOT);return random.nextBoolean()?l:l.substring(0,Math.min(l.length(),3+random.nextInt(3)))+(random.nextInt(10)); }
        var f=ascii(first).toLowerCase(Locale.ROOT);return f.substring(0,Math.min(f.length(),3+random.nextInt(2)))+(random.nextBoolean()?word.substring(0,Math.min(word.length(),2+random.nextInt(2))).toLowerCase(Locale.ROOT):"")+(random.nextInt(100));
    }
    private static String style(Random random,String word) {
        int s=random.nextInt(20);
        return s<9?word.toLowerCase(Locale.ROOT):s<18?word:word.toUpperCase(Locale.ROOT);
    }
    private static String ascii(String text) { return Normalizer.normalize(text.replace("ø","o").replace("Ø","O").replace("ł","l").replace("Ł","L").replace("ı","i").replace("İ","I").replace("æ","ae"),Normalizer.Form.NFD).replaceAll("[^\\p{ASCII}]","").replaceAll("[^A-Za-z]",""); }
}
