package io.github.unofficialret3.cssim.manager.world;
import java.util.*;
/** Orders clubs by the strength of their registered players, used for the starting ranking of the large world. */
public final class StrengthOrder {
    /** Statics only. */
    private StrengthOrder() { }
    /** Mean of the ten match attributes of a career.
     * @param p career
     * @return mean skill
     */
    public static double mean(CareerPlayer p) {
        var a=p.attributes();return (a.aim()+a.rifling()+a.awping()+a.reaction()+a.gameSense()+a.consistency()+a.communication()+a.discipline()+a.leadership()+a.composure())/10.0;
    }
    /** Lists the clubs strongest first.
     * @param world validated world
     * @return club identities by descending mean skill of the active players, ties by club identity
     * @throws NullPointerException if world is null
     */
    public static List<ClubId> bestToWorst(WorldState world) {
        record Scored(ClubId club,double mean) { }
        var list=new ArrayList<Scored>();
        for(var c:world.clubs())list.add(new Scored(c.id(),c.activeRoster().stream().mapToDouble(p->mean(world.player(p))).average().orElse(0)));
        list.sort(Comparator.comparingDouble((Scored s)->-s.mean()).thenComparing(Scored::club));
        return list.stream().map(Scored::club).toList();
    }
}
