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
    private final Families families;
    /** The word pools a gamertag is built from: short sharp words, and for each other style a list of whole words plus prefixes and suffixes that combine into compounds. */
    private record Families(List<String> sharp,List<String> mythicPrefix,List<String> mythicSuffix,List<String> techWords,List<String> techPrefix,List<String> techSuffix,List<String> playWords,List<String> playPrefix,List<String> playSuffix) { }
    private static volatile NameGenerator CACHE;
    private NameGenerator(List<String> clubs,List<Region> regions,Families families) { this.clubs=clubs;this.regions=regions;this.families=families; }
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
            var f=(Map<?,?>)root.get("tagFamilies");var my=(Map<?,?>)f.get("mythic");var te=(Map<?,?>)f.get("tech");var pl=(Map<?,?>)f.get("playful");
            var card=new NameGenerator(strings(root.get("clubs")),regions,new Families(strings(f.get("sharp")),strings(my.get("prefix")),strings(my.get("suffix")),strings(te.get("words")),strings(te.get("prefix")),strings(te.get("suffix")),strings(pl.get("words")),strings(pl.get("prefix")),strings(pl.get("suffix"))));
            if(card.clubs.isEmpty()||card.regions.isEmpty()||card.families.sharp().isEmpty())throw new IllegalStateException("Empty name card");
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
    /** Builds one gamertag: about one in ten is a hybrid of the person's own name, the rest comes from one of four style families (sharp, mythic, tech, playful), each as a single word or a compound of its own prefixes and suffixes. */
    private String tag(Random random,String first,String last) {
        if(random.nextInt(100)<10)return decorate(random,hybrid(random,first,last),"hybrid");
        int roll=random.nextInt(100);var f=families;
        if(roll<28)return decorate(random,pick(random,f.sharp()),"sharp");
        if(roll<55)return decorate(random,random.nextInt(100)<35?pick(random,f.mythicPrefix()):pick(random,f.mythicPrefix())+"\u0001"+pick(random,f.mythicSuffix()),"mythic");
        if(roll<83)return decorate(random,random.nextInt(100)<50?pick(random,f.techWords()):pick(random,f.techPrefix())+"\u0001"+pick(random,f.techSuffix()),"tech");
        return decorate(random,random.nextInt(100)<50?pick(random,f.playWords()):pick(random,f.playPrefix())+"\u0001"+pick(random,f.playSuffix()),"playful");
    }
    private static String pick(Random random,List<String> list) { return list.get(random.nextInt(list.size())); }
    private String hybrid(Random random,String first,String last) {
        var l=ascii(last).toLowerCase(Locale.ROOT);var f=ascii(first).toLowerCase(Locale.ROOT);int r=random.nextInt(100);
        if(l.length()<2||f.length()<2)return pick(random,families.sharp());
        if(r<50)return l.substring(0,Math.min(l.length(),3+random.nextInt(2)));
        if(r<80)return l;
        return f.substring(0,Math.min(f.length(),3))+"\u0001"+l.substring(0,Math.min(l.length(),1+random.nextInt(2)));
    }
    /** Applies the casing of a style, then now and then a digit for a letter or a short number; both are meant to be rare. {@code \u0001} marks the seam of a compound. */
    private static String decorate(Random random,String raw,String family) {
        boolean compound=raw.indexOf('\u0001')>=0;String[] parts=raw.split("\u0001");int c=random.nextInt(100);
        String text;
        switch(family) {
            case "sharp" -> text=c<70?cap(raw):c<95?raw.toLowerCase(Locale.ROOT):raw.toUpperCase(Locale.ROOT);
            case "mythic" -> text=compound?(c<60?cap(parts[0])+parts[1].toLowerCase(Locale.ROOT):c<85?cap(parts[0])+cap(parts[1]):(parts[0]+parts[1]).toLowerCase(Locale.ROOT)):(c<75?cap(raw):raw.toLowerCase(Locale.ROOT));
            case "tech" -> text=compound?(c<60?(parts[0]+parts[1]).toLowerCase(Locale.ROOT):c<80?cap(parts[0])+parts[1].toLowerCase(Locale.ROOT):c<95?parts[0].toLowerCase(Locale.ROOT)+cap(parts[1]):(parts[0]+parts[1]).toUpperCase(Locale.ROOT)):(c<65?raw.toLowerCase(Locale.ROOT):c<95?cap(raw):raw.toUpperCase(Locale.ROOT));
            case "playful" -> text=compound?(c<55?(parts[0]+parts[1]).toLowerCase(Locale.ROOT):cap(parts[0])+parts[1].toLowerCase(Locale.ROOT)):(c<55?raw.toLowerCase(Locale.ROOT):cap(raw));
            default -> text=compound?(c<50?(parts[0]+parts[1]).toLowerCase(Locale.ROOT):cap(parts[0])+cap(parts[1])):(c<45?raw.toLowerCase(Locale.ROOT):cap(raw));
        }
        // numbers as letters, sparingly: one or two substitutions in about one tag of twenty-five
        if(text.length()>=4&&random.nextInt(100)<6) {
            var chars=text.toCharArray();int changed=0,limit=1+random.nextInt(2);
            for(int i=1;i<chars.length&&changed<limit;i++) {
                char swap=switch(Character.toLowerCase(chars[i])) { case 'o' -> '0';case 'i' -> '1';case 'e' -> '3';case 'a' -> '4';default -> 0; };
                if(swap!=0&&random.nextBoolean()) { chars[i]=swap;changed++; }
            }
            if(changed>0)return new String(chars);
        }
        // a short number suffix in about one tag of twenty-five
        if(random.nextInt(100)<4)text=text+(random.nextBoolean()?Integer.toString(1+random.nextInt(9)):Integer.toString(10+random.nextInt(90)));
        return text;
    }
    private static String cap(String w) { return w.isEmpty()?w:Character.toUpperCase(w.charAt(0))+w.substring(1).toLowerCase(Locale.ROOT); }
    private static String ascii(String text) { return Normalizer.normalize(text.replace("ø","o").replace("Ø","O").replace("ł","l").replace("Ł","L").replace("ı","i").replace("İ","I").replace("æ","ae"),Normalizer.Form.NFD).replaceAll("[^\\p{ASCII}]","").replaceAll("[^A-Za-z]",""); }
}
