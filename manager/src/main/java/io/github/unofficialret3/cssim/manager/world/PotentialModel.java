package io.github.unofficialret3.cssim.manager.world;
import io.github.unofficialret3.cssim.manager.data.PrototypeRules;
import java.util.Random;
/** Hidden talent of a career: extra headroom added to every soft development target, so that some players keep growing long after others have levelled off.
 * It is drawn from its own seed domain, never from a match RNG, and is visible to other clubs only as a scouting estimate (never exact).
 * Young players have the most headroom; free agents and prospects are drawn with a bias towards high talent, so some of them can end above current starters.
 * The legacy eight-team card uses {@link #none()}, which changes nothing. */
public final class PotentialModel {
    private final long worldSeed;
    private final boolean enabled;
    /** Creates a model. */
    private PotentialModel(long worldSeed,boolean enabled) { this.worldSeed=worldSeed;this.enabled=enabled; }
    /** The legacy model without any extra headroom.
     * @return model whose bonus is always zero
     */
    public static PotentialModel none() { return new PotentialModel(0,false); }
    /** The large-world model.
     * @param worldSeed career world seed
     * @return model drawing talent in the {@code potential-v1} domain
     */
    public static PotentialModel large(long worldSeed) { return new PotentialModel(worldSeed,true); }
    /** Chooses the model of a rule card.
     * @param rules card
     * @param worldSeed career world seed
     * @return the large-world model if the card has world rules, otherwise {@link #none()}
     * @throws NullPointerException if rules is null
     */
    public static PotentialModel of(PrototypeRules rules,long worldSeed) { return rules.largeWorld()?large(worldSeed):none(); }
    /** Tells whether this model changes development at all.
     * @return true for the large world
     */
    public boolean enabled() { return enabled; }
    /** Extra headroom for one career.
     * @param player the career at its creation
     * @return points added to each attribute's soft target, in [0,30]
     * @throws NullPointerException if player is null
     */
    public double bonus(CareerPlayer player) {
        if(!enabled)return 0;
        String id=player.id().value();double u=new Random(SeedDerivation.derive(worldSeed,"potential-v1",id)).nextDouble();
        double talent=id.startsWith("free-agent-")||id.startsWith("prospect-")?StrictMath.sqrt(u):u;
        int age=player.age();double room=age<=20?30:age<=24?18:age<=28?9:3;
        return talent*room;
    }
}
