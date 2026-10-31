package io.github.unofficialret3.cssim.manager.view;
import io.github.unofficialret3.cssim.manager.development.DevelopmentRules;
import io.github.unofficialret3.cssim.manager.world.*;
import java.util.*;
/** What anyone outside a player's club may know: ten skill intervals and the age, never exact values, potential, disposition or personality.
 * @param id career identity
 * @param name display name
 * @param age age in years
 * @param attributes ten intervals in canonical attribute order
 */
public record PlayerEstimate(CareerPlayerId id,String name,int age,List<Interval> attributes) {
    /** Half-width of every estimate interval in skill points. */
    public static final double MARGIN=10;
    /** One skill estimate.
     * @param attribute canonical attribute key
     * @param low lower edge, at least 0
     * @param high upper edge, at most 100
     */
    public record Interval(String attribute,double low,double high) { }
    /** Copies the intervals.
     * @throws NullPointerException if input is null
     * @throws IllegalArgumentException if the list does not hold the ten canonical attributes
     */
    public PlayerEstimate {
        Objects.requireNonNull(id);Objects.requireNonNull(name);attributes=List.copyOf(attributes);
        if(!attributes.stream().map(Interval::attribute).toList().equals(DevelopmentRules.ATTRIBUTE_KEYS))throw new IllegalArgumentException("Estimate needs the ten canonical attributes");
    }
    /** Derives the public estimate: true value plus or minus {@value #MARGIN}, clamped to 0 and 100.
     * @param player exact career data, which stays private to the owner
     * @return estimate without any exact value beyond what the interval implies
     * @throws NullPointerException if player is null
     */
    public static PlayerEstimate of(CareerPlayer player) { return of(player,MARGIN); }
    /** Derives the estimate with a narrower interval, for a player the club has scouted.
     * @param player exact career data, which stays private to the owner
     * @param margin half-width of every interval in skill points, not larger than {@link #MARGIN}
     * @return estimate with intervals of true value plus or minus {@code margin}, clamped to 0 and 100
     * @throws NullPointerException if player is null
     * @throws IllegalArgumentException if the margin is negative
     */
    public static PlayerEstimate of(CareerPlayer player,double margin) {
        if(margin<0)throw new IllegalArgumentException("Negative margin");
        var a=player.attributes();double[] v={a.aim(),a.rifling(),a.awping(),a.reaction(),a.gameSense(),a.consistency(),a.communication(),a.discipline(),a.leadership(),a.composure()};
        var list=new ArrayList<Interval>();
        for(int i=0;i<v.length;i++)list.add(new Interval(DevelopmentRules.ATTRIBUTE_KEYS.get(i),Math.max(0,v[i]-margin),Math.min(100,v[i]+margin)));
        return new PlayerEstimate(player.id(),player.name(),player.age(),list);
    }
    /** Largest share of the margin by which the centre of a human-visible interval may differ from the true value; the true value always stays inside.
     */
    public static final double NOISE_SHARE=0.6;
    /** Derives what the human club sees: an interval of the given half-width whose centre is moved away from the true value by a fixed, seeded amount of at most {@link #NOISE_SHARE} of the margin.
     * The shift is the same every time for the same world, player and attribute, shrinks with the margin, and vanishes as scouting narrows the interval, so the midpoint no longer gives the exact value away while the true value stays inside the interval.
     * @param player exact career data, which stays private to the owner
     * @param margin half-width of every interval in skill points
     * @param worldSeed seed of the career's world
     * @return estimate with seeded off-centre intervals clamped to 0 and 100
     * @throws NullPointerException if player is null
     * @throws IllegalArgumentException if the margin is negative
     */
    public static PlayerEstimate noisy(CareerPlayer player,double margin,long worldSeed) {
        if(margin<0)throw new IllegalArgumentException("Negative margin");
        var a=player.attributes();double[] v={a.aim(),a.rifling(),a.awping(),a.reaction(),a.gameSense(),a.consistency(),a.communication(),a.discipline(),a.leadership(),a.composure()};
        var random=new java.util.Random(worldSeed*1_000_003L+player.id().value().hashCode());var list=new ArrayList<Interval>();
        for(int i=0;i<v.length;i++) {
            double shift=(random.nextDouble()*2-1)*NOISE_SHARE*margin,centre=v[i]+shift;
            list.add(new Interval(DevelopmentRules.ATTRIBUTE_KEYS.get(i),Math.max(0,centre-margin),Math.min(100,centre+margin)));
        }
        return new PlayerEstimate(player.id(),player.name(),player.age(),list);
    }
    /** Looks up one interval.
     * @param key canonical attribute key
     * @return the interval
     * @throws IllegalArgumentException if the key is unknown
     */
    public Interval attribute(String key) { return attributes.stream().filter(i->i.attribute().equals(key)).findFirst().orElseThrow(()->new IllegalArgumentException("Unknown attribute: "+key)); }
    /** Averages the ten lower edges, the conservative strength used when comparing outsiders.
     * @return mean lower bound
     */
    public double lowerBoundMean() { return attributes.stream().mapToDouble(Interval::low).average().orElseThrow(); }
}
